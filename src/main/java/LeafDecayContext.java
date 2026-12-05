package compat.cardboard;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

public final class LeafDecayContext {
    public static final ThreadLocal<LeafDecayContext> ACTIVE = new ThreadLocal<>();
    public final ServerLevel level;
    public final BlockPos pos;
    public boolean denied;

    public LeafDecayContext(ServerLevel level, BlockPos pos) {
        this.level = level;
        this.pos = pos;
    }
}
