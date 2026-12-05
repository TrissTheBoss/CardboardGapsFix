package compat.probe;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.java.JavaPlugin;

final class PlacementProbe implements Listener {
    private final ArrayList<BlockPlaceEvent> events = new ArrayList<>();
    private boolean deny;
    private org.bukkit.block.Block listenerBlock;
    private static final org.bukkit.NamespacedKey MARKER = new org.bukkit.NamespacedKey("cgf_probe", "placement");

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        events.add(event);
        if (deny) {
            event.setCancelled(true);
        } else if (event.getBlockPlaced().getState() instanceof org.bukkit.block.TileState tile) {
            tile.getPersistentDataContainer().set(MARKER, org.bukkit.persistence.PersistentDataType.STRING, "placed");
            tile.update(true, false);
            listenerBlock.setType(org.bukkit.Material.GOLD_BLOCK, false);
        }
    }

    static void run(JavaPlugin plugin) {
        var probe = new PlacementProbe();
        plugin.getServer().getPluginManager().registerEvents(probe, plugin);
        try {
            probe.check(plugin);
        } finally {
            HandlerList.unregisterAll(probe);
        }
    }

    private void check(JavaPlugin plugin) {
        var server = ((CraftServer) plugin.getServer()).getServer();
        var level = server.overworld();
        var clicked = new BlockPos(0, 280, 0);
        var placed = clicked.east();
        listenerBlock = plugin.getServer().getWorlds().getFirst().getBlockAt(3, 280, 0);
        var profile = new GameProfile(UUID.randomUUID(), "CGFProbe");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        var packets = new ArrayList<net.minecraft.network.protocol.game.ClientboundSystemChatPacket>();
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(net.minecraft.network.protocol.Packet<?> packet) {
                if (packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket chat) packets.add(chat);
            }
        };
        checkRichChat(player, packets);
        player.setPos(0.5, 280, -2.5);
        player.setYRot(90);
        level.setBlockAndUpdate(clicked, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atCenterOf(clicked).add(0.5, 0, 0), Direction.EAST, clicked, false);
        try {
            for (var hand : InteractionHand.values()) {
                for (boolean cancelled : new boolean[]{true, false}) {
                    deny = cancelled;
                    events.clear();
                    var stack = new ItemStack(Items.PLAYER_HEAD, 2);
                    player.setItemInHand(hand, stack);
                    var result = stack.useOn(new UseOnContext(player, hand, hit));
                    require(events.size() == 1, "Expected one placement event, got " + events.size() + "; result=" + result);
                    var event = events.getFirst();
                    require(event.getBlockPlaced().getX() == placed.getX() && event.getBlockAgainst().getX() == clicked.getX(),
                            "Wrong placement positions: " + event.getBlockPlaced() + ", " + event.getBlockAgainst());
                    require(event.getHand() == (hand == InteractionHand.MAIN_HAND
                            ? org.bukkit.inventory.EquipmentSlot.HAND : org.bukkit.inventory.EquipmentSlot.OFF_HAND),
                            "Wrong placement hand: " + event.getHand());
                    require(event.getBlockReplacedState().getType().isAir(), "Wrong replaced block snapshot");
                    require(level.getBlockState(clicked).is(Blocks.STONE), "Clicked block changed");
                    require(level.getBlockState(placed).isAir() == cancelled, "Placed block did not match cancellation");
                    require(stack.getCount() == (cancelled ? 2 : 1), "Wrong item count after placement");
                    if (!cancelled) {
                        var tile = (org.bukkit.block.TileState) event.getBlockPlaced().getState();
                        require(tile.getPersistentDataContainer().has(MARKER, org.bukkit.persistence.PersistentDataType.STRING),
                                "Listener metadata did not survive native placement");
                        require(listenerBlock.getType() == org.bukkit.Material.GOLD_BLOCK,
                                "Placement captured an unrelated listener write");
                        listenerBlock.setType(org.bukkit.Material.AIR, false);
                    }
                    level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState());
                }
            }
            var floor = placed.below();
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
            var floorHit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
            try {
                for (boolean cancelled : new boolean[]{true, false}) {
                    deny = cancelled;
                    events.clear();
                    var door = new ItemStack(Items.OAK_DOOR, 2);
                    player.setItemInHand(InteractionHand.MAIN_HAND, door);
                    door.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, floorHit));
                    require(events.size() == 1 && events.getFirst() instanceof org.bukkit.event.block.BlockMultiPlaceEvent multi
                                    && multi.getReplacedBlockStates().size() == 2,
                            "Door did not produce one event for both halves: " + events.stream().map(BlockPlaceEvent::getEventName).toList());
                    require(level.getBlockState(placed).isAir() == cancelled && level.getBlockState(placed.above()).isAir() == cancelled,
                            "Door rollback did not include both halves");
                    require(door.getCount() == (cancelled ? 2 : 1), "Wrong door stack count");
                    level.setBlockAndUpdate(placed.above(), Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState());
                }
            } finally {
                level.setBlockAndUpdate(floor, Blocks.AIR.defaultBlockState());
            }
        } finally {
            level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(clicked, Blocks.AIR.defaultBlockState());
            listenerBlock.setType(org.bukkit.Material.AIR, false);
        }
        plugin.getLogger().info("PASS: adjacent main/offhand placement, listener edits, and multi-block rollback");
    }

    @SuppressWarnings("deprecation")
    private static void checkRichChat(ServerPlayer player,
            ArrayList<net.minecraft.network.protocol.game.ClientboundSystemChatPacket> packets) {
        var bukkit = (org.bukkit.entity.Player) ((org.cardboardpowered.bridge.server.level.ServerPlayerBridge)
                (Object) player).getBukkitEntity();
        var component = new net.md_5.bungee.api.chat.TextComponent("Flag action");
        component.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                net.md_5.bungee.api.chat.ClickEvent.Action.SUGGEST_COMMAND, "/rg flags"));
        component.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(
                net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                new net.md_5.bungee.api.chat.hover.content.Text("Hover hint")));
        bukkit.spigot().sendMessage(component);
        require(packets.size() == 1 && !packets.getFirst().overlay(), "Expected one system chat packet");
        var json = org.bukkit.craftbukkit.util.CraftChatMessage.toJSON(packets.getFirst().content());
        require(json.contains("suggest_command") && json.contains("Hover hint"), "Chat lost click or hover metadata: " + json);
        bukkit.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, component);
        require(packets.getLast().overlay(), "Action-bar routing changed");
        try {
            ServerGamePacketListenerImpl.class.getMethod("chat", String.class,
                    net.minecraft.network.chat.PlayerChatMessage.class, boolean.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException("Missing player chat redispatch bridge", e);
        }
        org.bukkit.Bukkit.getLogger().info("PASS: rich Spigot chat, action bar, and player chat linkage");
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
