package compat.probe;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FrostedIceBlock;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class WorldGuardNaturalProbe implements Listener {
    private final BlockPos target;
    private int events;
    private boolean cancelled;

    private WorldGuardNaturalProbe(BlockPos target) {
        this.target = target;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFade(BlockFadeEvent event) {
        record(event.getBlock(), event.isCancelled());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDecay(LeavesDecayEvent event) {
        record(event.getBlock(), event.isCancelled());
    }

    private void record(org.bukkit.block.Block block, boolean denied) {
        if (block.getX() == target.getX() && block.getY() == target.getY() && block.getZ() == target.getZ()) {
            events++;
            cancelled = denied;
        }
    }

    static void run(JavaPlugin plugin) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var sites = new BlockPos[]{new BlockPos(136, 280, 8), new BlockPos(152, 280, 8)};
        var supports = java.util.Arrays.stream(sites).map(pos -> level.getBlockState(pos.below())).toList();
        for (var site : sites) {
            world.addPluginChunkTicket(site.getX() >> 4, site.getZ() >> 4, plugin);
            level.setBlockAndUpdate(site.below(), Blocks.GLOWSTONE.defaultBlockState());
        }
        // Threaded lighting needs real ticks before a native melt attempt can see the new light.
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            try {
                check(plugin, sites[0], State.DENY);
                check(plugin, sites[1], State.ALLOW);
                plugin.getLogger().info("PASS: WorldGuard snow-melt, ice-melt, frosted-ice-melt and leaf-decay DENY/ALLOW");
            } finally {
                for (int i = 0; i < sites.length; i++) {
                    var site = sites[i];
                    level.setBlockAndUpdate(site.below(), supports.get(i));
                    world.removePluginChunkTicket(site.getX() >> 4, site.getZ() >> 4, plugin);
                }
            }
        }, 60);
    }

    private static void check(JavaPlugin plugin, BlockPos pos, State policy) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-natural-" + pos.getX(),
                BlockVector3.at(pos.getX() - 3, 277, 5), BlockVector3.at(pos.getX() + 3, 283, 11));
        require(regions != null && regions.getRegion(region.getId()) == null, "region setup failed");
        region.setFlag(Flags.SNOW_MELT, policy);
        region.setFlag(Flags.ICE_MELT, policy);
        region.setFlag(Flags.FROSTED_ICE_MELT, policy);
        region.setFlag(Flags.LEAF_DECAY, policy);
        var observer = new WorldGuardNaturalProbe(pos);
        var previous = level.getBlockState(pos);

        regions.addRegion(region);
        plugin.getServer().getPluginManager().registerEvents(observer, plugin);
        boolean denied = policy == State.DENY;
        try {

            for (var block : new net.minecraft.world.level.block.Block[]{Blocks.OAK_LEAVES, Blocks.SNOW, Blocks.ICE, Blocks.FROSTED_ICE}) {
                var before = block.defaultBlockState();
                if (block == Blocks.FROSTED_ICE) before = before.setValue(FrostedIceBlock.AGE, FrostedIceBlock.MAX_AGE);
                level.setBlockAndUpdate(pos, before);

                observer.events = 0;
                if (block == Blocks.FROSTED_ICE) before.tick(level, pos, RandomSource.create(93));
                else before.randomTick(level, pos, RandomSource.create(93));
                var after = level.getBlockState(pos);
                require(observer.events == 1 && observer.cancelled == denied && after.is(block) == denied,
                        block + " " + policy + ": events=" + observer.events + ", cancelled=" + observer.cancelled
                                + ", final=" + after + ", light=" + level.getBrightness(LightLayer.BLOCK, pos));
            }
        } finally {
            HandlerList.unregisterAll(observer);
            regions.removeRegion(region.getId());
            level.setBlockAndUpdate(pos, previous);

        }
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("WorldGuard natural block probe: " + message);
    }
}
