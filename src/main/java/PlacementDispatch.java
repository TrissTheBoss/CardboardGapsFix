package compat.cardboard;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.bukkit.craftbukkit.block.CapturedBlockState;
import org.cardboardpowered.bridge.world.level.LevelBridge;

@SuppressWarnings("removal") // Cardboard 26.3.0's capture map uses CapturedBlockState.
public final class PlacementDispatch implements AutoCloseable {
    private static final ThreadLocal<PlacementDispatch> ACTIVE = new ThreadLocal<>();

    private final PlacementDispatch parent = ACTIVE.get();
    private final LevelBridge level;
    private final Player player;
    private final BlockPos clicked;
    private BlockPos dispatchedPos;
    private CapturedBlockState dispatchedSnapshot;
    private boolean observed;

    public PlacementDispatch(LevelBridge level, Player player, BlockPos clicked) {
        this.level = level;
        this.player = player;
        this.clicked = clicked.immutable();
        ACTIVE.set(this);
    }

    public static BlockPos clickedBlock(ServerLevel level, Player player, BlockPos original) {
        var active = ACTIVE.get();
        return active != null && active.level == (Object) level && active.player == player
                ? active.clicked : original;
    }

    public static void beforeDispatch(ServerLevel level, Player player, BlockPos pos) {
        PlacementDispatch active = ACTIVE.get();
        if (active == null || active.level != (Object) level || active.player != player
                || active.observed) {
            return;
        }
        active.observed = true;
        active.dispatchedPos = pos;
        active.dispatchedSnapshot = active.level.getCapturedBlockStates_BF().get(pos);
    }

    @Override
    public void close() {
        if (parent == null) {
            ACTIVE.remove();
        } else {
            ACTIVE.set(parent);
        }
        var captured = level.getCapturedBlockStates_BF();
        // ItemStack.useOn would dispatch again for this same snapshot. Leave
        // multi-block captures alone rather than hiding changes not yet reported.
        if (dispatchedSnapshot != null && captured.size() == 1) {
            captured.remove(dispatchedPos, dispatchedSnapshot);
        }
    }
}
