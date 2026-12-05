package compat.probe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class FluidProbe implements Listener {
    private BlockPos source;
    private BlockPos destination;
    private boolean cancel;
    private int attempts;

    @EventHandler
    public void onSpread(BlockFromToEvent event) {
        var from = event.getBlock();
        var to = event.getToBlock();
        if (!source.equals(new BlockPos(from.getX(), from.getY(), from.getZ()))) return;
        if (destination.equals(new BlockPos(to.getX(), to.getY(), to.getZ()))) attempts++;
        if (cancel) event.setCancelled(true);
    }

    static void run(JavaPlugin plugin) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var probe = new FluidProbe();
        probe.source = new BlockPos(4, 280, 4);
        plugin.getServer().getPluginManager().registerEvents(probe, plugin);
        try {
            probe.check(level, probe.source.below());
            // Flat support makes the native fluid try a horizontal route.
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    level.setBlockAndUpdate(probe.source.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            }
            probe.check(level, probe.source.east());
        } finally {
            HandlerList.unregisterAll(probe);
            for (int x = -6; x <= 6; x++) {
                for (int z = -6; z <= 6; z++) {
                    level.setBlockAndUpdate(probe.source.offset(x, -1, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
        plugin.getLogger().info("PASS: downward and sideways fluid events and cancellation");
    }

    private void check(ServerLevel level, BlockPos target) {
        destination = target;
        try {
            for (boolean denied : new boolean[]{true, false}) {
                cancel = denied;
                attempts = 0;
                level.setBlockAndUpdate(source, Blocks.WATER.defaultBlockState());
                var state = level.getBlockState(source);
                state.getFluidState().tick(level, source, state);
                if (attempts != 1 || level.getFluidState(target).isEmpty() != denied) {
                    throw new IllegalStateException("Wrong fluid event result at " + target + ": denied=" + denied
                            + ", attempts=" + attempts + ", fluid=" + level.getFluidState(target));
                }
                clear(level, target);
            }
        } finally {
            clear(level, target);
        }
    }

    private void clear(ServerLevel level, BlockPos target) {
        level.setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
        for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(source.relative(direction), Blocks.AIR.defaultBlockState());
        }
    }
}
