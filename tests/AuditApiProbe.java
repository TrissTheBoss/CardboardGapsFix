package compat.probe;

import com.mojang.authlib.GameProfile;
import io.papermc.paper.math.Position;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class AuditApiProbe {
    static void run(JavaPlugin plugin) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var dimensionResults = new java.util.ArrayList<String>();
        for (var candidate : plugin.getServer().getWorlds()) {
            var attributes = ((org.bukkit.craftbukkit.CraftWorld) candidate).getHandle().environmentAttributes();
            boolean natural = candidate.isNatural();
            boolean expected = attributes.getDimensionValue(net.minecraft.world.attribute.EnvironmentAttributes.CREAKING_ACTIVE)
                    && attributes.getDimensionValue(net.minecraft.world.attribute.EnvironmentAttributes.EYEBLOSSOM_OPEN).toBoolean(true)
                    && attributes.getDimensionValue(net.minecraft.world.attribute.EnvironmentAttributes.NETHER_PORTAL_SPAWNS_PIGLINS);
            require(natural == expected, "incorrect dimension-attribute result for " + candidate.getName());
            dimensionResults.add(candidate.getName() + "=" + natural);
        }
        require(!dimensionResults.isEmpty(), "no dimension available for isNatural probe");
        plugin.getLogger().info("PASS: World.isNatural reads dimension attributes: " + dimensionResults);
        String marker = System.getProperty("cgf.probe.spigot-marker");
        if (marker != null) {
            require(marker.equals(plugin.getServer().spigot().getConfig().getString("cgf-audit-marker")),
                    "Spigot did not load the settings file selected at startup");
            plugin.getLogger().info("PASS: Spigot settings path selected at startup");
        }
        var profile = new GameProfile(UUID.randomUUID(), "CGFApi");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var bukkit = (CraftPlayer) ((org.cardboardpowered.bridge.server.level.ServerPlayerBridge) player).getBukkitEntity();
        var location = new Location(world, 8, 280, 8);
        regionChecks(plugin, bukkit, location, true);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            regionChecks(plugin, bukkit, location, false);
            plugin.getLogger().info("PASS: all region ownership queries distinguish server and async threads");
        });
        require(bukkit.getSentChunkKeys().isEmpty(), "player without a connection unexpectedly had sent chunks");
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false));
        var center = new ChunkPos(0, 0);
        var pending = new ChunkPos(1, 0);
        player.setChunkTrackingView(ChunkTrackingView.of(center, 2));
        player.connection.chunkSender.markChunkPendingToSend(level.getChunk(pending.x(), pending.z()));
        var keys = bukkit.getSentChunkKeys();
        var chunks = bukkit.getSentChunks();
        require(bukkit.isChunkSent(center.pack()) && !bukkit.isChunkSent(pending.pack())
                && !bukkit.isChunkSent(ChunkPos.pack(100, 100)), "sent membership ignored the tracking view or pending queue");
        require(keys.contains(center.pack()) && !keys.contains(pending.pack())
                && keys.equals(chunks.stream().map(chunk -> ChunkPos.pack(chunk.getX(), chunk.getZ())).collect(java.util.stream.Collectors.toSet())),
                "sent chunk keys and wrappers disagreed");
        player.setChunkTrackingView(ChunkTrackingView.EMPTY);
        require(bukkit.getSentChunkKeys().isEmpty() && !bukkit.isChunkSent(center.pack()) && keys.contains(center.pack()),
                "snapshot or tracking view reset was not respected");
        plugin.getLogger().info("PASS: sent chunk API follows native tracked and pending state");

        var victim = (LivingEntity) world.spawnEntity(location, EntityType.PIG);
        class DamageObserver implements Listener {
            private int calls;
            private boolean cancel = true;

            @EventHandler
            public void damage(EntityDamageEvent event) {
                if (!event.getEntity().equals(victim) || event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
                calls++;
                if (cancel) event.setCancelled(true);
            }
        }
        var observer = new DamageObserver();
        plugin.getServer().getPluginManager().registerEvents(observer, plugin);
        try {
            var fall = DamageSource.builder(DamageType.FALL).build();
            double health = victim.getHealth();
            victim.damage(2, fall);
            require(observer.calls == 1 && victim.getHealth() == health, "cancelled typed damage was not respected");
            observer.cancel = false;
            victim.damage(2, fall);
            require(observer.calls == 2 && victim.getHealth() < health, "typed damage did not reach native health");
        } finally {
            HandlerList.unregisterAll(observer);
            victim.remove();
        }
        plugin.getLogger().info("PASS: Bukkit DamageSource overload applies native typed damage and honors cancellation");
    }

    private static void regionChecks(JavaPlugin plugin, CraftPlayer player, Location at, boolean owned) {
        var server = plugin.getServer();
        var world = at.getWorld();
        var pos = Position.block(at);
        require(server.isOwnedByCurrentRegion(world, pos) == owned
                && server.isOwnedByCurrentRegion(world, pos, 1) == owned
                && server.isOwnedByCurrentRegion(at) == owned
                && server.isOwnedByCurrentRegion(at, 1) == owned
                && server.isOwnedByCurrentRegion(world, 0, 0) == owned
                && server.isOwnedByCurrentRegion(world, 0, 0, 1) == owned
                && server.isOwnedByCurrentRegion(world, -1, -1, 1, 1) == owned
                && server.isOwnedByCurrentRegion(player) == owned, "incorrect single-thread region ownership");
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("Audit API probe: " + message);
    }
}
