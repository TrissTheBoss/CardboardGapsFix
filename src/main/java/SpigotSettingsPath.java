package compat.cardboard;

import java.io.File;

public final class SpigotSettingsPath {
    private static File selected;

    private SpigotSettingsPath() {}

    public static void select(File file) {
        selected = file;
    }

    public static File resolve(File requested) {
        return selected != null && requested.equals(new File("spigot.yml")) ? selected : requested;
    }
}
