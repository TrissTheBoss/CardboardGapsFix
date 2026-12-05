package compat.probe;

import com.mojang.authlib.GameProfile;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.plugin.java.JavaPlugin;

final class WorldGuardRemainingProbe {
    static void run(JavaPlugin plugin) {
        check(plugin, 264, State.DENY);
        check(plugin, 280, State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard falling damage, natural regeneration, chorus fruit and mob grief DENY/ALLOW");
    }

    private static void check(JavaPlugin plugin, int x, State policy) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-mob-health-" + x,
                BlockVector3.at(x - 6, 273, 1), BlockVector3.at(x + 6, 288, 23));
        require(regions != null && regions.getRegion(region.getId()) == null, "region setup failed");
        for (var flag : new StateFlag[]{Flags.FALL_DAMAGE, Flags.HEALTH_REGEN, Flags.CHORUS_TELEPORT,
                Flags.WITHER_DAMAGE, Flags.ENDER_BUILD, Flags.RAVAGER_RAVAGE}) region.setFlag(flag, policy);
        var profile = new GameProfile(UUID.randomUUID(), "CGFRemaining");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet) {}

            @Override
            public boolean hasClientLoaded() { return true; }
        };
        player.setPos(x + 0.5, 280, 8.5);
        ((org.cardboardpowered.bridge.world.entity.EntityBridge) player).setValid(true);
        region.getMembers().addPlayer(profile.id());
        var saved = new LinkedHashMap<BlockPos, BlockState>();
        var rules = level.getGameRules();
        boolean oldGrief = rules.get(GameRules.MOB_GRIEFING);
        boolean oldRegen = rules.get(GameRules.NATURAL_HEALTH_REGENERATION);
        boolean deny = policy == State.DENY;
        regions.addRegion(region);
        try {
            rules.set(GameRules.MOB_GRIEFING, true, server);
            rules.set(GameRules.NATURAL_HEALTH_REGENERATION, true, server);
            player.setHealth(16);
            player.hurtServer(level, level.damageSources().fall(), 4);
            require((player.getHealth() == 16) == deny, "fall damage " + policy + ": health=" + player.getHealth());
            player.setHealth(12);
            var food = new FoodData();
            food.setFoodLevel(20);
            food.setSaturation(10);
            for (int i = 0; i < 10; i++) food.tick(player);
            require((player.getHealth() == 12) == deny, "satiated regeneration " + policy + ": health=" + player.getHealth());
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                put(level, saved, new BlockPos(x + dx, 279, 8 + dz), Blocks.STONE.defaultBlockState());
            }
            var from = player.position();
            boolean moved = new TeleportRandomlyConsumeEffect(3, false).apply(level, new ItemStack(Items.CHORUS_FRUIT), player);
            require(moved != deny && player.position().equals(from) == deny, "chorus fruit " + policy + ": " + player.position());
            checkMobGrief(level, x, deny, saved);
        } finally {
            regions.removeRegion(region.getId());
            saved.forEach(level::setBlockAndUpdate);
            rules.set(GameRules.MOB_GRIEFING, oldGrief, server);
            rules.set(GameRules.NATURAL_HEALTH_REGENERATION, oldRegen, server);
        }
    }

    private static void checkMobGrief(ServerLevel level, int x, boolean deny, LinkedHashMap<BlockPos, BlockState> saved) {
        var crop = new BlockPos(x, 280, 14);
        put(level, saved, crop.below(), Blocks.FARMLAND.defaultBlockState());
        put(level, saved, crop, Blocks.WHEAT.defaultBlockState());
        var ravager = new Ravager(EntityTypes.RAVAGER, level);
        ravager.setPos(x + 0.5, 280, 14.5);
        level.getBlockState(crop).entityInside(level, crop, ravager, InsideBlockEffectApplier.NOOP, true);
        require(level.getBlockState(crop).is(Blocks.WHEAT) == deny, "ravager crop grief: deny=" + deny);

        class ProbeWither extends WitherBoss {
            ProbeWither() { super(EntityTypes.WITHER, level); }
            void attackBlocks() { customServerAiStep(level); }
        }
        var wither = new ProbeWither();
        wither.setPos(x + 0.5, 280, 17.5);
        var obstruction = new BlockPos(x, 280, 17).east();
        put(level, saved, obstruction, Blocks.STONE.defaultBlockState());
        try {
            var timer = WitherBoss.class.getDeclaredField("destroyBlocksTick");
            timer.setAccessible(true);
            timer.setInt(wither, 1);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not arm native Wither block clearing", e);
        }
        wither.attackBlocks();
        require(level.getBlockState(obstruction).is(Blocks.STONE) == deny, "wither block clearing: deny=" + deny);

        var enderman = new Enderman(EntityTypes.ENDERMAN, level);
        enderman.setPos(x + 0.5, 280, 20.5);
        var random = enderman.getRandom();
        long seed = 93;
        random.setSeed(seed);
        var target = BlockPos.containing(enderman.getX() - 2 + random.nextDouble() * 4,
                enderman.getY() + random.nextDouble() * 3, enderman.getZ() - 2 + random.nextDouble() * 4);
        put(level, saved, target, Blocks.DIRT.defaultBlockState());
        random.setSeed(seed);
        goal(enderman, "EndermanTakeBlockGoal").tick();
        require(level.getBlockState(target).is(Blocks.DIRT) == deny && (enderman.getCarriedBlock() == null) == deny,
                "enderman pickup: deny=" + deny + ", target=" + target);
        enderman.setCarriedBlock(Blocks.DIRT.defaultBlockState());
        random.setSeed(seed);
        var placement = BlockPos.containing(enderman.getX() - 1 + random.nextDouble() * 2,
                enderman.getY() + random.nextDouble() * 2, enderman.getZ() - 1 + random.nextDouble() * 2);
        put(level, saved, placement.below(), Blocks.STONE.defaultBlockState());
        put(level, saved, placement, Blocks.AIR.defaultBlockState());
        random.setSeed(seed);
        goal(enderman, "EndermanLeaveBlockGoal").tick();
        require(level.getBlockState(placement).is(Blocks.DIRT) != deny && (enderman.getCarriedBlock() != null) == deny,
                "enderman placement: deny=" + deny + ", target=" + placement);
    }

    private static Goal goal(Enderman enderman, String name) {
        try {
            var goal = Class.forName(Enderman.class.getName() + "$" + name).getDeclaredConstructor(Enderman.class);
            goal.setAccessible(true);
            return (Goal) goal.newInstance(enderman);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not create native Enderman goal " + name, e);
        }
    }

    private static void put(ServerLevel level, LinkedHashMap<BlockPos, BlockState> saved, BlockPos pos, BlockState state) {
        saved.putIfAbsent(pos, level.getBlockState(pos));
        level.setBlockAndUpdate(pos, state);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("WorldGuard remaining path probe: " + message);
    }
}
