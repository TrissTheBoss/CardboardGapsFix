package compat.cardboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.block.CraftBlockStates;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.cardboardpowered.bridge.world.level.LevelBridge;

@SuppressWarnings("removal") // Cardboard 26.3.0's capture map uses CapturedBlockState.
public final class PlacementDispatch implements AutoCloseable {
    private static final ThreadLocal<PlacementDispatch> ACTIVE = new ThreadLocal<>();
    private final PlacementDispatch parent = ACTIVE.get();
    private final BlockPos clicked;
    private final LinkedHashMap<BlockPos, org.bukkit.craftbukkit.block.CraftBlockState> snapshots = new LinkedHashMap<>();
    private BlockPlaceContext context;
    private boolean finished;
    private boolean dispatching;
    private List<BlockState> replaced;
    private BlockPlaceEvent multiEvent;

    public PlacementDispatch(BlockPlaceContext original) {
        var pos = original.getClickedPos();
        clicked = (original.replacingClickedOnBlock() ? pos : pos.relative(original.getClickedFace().getOpposite())).immutable();
        ACTIVE.set(this);
    }

    public static void begin(BlockPlaceContext context) {
        var active = ACTIVE.get();
        if (active != null && active.context == null) active.context = context;
    }

    public static void capture(ServerLevel level, BlockPos pos) {
        var active = ACTIVE.get();
        if (active != null && !active.finished && active.context != null && active.context.getLevel() == level) {
            active.snapshots.computeIfAbsent(pos.immutable(), key -> CraftBlockStates.getBlockState(level, key));
        }
    }

    private static boolean owns(ServerLevel level, net.minecraft.world.entity.player.Player player) {
        var active = ACTIVE.get();
        return active != null && active.context != null && active.context.getLevel() == level
                && active.context.getPlayer() == player;
    }

    public static boolean deferEvent(ServerLevel level, net.minecraft.world.entity.player.Player player) {
        if (!owns(level, player)) return false;
        var active = ACTIVE.get();
        return !active.finished && active.snapshots.containsKey(active.context.getClickedPos());
    }

    public static BlockPlaceEvent combineEvent(BlockPlaceEvent single) {
        var active = ACTIVE.get();
        if (active == null || !active.dispatching) return single;
        active.dispatching = false;
        if (active.replaced.size() < 2) return single;
        active.multiEvent = new BlockMultiPlaceEvent(active.replaced, single.getBlockAgainst(), single.getItemInHand(),
                single.getPlayer(), single.canBuild(), single.getHand());
        return active.multiEvent;
    }

    public static boolean finish() {
        var active = ACTIVE.get();
        if (active == null || active.context == null || active.finished) return true;
        active.finished = true;
        return active.dispatch();
    }

    private boolean dispatch() {
        var level = (ServerLevel) context.getLevel();
        var bridge = (LevelBridge) level;
        var primary = context.getClickedPos();
        var first = snapshots.get(primary);
        if (first == null) return true;
        replaced = new ArrayList<>();
        replaced.add(first);
        snapshots.forEach((pos, snapshot) -> {
            if (!pos.equals(primary) && snapshot.getHandle() != level.getBlockState(pos)) replaced.add(snapshot);
        });
        boolean capturing = bridge.isCaptureBlockStates_BF();
        bridge.setCaptureBlockStates_BF(false);
        try {
            dispatching = true;
            var event = CraftEventFactory.callBlockPlaceEvent(level, context.getPlayer(), context.getHand(), first, clicked);
            dispatching = false;
            if (multiEvent != null) event = multiEvent;
            if (!event.isCancelled() && event.canBuild()) return true;
            for (var state : replaced.reversed()) state.update(true, false);
            if (context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer player && player.connection != null) {
                player.containerMenu.sendAllDataToRemote();
            }
            return false;
        } finally {
            dispatching = false;
            // The ItemStack fallback must not replay any part of this placement.
            snapshots.keySet().forEach(bridge.getCapturedBlockStates_BF()::remove);
            bridge.setCaptureBlockStates_BF(capturing);
        }
    }

    @Override
    public void close() {
        if (parent == null) ACTIVE.remove();
        else ACTIVE.set(parent);
    }
}
