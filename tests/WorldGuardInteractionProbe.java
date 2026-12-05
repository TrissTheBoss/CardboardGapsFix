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
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.cardboardpowered.bridge.world.entity.EntityBridge;

final class WorldGuardInteractionProbe implements Listener {
    private final UUID actor;
    private PlayerInteractEvent interaction;
    private int calls;
    private int pearlTeleports;
    private boolean pearlCancelled;

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
        if (event.getPlayer().getUniqueId().equals(actor)
                && event.getCause() == org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.ENDER_PEARL) {
            pearlTeleports++;
            pearlCancelled = event.isCancelled();
        }
    }

    private WorldGuardInteractionProbe(UUID actor) {
        this.actor = actor;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getPlayer().getUniqueId().equals(actor)) return;
        calls++;
        interaction = event;
    }

    static void run(JavaPlugin plugin) {
        check(plugin, 72, State.DENY);
        check(plugin, 88, State.ALLOW);
        plugin.getLogger().info("PASS: WorldGuard non-op flint-and-steel TNT and charged anchor and pearl landing DENY/ALLOW");
    }

    private static void check(JavaPlugin plugin, int x, State state) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var world = plugin.getServer().getWorlds().getFirst();
        var regions = WorldGuard.getInstance().getPlatform().getRegionContainer().get(BukkitAdapter.adapt(world));
        var region = new ProtectedCuboidRegion("cgf-interaction-" + x, BlockVector3.at(x - 5, 273, 1),
                BlockVector3.at(x + 5, 287, 24));
        require(regions != null && regions.getRegion(region.getId()) == null, "region setup failed");
        // Keep prerequisite permissions constant so only the tested flags vary.
        region.setFlag(Flags.INTERACT, State.ALLOW);
        region.setFlag(Flags.LIGHTER, State.ALLOW);
        region.setFlag(Flags.TNT, state);
        region.setFlag(Flags.RESPAWN_ANCHORS, state);
        region.setFlag(Flags.ENDERPEARL, state);
        var profile = new GameProfile(UUID.randomUUID(), "CGFInteract");
        region.getMembers().addPlayer(profile.id());
        var feedback = new java.util.ArrayList<String>();
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(Packet<?> packet) {
                            if (packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket chat) {
                                feedback.add(chat.content().getString());
                            }
                        }

            @Override
            public boolean isAcceptingMessages() { return true; }
        };
        var bukkit = (org.bukkit.entity.Player) ((EntityBridge) player).getBukkitEntity();
        require(!bukkit.isOp() && !bukkit.hasPermission("worldguard.region.bypass." + world.getName()),
                "actor must have no region bypass");
        var probe = new WorldGuardInteractionProbe(profile.id());
        boolean denied = state == State.DENY;
        var tnt = new BlockPos(x, 280, 8);
        var anchor = new BlockPos(x, 280, 18);
        var oldTnt = level.getBlockState(tnt);
        var oldAnchor = level.getBlockState(anchor);
        regions.addRegion(region);
        plugin.getServer().getPluginManager().registerEvents(probe, plugin);
        try {
            level.setBlockAndUpdate(tnt, Blocks.TNT.defaultBlockState());
            level.setBlockAndUpdate(anchor, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 1));
            var igniter = new ItemStack(Items.FLINT_AND_STEEL);
            use(player, tnt, igniter);
            require(probe.calls == 1 && level.getBlockState(tnt).is(Blocks.TNT) == denied
                    && (igniter.getDamageValue() == 0) == denied, "flint-and-steel " + state + ": " + probe.describe() + ", feedback=" + feedback);
            probe.calls = 0;
            probe.interaction = null;
            use(player, anchor, ItemStack.EMPTY);
            require(probe.calls == 1 && level.getBlockState(anchor).is(Blocks.RESPAWN_ANCHOR) == denied,
                    "respawn anchor " + state + ": " + probe.describe());
            var landing = new Vec3(x + 0.5, 280, 13.5);
            player.setPos(x + 0.5, 280, 11.5);
            class TestPearl extends net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl {
                TestPearl() {
                    super(player.level(), player, new ItemStack(Items.ENDER_PEARL));
                }

                void land() {
                    snapTo(landing, 0, 0);
                    onHit(new BlockHitResult(landing, Direction.UP, BlockPos.containing(landing).below(), false));
                }
            }
            new TestPearl().land();
            require(probe.pearlTeleports == 1 && probe.pearlCancelled == denied
                    && (player.getZ() == landing.z) != denied,
                    "pearl " + state + ": events=" + probe.pearlTeleports + ", cancelled=" + probe.pearlCancelled
                            + ", player=" + player.position());
        } finally {
            HandlerList.unregisterAll(probe);
            regions.removeRegion(region.getId());
            for (var entity : world.getNearbyEntities(new org.bukkit.Location(world, x + 0.5, 280.5, 8.5), 2, 2, 2)) {
                if (entity instanceof org.bukkit.entity.TNTPrimed) entity.remove();
            }
            level.setBlockAndUpdate(tnt, oldTnt);
            level.setBlockAndUpdate(anchor, oldAnchor);
        }
    }

    private static void use(ServerPlayer player, BlockPos pos, ItemStack stack) {
        player.setPos(pos.getX() - 0.5, pos.getY(), pos.getZ() + 0.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(-0.5, 0, 0), Direction.WEST, pos, false);
        player.gameMode.useItemOn(player, player.level(), stack, InteractionHand.MAIN_HAND, hit);
    }

    private String describe() {
        return "calls=" + calls + (interaction == null ? "" : ", block=" + interaction.useInteractedBlock()
                + ", item=" + interaction.useItemInHand());
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("WorldGuard interaction probe: " + message);
    }
}
