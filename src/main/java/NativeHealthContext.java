package compat.cardboard;

import java.util.UUID;

public final class NativeHealthContext {
    public static final ThreadLocal<UUID> FALL = new ThreadLocal<>();
    public static final ThreadLocal<UUID> SATIATED = new ThreadLocal<>();

    private NativeHealthContext() {}

    public static void restore(ThreadLocal<UUID> scope, UUID previous) {
        if (previous == null) scope.remove();
        else scope.set(previous);
    }
}
