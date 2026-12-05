package compat.probe;

import com.mojang.authlib.GameProfile;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

final class WorldGuardVehiclePotionProbe {
    static void run(JavaPlugin plugin) {
        check(plugin, 200, State.DENY);
        check(plugin, 216, State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard boat/minecart ride and destruction, and splash potion DENY/ALLOW");
    }

    private static void check(JavaPlugin plugin, int x, State state) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-vehicle-potion-" + x, BlockVector3.at(x - 5, 273, 1),
                BlockVector3.at(x + 5, 287, 22));
        require(regions != null && regions.getRegion(region.getId()) == null, "region setup failed");
        region.setFlag(Flags.RIDE, state);
        region.setFlag(Flags.DESTROY_VEHICLE, state);
        region.setFlag(Flags.POTION_SPLASH, state);
        var profile = new GameProfile(UUID.randomUUID(), "CGFVehicle");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        player.setPos(x + 0.5, 280, 8.5);
        region.getMembers().addPlayer(profile.id());
        regions.addRegion(region);
        boolean denied = state == State.DENY;
        try {
            for (boolean creative : new boolean[]{true, false}) {
                for (var vehicle : new VehicleEntity[]{new Boat(EntityTypes.OAK_BOAT, level, () -> Items.OAK_BOAT),
                        new Minecart(EntityTypes.MINECART, level)}) {
                    vehicle.setPos(x + 0.5, 280, 9.5);
                    try {
                        if (creative) {
                            boolean mounted = player.startRiding(vehicle, true, true);
                            require(mounted != denied && (player.getVehicle() == vehicle) != denied,
                                    vehicle.getType() + " ride " + state + ": result=" + mounted);
                            if (mounted) player.stopRiding();
                        }
                        player.getAbilities().instabuild = creative;
                        vehicle.hurtServer(level, level.damageSources().playerAttack(player), creative ? 1 : 5);
                        require(vehicle.isRemoved() != denied, vehicle.getType() + " destruction " + state
                                + ", creative=" + creative);
                    } finally {
                        vehicle.discard();
                    }
                }
            }
            var target = world.spawnEntity(new Location(world, x + 0.5, 280, 18.5), EntityType.PIG);
            try {
                var victim = (LivingEntity) ((CraftEntity) target).getHandle();
                var potionItem = new ItemStack(Items.SPLASH_POTION);
                potionItem.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.SLOWNESS));
                var potion = new ThrownSplashPotion(level, player, potionItem);
                var impact = new Vec3(x + 0.5, 280, 18.5);
                potion.setPos(impact);
                potion.onHitAsPotion(level, potionItem,
                        new BlockHitResult(impact, Direction.UP, BlockPos.containing(impact).below(), false));
                require(victim.hasEffect(MobEffects.SLOWNESS) != denied, "splash potion " + state);
            } finally {
                target.remove();
            }
        } finally {
            regions.removeRegion(region.getId());
        }
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("WorldGuard vehicle/potion probe: " + message);
    }
}
