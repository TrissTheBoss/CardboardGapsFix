package compat.cardboard;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

public final class MapClassAliases {
    private static final String MAP_VIEW = "org/bukkit/craftbukkit/map/CraftMapView";
    private static final String RENDER_DATA = "org/bukkit/craftbukkit/map/RenderData";
    private static final byte[] MAP_VIEW_BYTES = MAP_VIEW.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] RENDER_DATA_BYTES = RENDER_DATA.getBytes(StandardCharsets.US_ASCII);
    private static final SimpleRemapper ALIASES = new SimpleRemapper(Map.of(
            MAP_VIEW, "org/cardboardpowered/impl/map/MapViewImpl",
            RENDER_DATA, "org/cardboardpowered/impl/map/RenderData"));

    private MapClassAliases() {}

    public static byte[] remap(byte[] input) {
        if (!contains(input, MAP_VIEW_BYTES) && !contains(input, RENDER_DATA_BYTES)) return input;
        var reader = new ClassReader(input);
        var writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, ALIASES), 0);
        return writer.toByteArray();
    }

    private static boolean contains(byte[] bytes, byte[] needle) {
        search: for (int i = 0; i <= bytes.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) continue search;
            }
            return true;
        }
        return false;
    }
}
