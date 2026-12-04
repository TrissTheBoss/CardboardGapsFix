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
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.zip.ZipInputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

final class ReleaseUpdater {
    static final String MOD_ID = "cardboard_compat_patches";
    private static final String API = "https://api.github.com/repos/TrissTheBoss/CardboardGapsFix";
    private static final int MAX_JAR = 8 * 1024 * 1024;
    private final String token = System.getenv("CGF_GITHUB_TOKEN");
    final Version current = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().getMetadata().getVersion();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final java.util.concurrent.Executor executor = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "CGF GitHub updater");
        thread.setDaemon(true);
        return thread;
    });
    private CompletableFuture<Release> cached;
    private long checkedAt;

    record Release(Version version, long assetId, String digest) {}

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
            return new Release(version, 0, "");
        }
        String name = "cardboard-compat-patches-" + version.getFriendlyString() + ".jar";
        for (var entry : release.getAsJsonArray("assets")) {
            var asset = entry.getAsJsonObject();
            if (name.equals(asset.get("name").getAsString())) {
                var digest = asset.get("digest");
                if (digest == null || digest.isJsonNull() || !digest.getAsString().matches("sha256:[a-f0-9]{64}")) {
                    throw new IOException("Release asset is missing a GitHub SHA-256 digest");
                }
                return new Release(version, asset.get("id").getAsLong(), digest.getAsString());
            }
        }
        throw new IOException("Latest release is missing " + name);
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
        byte[] bytes = read(URI.create(API + "/releases/assets/" + release.assetId()), "application/octet-stream", MAX_JAR);
        String digest = "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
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
        Path pending = installed.resolveSibling(installed.getFileName() + ".pending");
        Path temp = Files.createTempFile(mods, "cgf-download-", ".tmp");
        try {
            Files.write(temp, bytes);
            return Files.move(temp, pending, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private byte[] read(URI uri, String accept, int limit) throws Exception {
        for (int redirects = 0; redirects < 4; redirects++) {
            String host = uri.getHost();
            if (!"https".equals(uri.getScheme()) || host == null || uri.getUserInfo() != null
                    || !(host.equals("api.github.com") || host.endsWith(".githubusercontent.com"))) {
                throw new IOException("Unexpected GitHub download redirect");
            }
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(25))
                    .header("Accept", accept).header("User-Agent", "CardboardGapsFix");
            // Signed asset redirects must never receive the API credential.
            if (redirects == 0 && token != null && !token.isBlank()) {
                request.header("Authorization", "Bearer " + token.strip());
            }
            var response = client.send(request.build(), ignored -> new LimitedBody(limit));
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                uri = uri.resolve(response.headers().firstValue("location").orElseThrow());
            } else if (status == 200) {
                return response.body();
            } else {
                throw new IOException("GitHub returned HTTP " + status + ". Check release availability and CGF_GITHUB_TOKEN access.");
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
