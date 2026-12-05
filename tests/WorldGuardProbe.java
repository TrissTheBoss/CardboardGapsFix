package compat.probe;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class WorldGuardProbe implements Listener {
    private final BlockPos fire;
    private final BlockPos fuel;
    private final BlockPos trail;

    private WorldGuardProbe(BlockPos fire) {
        this.fire = fire;
        this.fuel = fire.east();
        this.trail = fire.south(3);
    }
    private int burns;
    private int trails;
    private boolean burnCancelled;
    private boolean trailCancelled;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBurn(BlockBurnEvent event) {
        if (!at(event.getBlock(), fuel)) return;
        require(at(event.getIgnitingBlock(), fire), "wrong igniting block");
        burns++;
        burnCancelled = event.isCancelled();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTrail(EntityBlockFormEvent event) {
        if (!at(event.getBlock(), trail)) return;
        require(event.getEntity() instanceof org.bukkit.entity.Snowman, "wrong trail actor");
        trails++;
        trailCancelled = event.isCancelled();
    }

    static void run(JavaPlugin plugin) {
        // Independent sites prevent WorldGuard's short-lived point query cache from reusing a result.
        check(plugin, new BlockPos(8, 280, 8), State.DENY);
        check(plugin, new BlockPos(24, 280, 8), State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard fire-spread and snowman-trails DENY/ALLOW on native block changes");
        mechanical(plugin, 40, State.DENY);
        mechanical(plugin, 56, State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard loaded piston extension and TNT block damage DENY/ALLOW");
        checkPrimeCancellation(plugin);
        WorldGuardInteractionProbe.run(plugin);
        WorldGuardNaturalProbe.run(plugin);
        WorldGuardWindProbe.run(plugin);
        WorldGuardVehiclePotionProbe.run(plugin);
        WorldGuardBlockMutationProbe.run(plugin);
        hardening(plugin, 104, State.DENY);
        hardening(plugin, 120, State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard lava-harden DENY/ALLOW for obsidian, cobblestone and basalt");
    }

    private static void check(JavaPlugin plugin, BlockPos fire, State flagState) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer()
                .get(BukkitAdapter.adapt(plugin.getServer().getWorlds().getFirst()));
        require(regions != null, "region manager not loaded");
        var region = new ProtectedCuboidRegion("cgf-hook-probe-" + fire.getX(),
                BlockVector3.at(fire.getX() - 2, 278, 6), BlockVector3.at(fire.getX() + 4, 282, 14));
        require(regions.getRegion(region.getId()) == null, "probe region already exists");
        var probe = new WorldGuardProbe(fire);
        var fuel = probe.fuel;
        var trail = probe.trail;
        region.setFlag(Flags.FIRE_SPREAD, flagState);
        region.setFlag(Flags.SNOWMAN_TRAILS, flagState);
        var rules = level.getGameRules();
        int fireRadius = rules.get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER);
        boolean griefing = rules.get(GameRules.MOB_GRIEFING);
        var golem = new SnowGolem(EntityTypes.SNOW_GOLEM, level);
        var testBlocks = new BlockPos[]{fire, fire.below(), fuel, trail, trail.below()};
        var snapshots = java.util.Arrays.stream(testBlocks).map(level::getBlockState).toList();
        regions.addRegion(region);
        plugin.getServer().getPluginManager().registerEvents(probe, plugin);
        try {
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, -1, server);
            rules.set(GameRules.MOB_GRIEFING, true, server);
            boolean deny = flagState == State.DENY;
            level.setBlockAndUpdate(fire.below(), Blocks.NETHERRACK.defaultBlockState());
            level.setBlockAndUpdate(trail.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(fire, Blocks.FIRE.defaultBlockState());
            level.setBlockAndUpdate(fuel, Blocks.OAK_LEAVES.defaultBlockState());
            level.setBlockAndUpdate(trail, Blocks.AIR.defaultBlockState());
            var random = RandomSource.create(93);
            for (int i = 0; i < 128 && probe.burns == 0; i++) {
                level.getBlockState(fire).tick(level, fire, random);
            }
            require(probe.burns == 1 && probe.burnCancelled == deny
                    && level.getBlockState(fuel).is(Blocks.OAK_LEAVES) == deny,
                    "fire " + flagState + ": events=" + probe.burns + ", cancelled=" + probe.burnCancelled
                            + ", fuel=" + level.getBlockState(fuel));
            golem.setPos(trail.getX() + 0.5, trail.getY(), trail.getZ() + 0.5);
            golem.aiStep();
            require(probe.trails == (deny ? 4 : 1) && probe.trailCancelled == deny
                    && level.getBlockState(trail).is(Blocks.SNOW) == !deny,
                    "snow " + flagState + ": events=" + probe.trails + ", cancelled=" + probe.trailCancelled
                            + ", trail=" + level.getBlockState(trail));
        } finally {
            HandlerList.unregisterAll(probe);
            regions.removeRegion(region.getId());
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, fireRadius, server);
            rules.set(GameRules.MOB_GRIEFING, griefing, server);
            for (int i = 0; i < testBlocks.length; i++) level.setBlockAndUpdate(testBlocks[i], snapshots.get(i));
        }
    }

    private static void mechanical(JavaPlugin plugin, int x, State state) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-mechanical-" + x, BlockVector3.at(x - 6, 273, 2),
                BlockVector3.at(x + 6, 287, 22));
        require(regions.getRegion(region.getId()) == null, "mechanical region already exists");
        region.setFlag(Flags.PISTONS, state);
        region.setFlag(Flags.TNT, state);
        regions.addRegion(region);
        var pos = new BlockPos(x, 280, 8);
        var blast = new BlockPos(x, 280, 18);
        var east = net.minecraft.core.Direction.EAST;
        var affected = new BlockPos[]{pos, pos.west(), pos.east(), pos.east(2), blast.east()};
        var snapshots = java.util.Arrays.stream(affected).map(level::getBlockState).toList();
        var piston = Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.DirectionalBlock.FACING, east);
        boolean denied = state == State.DENY;
        try {
            level.setBlockAndUpdate(pos, piston);
            level.setBlockAndUpdate(pos.east(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            boolean fired = piston.triggerEvent(level, pos, 0, east.get3DDataValue());
            require(fired != denied && level.getBlockState(pos).getValue(
                    net.minecraft.world.level.block.piston.PistonBaseBlock.EXTENDED) != denied,
                    "loaded piston " + state + ": fired=" + fired);
            level.setBlockAndUpdate(blast.east(), Blocks.GLASS.defaultBlockState());
            var tnt = new net.minecraft.world.entity.item.PrimedTnt(level, x + 0.5, 280.5, 18.5, null);
            tnt.setFuse(1);
            tnt.tick();
            require(level.getBlockState(blast.east()).is(Blocks.GLASS) == denied, "TNT block damage " + state);
        } finally {
            regions.removeRegion(region.getId());
            for (int i = 0; i < affected.length; i++) level.setBlockAndUpdate(affected[i], snapshots.get(i));
        }
    }

    private static void checkPrimeCancellation(JavaPlugin plugin) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var origin = new BlockPos(56, 280, 18);
        var target = origin.east();
        var snapshot = level.getBlockState(target);
        var tnt = new net.minecraft.world.entity.item.PrimedTnt(level, 56.5, 280.5, 18.5, null);
        var listener = new Listener() {
            private int count;

            @EventHandler
            public void onPrime(org.bukkit.event.entity.ExplosionPrimeEvent event) {
                if (!event.getEntity().getUniqueId().equals(tnt.getUUID())) return;
                count++;
                event.setCancelled(true);
            }
        };
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        try {
            level.setBlockAndUpdate(target, Blocks.GLASS.defaultBlockState());
            tnt.setFuse(1);
            tnt.tick();
            require(listener.count == 1 && level.getBlockState(target).is(Blocks.GLASS),
                    "TNT ExplosionPrimeEvent cancellation did not prevent block destruction");
        } finally {
            HandlerList.unregisterAll(listener);
            level.setBlockAndUpdate(target, snapshot);
        }
        plugin.getLogger().info("PASS: cancelling native TNT ExplosionPrimeEvent prevents blast");
    }

    private static void hardening(JavaPlugin plugin, int x, State state) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-hardening-" + x, BlockVector3.at(x - 2, 278, 6),
                BlockVector3.at(x + 2, 282, 10));
        require(regions.getRegion(region.getId()) == null, "lava region already exists");
        region.setFlag(Flags.LAVA_HARDEN, state);
        var pos = new BlockPos(x, 280, 8);
        var affected = new BlockPos[]{pos, pos.below(), pos.east()};
        var snapshots = java.util.Arrays.stream(affected).map(level::getBlockState).toList();
        regions.addRegion(region);
        try {
            for (var product : new net.minecraft.world.level.block.Block[]{Blocks.OBSIDIAN, Blocks.COBBLESTONE, Blocks.BASALT}) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                boolean basalt = product == Blocks.BASALT;
                level.setBlockAndUpdate(pos.below(), (basalt ? Blocks.SOUL_SOIL : Blocks.STONE).defaultBlockState());
                level.setBlockAndUpdate(pos.east(), (basalt ? Blocks.BLUE_ICE : Blocks.WATER).defaultBlockState());
                var lava = Blocks.LAVA.defaultBlockState();
                if (product == Blocks.COBBLESTONE) {
                    lava = lava.setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 1);
                }
                level.setBlockAndUpdate(pos, lava);
                require(level.getBlockState(pos).is(state == State.DENY ? Blocks.LAVA : product),
                        "lava hardening " + state + " to " + product + ": " + level.getBlockState(pos));
            }
        } finally {
            regions.removeRegion(region.getId());
            for (int i = 0; i < affected.length; i++) level.setBlockAndUpdate(affected[i], snapshots.get(i));
        }
    }

    private static boolean at(org.bukkit.block.Block block, BlockPos pos) {
        return block != null && block.getX() == pos.getX() && block.getY() == pos.getY() && block.getZ() == pos.getZ();
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException("WorldGuard hook probe: " + detail);
    }
}
