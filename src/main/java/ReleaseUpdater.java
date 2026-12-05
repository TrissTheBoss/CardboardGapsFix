package compat.cardboard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import java.time.Duration;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.zip.ZipInputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

final class ReleaseUpdater {
    static final String MOD_ID = "cardboard_compat_patches";
    private static final String REPO = "TrissTheBoss/CardboardGapsFix";
    private static final String API = "https://api.github.com/repos/" + REPO;
    private static final int MAX_JAR = 8 * 1024 * 1024;

    final Version current = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().getMetadata().getVersion();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final java.util.concurrent.Executor executor = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "CGF GitHub updater");
        thread.setDaemon(true);
        return thread;
    });
    private CompletableFuture<Release> cached;
    private long checkedAt;
    private StagedUpdate staged;
    private boolean stopping;

    private record StagedUpdate(Path installed, Path pending, Path destination, String digest) {}

    record Release(Version version, URI downloadUrl, String digest) {}

    synchronized CompletableFuture<Release> check(boolean refresh) {
        long now = System.nanoTime();
        if (cached == null || (cached.isDone() && (refresh || now - checkedAt >= Duration.ofMinutes(10).toNanos()))) {
            checkedAt = now;
            cached = CompletableFuture.supplyAsync(() -> {
                try {
                    return latest();
                } catch (Exception e) {
                    throw new java.util.concurrent.CompletionException(e);
                }
            }, executor);
        }
        return cached;
    }

    CompletableFuture<Path> stage(Release release) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return download(release);
            } catch (Exception e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, executor);
    }

    private Release latest() throws Exception {
        var release = json(read(URI.create(API + "/releases/latest"), "application/vnd.github+json", 1_048_576));
        String tag = release.get("tag_name").getAsString();
        if (!tag.matches("v?[0-9]+\\.[0-9]+\\.[0-9]+")) {
            throw new IOException("Latest release must have a stable vMAJOR.MINOR.PATCH tag");
        }
        var version = Version.parse(tag.replaceFirst("^v", ""));
        if (version.compareTo(current) <= 0) {
            return new Release(version, null, "");
        }
        String name = assetName(version);
        for (var entry : release.getAsJsonArray("assets")) {
            var asset = entry.getAsJsonObject();
            if (name.equals(asset.get("name").getAsString())) {
                var digest = asset.get("digest");
                if (digest == null || digest.isJsonNull() || !digest.getAsString().matches("sha256:[a-f0-9]{64}")) {
                    throw new IOException("Release asset is missing a GitHub SHA-256 digest");
                }
                var url = URI.create("https://github.com/" + REPO + "/releases/download/" + tag + "/" + name);
                return new Release(version, url, digest.getAsString());
            }
        }
        throw new IOException("Latest release is missing " + name);
    }

    private static String assetName(Version version) {
        return "cardboard-compat-patches-" + version.getFriendlyString() + ".jar";
    }

    private Path download(Release release) throws Exception {
        var loader = FabricLoader.getInstance();
        var origin = loader.getModContainer(MOD_ID).orElseThrow().getOrigin().getPaths();
        var mods = loader.getGameDir().resolve("mods").toRealPath();
        if (origin.size() != 1) {
            throw new IOException("Updater requires a standalone JAR in mods/");
        }
        var installed = origin.getFirst().toRealPath();
        if (!installed.getParent().equals(mods) || !installed.getFileName().toString().endsWith(".jar")) {
            throw new IOException("Updater requires a standalone JAR in mods/");
        }
        byte[] bytes = read(release.downloadUrl(), "application/octet-stream", MAX_JAR);
        String digest = ShutdownInstaller.sha256(bytes);
        if (!release.digest().equals(digest)) {
            throw new IOException("Downloaded asset did not match its GitHub SHA-256 digest");
        }
        try (var zip = new ZipInputStream(new java.io.ByteArrayInputStream(bytes))) {
            JsonObject metadata = null;
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if ("fabric.mod.json".equals(entry.getName())) {
                    byte[] data = zip.readNBytes(65_537);
                    if (data.length > 65_536) {
                        throw new IOException("Mod metadata exceeds size limit");
                    }
                    metadata = json(data);
                    break;
                }
            }
            if (metadata == null || !MOD_ID.equals(metadata.get("id").getAsString())
                    || !release.version().getFriendlyString().equals(metadata.get("version").getAsString())) {
                throw new IOException("Release JAR does not match the expected mod ID and version");
            }
            var deps = metadata.getAsJsonObject("depends");
            for (String id : new String[]{"minecraft", "cardboard", "fabricloader", "java", "fabric-api", "mixinextras"}) {
                var required = deps.get(id);
                if (required != null && !VersionPredicate.parse(required.getAsString()).test(
                        loader.getModContainer(id).orElseThrow().getMetadata().getVersion())) {
                    throw new IOException("Release does not support the installed " + id);
                }
            }
        }
        Path destination = mods.resolve(assetName(release.version()));
        if (Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Update destination already exists: " + destination.getFileName());
        }
        Path pending = destination.resolveSibling(destination.getFileName() + ".pending");
        Path temp = Files.createTempFile(mods, "cgf-download-", ".tmp");
        try {
            Files.write(temp, bytes);
            synchronized (this) {
                if (stopping) throw new IOException("Server stopped before the update could be staged");
                Files.move(temp, pending, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                staged = new StagedUpdate(installed, pending, destination, digest);
                return pending;
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    synchronized void applyOnStop() {
        stopping = true;
        if (staged == null) return;
        var log = System.getLogger("CardboardGapsFix");
        var installed = staged.installed();
        try {
            ShutdownInstaller.verify(staged.pending(), staged.digest());
            if (System.getProperty("os.name").startsWith("Windows")) {
                launchInstaller(ShutdownInstaller.sha256(Files.readAllBytes(installed)));
                log.log(System.Logger.Level.INFO, "Windows updater will install after Java exits. "
                        + "Check logs/cgf-update.log before restarting.");
            } else {
                ShutdownInstaller.install(installed, staged.pending(), staged.destination());
                log.log(System.Logger.Level.INFO, "Installed staged update: " + staged.destination().getFileName());
            }
        } catch (Exception e) {
            log.log(System.Logger.Level.ERROR, "Could not install staged update. "
                    + "See " + staged.pending().getFileName(), e);
        }
    }

    private void launchInstaller(String installedDigest) throws IOException {
        var root = Files.createTempDirectory("cgf-installer-");
        var relativeClass = "compat/cardboard/ShutdownInstaller.class";
        var target = root.resolve(relativeClass);
        var logs = Files.createDirectories(FabricLoader.getInstance().getGameDir().resolve("logs"));
        var java = Path.of(System.getProperty("java.home"), "bin", "java.exe");
        try (var input = ReleaseUpdater.class.getResourceAsStream("/" + relativeClass)) {
            if (input == null) throw new IOException("Missing shutdown installer class");
            Files.createDirectories(target.getParent());
            Files.copy(input, target);
            new ProcessBuilder(java.toString(), "-cp", root.toString(), "compat.cardboard.ShutdownInstaller",
                    root.toString(), Long.toString(ProcessHandle.current().pid()), staged.installed().toString(),
                    staged.pending().toString(), staged.destination().toString(), installedDigest, staged.digest())
                    .redirectErrorStream(true).redirectOutput(logs.resolve("cgf-update.log").toFile()).start();
        } catch (IOException e) {
            Files.deleteIfExists(target);
            Files.deleteIfExists(target.getParent());
            Files.deleteIfExists(root.resolve("compat"));
            Files.deleteIfExists(root);
            throw e;
        }
    }

    private byte[] read(URI uri, String accept, int limit) throws Exception {
        for (int redirects = 0; redirects < 4; redirects++) {
            String host = uri.getHost();
            if (!"https".equals(uri.getScheme()) || host == null || uri.getUserInfo() != null
                    || !(host.equals("api.github.com") || host.equals("github.com") || host.endsWith(".githubusercontent.com"))) {
                throw new IOException("Unexpected GitHub download redirect");
            }
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(25))
                    .header("Accept", accept).header("User-Agent", "CardboardGapsFix");

            var response = client.send(request.build(), ignored -> new LimitedBody(limit));
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                uri = uri.resolve(response.headers().firstValue("location").orElseThrow());
            } else if (status == 200) {
                return response.body();
            } else if (status == 429 || (status == 403 && response.headers()
                    .firstValue("x-ratelimit-remaining").filter("0"::equals).isPresent())) {
                throw new IOException("GitHub rate-limited this server. Try the update check again later.");
            } else {
                throw new IOException("GitHub returned HTTP " + status + ". Check public release availability or try again later.");
            }
        }
        throw new IOException("Too many GitHub download redirects");
    }

    private static JsonObject json(byte[] data) {
        return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final java.io.ByteArrayOutputStream data = new java.io.ByteArrayOutputStream();
        private final int limit;
        private java.util.concurrent.Flow.Subscription subscription;

        LimitedBody(int limit) { this.limit = limit; }
        public java.util.concurrent.CompletionStage<byte[]> getBody() { return result; }
        public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }
        public void onNext(java.util.List<java.nio.ByteBuffer> buffers) {
            for (var buffer : buffers) {
                if (buffer.remaining() > limit - data.size()) {
                    subscription.cancel();
                    result.completeExceptionally(new IOException("GitHub response exceeds size limit"));
                    return;
                }
                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                data.writeBytes(chunk);
            }
            subscription.request(1);
        }
        public void onError(Throwable error) { result.completeExceptionally(error); }
        public void onComplete() { result.complete(data.toByteArray()); }
    }
}
