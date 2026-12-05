package compat.cardboard;

import net.minecraft.world.entity.LivingEntity;

public final class ChorusTeleportContext {
    public static final ThreadLocal<LivingEntity> ACTOR = new ThreadLocal<>();

    private ChorusTeleportContext() {}
}
