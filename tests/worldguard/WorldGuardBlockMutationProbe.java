package compat.probe;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Tilt;
import net.minecraft.world.level.gamerules.GameRules;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class WorldGuardBlockMutationProbe implements Listener {
    private BlockPos target;
    private int attempts;
    private BlockIgniteEvent.IgniteCause cause;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onIgnite(BlockIgniteEvent event) {
        if (event.getCause() == cause && matches(event.getBlock())) attempts++;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSpread(BlockSpreadEvent event) {
        if (cause == null && matches(event.getBlock())) attempts++;
    }

    private boolean matches(org.bukkit.block.Block block) {
        return target != null && target.getX() == block.getX() && target.getY() == block.getY() && target.getZ() == block.getZ();
    }

    static void run(JavaPlugin plugin) {
        check(plugin, 232, State.DENY);
        check(plugin, 248, State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard soil dryness, trampling, dripleaf tilt, coral fade, grass and fire spread, and lava ignition DENY/ALLOW");
    }

    private static void check(JavaPlugin plugin, int x, State policy) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-mutation-" + x, BlockVector3.at(x - 7, 275, 1),
                BlockVector3.at(x + 7, 285, 23));
        require(regions != null && regions.getRegion(region.getId()) == null, "region setup failed");
        boolean denied = policy == State.DENY;
        for (var flag : new com.sk89q.worldguard.protection.flags.StateFlag[]{Flags.SOIL_DRY,
                Flags.TRAMPLE_BLOCKS, Flags.USE_DRIPLEAF, Flags.CORAL_FADE, Flags.GRASS_SPREAD, Flags.FIRE_SPREAD, Flags.LAVA_FIRE}) {
            region.setFlag(flag, policy);
        }
        var probe = new WorldGuardBlockMutationProbe();
        var pos = new BlockPos(x, 280, 8);
        var saved = new java.util.LinkedHashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int dx = -4; dx <= 4; dx++) for (int dy = -2; dy <= 4; dy++) for (int dz = -4; dz <= 4; dz++) {
            var p = pos.offset(dx, dy, dz);
            saved.put(p, level.getBlockState(p));
        }
        var rules = level.getGameRules();
        int oldFire = rules.get(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER);
        boolean oldGrief = rules.get(GameRules.MOB_GRIEFING);
        regions.addRegion(region);
        plugin.getServer().getPluginManager().registerEvents(probe, plugin);
        var random = RandomSource.create(93);
        try {
            rules.set(GameRules.MOB_GRIEFING, true, server);
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, -1, server);
            var farmland = Blocks.FARMLAND.defaultBlockState();
            level.setBlockAndUpdate(pos, farmland);
            farmland.randomTick(level, pos, random);
            outcome(level, pos, Blocks.FARMLAND, denied, "soil-dry");
            level.setBlockAndUpdate(pos, farmland);
            var actor = new IronGolem(EntityTypes.IRON_GOLEM, level);
            actor.setPos(pos.getX() + 0.5, 280.8, 8.5);
            ((FarmlandBlock) Blocks.FARMLAND).fallOn(level, farmland, pos, actor, 2);
            outcome(level, pos, Blocks.FARMLAND, denied, "block-trampling");
            level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
            var leaf = Blocks.BIG_DRIPLEAF.defaultBlockState();
            level.setBlockAndUpdate(pos, leaf);
            actor.setOnGround(true);
            leaf.entityInside(level, pos, actor, InsideBlockEffectApplier.NOOP, true);
            require((level.getBlockState(pos).getValue(BlockStateProperties.TILT) == Tilt.NONE) == denied,
                    "use-dripleaf " + policy + ": " + level.getBlockState(pos));
            var coral = Blocks.TUBE_CORAL_BLOCK.defaultBlockState();
            level.setBlockAndUpdate(pos, coral);
            coral.tick(level, pos, random);
            outcome(level, pos, Blocks.TUBE_CORAL_BLOCK, denied, "coral-fade");
            var grass = Blocks.GRASS_BLOCK.defaultBlockState();
            level.setBlockAndUpdate(pos, grass);
            probe.target = pos.east();
            level.setBlockAndUpdate(probe.target, Blocks.DIRT.defaultBlockState());
            for (int i = 0; i < 128 && probe.attempts == 0; i++) grass.randomTick(level, pos, random);
            require(probe.attempts > 0, "no native grass spread attempt");
            outcome(level, probe.target, Blocks.DIRT, denied, "grass-growth");
            probe.attempts = 0;
            probe.cause = BlockIgniteEvent.IgniteCause.SPREAD;
            probe.target = pos.east().south();
            level.setBlockAndUpdate(pos.below(), Blocks.NETHERRACK.defaultBlockState());
            level.setBlockAndUpdate(probe.target.below(), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
            for (int i = 0; i < 256 && probe.attempts == 0; i++) level.getBlockState(pos).tick(level, pos, random);
            require(probe.attempts > 0, "no native fire spread attempt");
            outcome(level, probe.target, Blocks.FIRE, !denied, "fire-spread");
            level.setBlockAndUpdate(probe.target, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(probe.target.below(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
            probe.attempts = 0;
            probe.cause = BlockIgniteEvent.IgniteCause.LAVA;
            probe.target = pos.east().above();
            level.setBlockAndUpdate(pos.east(), Blocks.OAK_PLANKS.defaultBlockState());
            var lava = level.getFluidState(pos);
            for (int i = 0; i < 256 && probe.attempts == 0; i++) ((net.minecraft.world.level.material.LavaFluid) lava.getType()).randomTick(level, pos, lava, random);
            require(probe.attempts > 0, "no native lava ignition attempt");
            outcome(level, probe.target, Blocks.FIRE, !denied, "lava-fire");
        } finally {
            HandlerList.unregisterAll(probe);
            regions.removeRegion(region.getId());
            saved.forEach(level::setBlockAndUpdate);
            rules.set(GameRules.MOB_GRIEFING, oldGrief, server);
            rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, oldFire, server);
        }
    }

    private static void outcome(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.Block block,
            boolean expected, String name) {
        require(level.getBlockState(pos).is(block) == expected,
                name + " expected " + (expected ? "" : "not ") + block + ", got " + level.getBlockState(pos));
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("WorldGuard block mutation probe: " + message);
    }
}
