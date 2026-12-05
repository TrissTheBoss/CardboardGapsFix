package compat.probe;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag.State;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.BreezeWindCharge;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.craftbukkit.CraftServer;

import org.bukkit.plugin.java.JavaPlugin;

final class WorldGuardWindProbe {
    static void run(JavaPlugin plugin) {
        var world = plugin.getServer().getWorlds().getFirst();
        int denyX = 168;
        int allowX = 184;
        world.addPluginChunkTicket(denyX >> 4, 0, plugin);
        world.addPluginChunkTicket(allowX >> 4, 0, plugin);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            try {
                check(plugin, denyX, State.DENY);
                check(plugin, allowX, State.ALLOW);
                plugin.getLogger().info("PASS: WorldGuard player and breeze wind charge block triggers and knockback DENY/ALLOW");
            } finally {
                world.removePluginChunkTicket(denyX >> 4, 0, plugin);
                world.removePluginChunkTicket(allowX >> 4, 0, plugin);
            }
        }, 65);
    }

    private static void check(JavaPlugin plugin, int x, State policy) {
        var level = ((CraftServer) plugin.getServer()).getServer().overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-wind-" + x, BlockVector3.at(x - 6, 273, 1),
                BlockVector3.at(x + 6, 287, 15));
        require(regions != null && regions.getRegion(region.getId()) == null, "region setup failed");
        region.setFlag(Flags.WIND_CHARGE_BURST, policy);
        region.setFlag(Flags.BREEZE_WIND_CHARGE, policy);
        var pos = new BlockPos(x, 280, 8);
        var old = level.getBlockState(pos);
        var floor = level.getBlockState(pos.below());
        var center = Vec3.atCenterOf(pos).add(0.25, 0, 0);
        var profile = new GameProfile(UUID.randomUUID(), "CGFWind");
        var server = level.getServer();
        var victim = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var impulses = new java.util.ArrayList<Vec3>();
        var decisions = new java.util.ArrayList<String>();
        var listener = new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
            public void onPaper(io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent event) {
                if (event.getEntity().getUniqueId().equals(profile.id())) decisions.add("Paper:" + event.isCancelled());
            }

            @SuppressWarnings("removal")
            @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
            public void onBukkit(org.bukkit.event.entity.EntityKnockbackByEntityEvent event) {
                if (event.getEntity().getUniqueId().equals(profile.id())) decisions.add("Bukkit:" + event.isCancelled());
            }
        };
        victim.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                victim, CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet) {
                if (packet instanceof net.minecraft.network.protocol.game.ClientboundExplodePacket blast) {
                    impulses.add(blast.playerKnockback().orElse(Vec3.ZERO));
                }
            }
        };
        victim.setPos(x + 1.5, 280.5, 8.5);
        victim.getAbilities().flying = false;
        level.addNewPlayer(victim);
        var lever = Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR);
        boolean denied = policy == State.DENY;
        regions.addRegion(region);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        try {
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            for (boolean breeze : new boolean[]{false, true}) {
                level.setBlockAndUpdate(pos, lever);
                victim.setDeltaMovement(Vec3.ZERO);
                impulses.clear();
                decisions.clear();
                if (breeze) {
                    class ProbeCharge extends BreezeWindCharge {
                        ProbeCharge() { super(EntityTypes.BREEZE_WIND_CHARGE, level); }
                        void burst() { setPos(center); explode(center); }
                    }
                    new ProbeCharge().burst();
                } else {
                    class ProbeCharge extends WindCharge {
                        ProbeCharge() { super(EntityTypes.WIND_CHARGE, level); }
                        void burst() { setPos(center); explode(center); }
                    }
                    new ProbeCharge().burst();
                }
                require(level.getBlockState(pos).getValue(LeverBlock.POWERED) != denied,
                        "block trigger " + policy + ", breeze=" + breeze);
                require(!decisions.isEmpty() && (victim.getDeltaMovement().lengthSqr() == 0) == denied
                                && (denied ? impulses.stream().allMatch(v -> v.lengthSqr() == 0)
                                        : impulses.stream().anyMatch(v -> v.lengthSqr() > 0)),
                        "knockback " + policy + ", breeze=" + breeze + ", motion=" + victim.getDeltaMovement()
                                + ", packets=" + impulses + ", decisions=" + decisions
                                + ", tracked=" + level.getEntities(null, victim.getBoundingBox().inflate(0.1)).contains(victim)
                                + ", spectator=" + victim.isSpectator() + ", flying=" + victim.getAbilities().flying);
            }
        } finally {
            org.bukkit.event.HandlerList.unregisterAll(listener);
            level.removePlayerImmediately(victim, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            regions.removeRegion(region.getId());
            level.setBlockAndUpdate(pos, old);
            level.setBlockAndUpdate(pos.below(), floor);
        }
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("WorldGuard wind charge probe: " + message);
    }
}
