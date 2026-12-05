package compat.cardboard;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/** Runs in a separate JVM on hosts that lock loaded JARs until process exit. */
public final class ShutdownInstaller {
    private ShutdownInstaller() {}

    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        var installed = Path.of(args[2]);
        var pending = Path.of(args[3]);
        var destination = Path.of(args[4]);
        try {
            var parent = ProcessHandle.of(Long.parseLong(args[1]));
            if (parent.isPresent()) parent.get().onExit().get(2, TimeUnit.MINUTES);
            verify(installed, args[5]);
            verify(pending, args[6]);
            for (int attempt = 0; ; attempt++) {
                try {
                    install(installed, pending, destination);
                    System.out.println("[CGF] Installed staged update: " + destination.getFileName());
                    break;
                } catch (FileSystemException e) {
                    if (attempt >= 19) throw e;
                    Thread.sleep(100);
                }
            }
        } finally {
            Files.deleteIfExists(root.resolve("compat/cardboard/ShutdownInstaller.class"));
            Files.deleteIfExists(root.resolve("compat/cardboard"));
            Files.deleteIfExists(root.resolve("compat"));
            Files.deleteIfExists(root);
        }
    }

    static void install(Path installed, Path pending, Path destination) throws IOException {
        if (Files.exists(destination, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Update destination already exists: " + destination.getFileName());
        }
        var backup = installed.resolveSibling(installed.getFileName() + ".bak");
        Files.move(installed, backup, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.move(pending, destination, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            try {
                Files.move(backup, installed, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException rollback) {
                failure.addSuppressed(rollback);
                throw new IOException("Update rollback failed; restore " + backup.getFileName(), failure);
            }
            throw failure;
        }
    }

    static void verify(Path path, String digest) throws Exception {
        try (var input = Files.newInputStream(path)) {
            byte[] data = input.readNBytes(8 * 1024 * 1024 + 1);
            if (data.length > 8 * 1024 * 1024 || !digest.equals(sha256(data))) {
                throw new IOException("Update file changed or exceeded the size limit: " + path.getFileName());
            }
        }
    }

    static String sha256(byte[] bytes) throws java.security.NoSuchAlgorithmException {
        return "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
