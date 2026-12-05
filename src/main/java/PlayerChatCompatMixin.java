package compat.cardboard.mixin;

import java.util.concurrent.CompletableFuture;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.FutureChain;
import org.bukkit.craftbukkit.CraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ServerGamePacketListenerImpl.class, remap = false)
abstract class PlayerChatCompatMixin {
    @Shadow public ServerPlayer player;
    @Shadow @Final private FutureChain chatMessageChain;

    @Invoker("tryHandleChat")
    protected abstract void compat$tryHandleChat(String content, boolean command, Runnable action);

    @Invoker("filterTextPacket")
    protected abstract CompletableFuture<FilteredText> compat$filterText(String content);

    @Invoker("broadcastChatMessage")
    protected abstract void compat$broadcastChat(PlayerChatMessage message);

    @Unique
    public void chat(String content, PlayerChatMessage supplied, boolean async) {
        if (content == null || content.isBlank()) return;
        var server = CraftServer.console;
        var sender = player;
        Runnable submit = () -> {
            if (server.getPlayerList().getPlayer(sender.getUUID()) != sender) return;
            compat$tryHandleChat(content, false, () -> {
                // Plugin redispatch is not a new signed packet from the client.
                var message = PlayerChatMessage.unsigned(sender.getUUID(), content);
                var component = supplied != null && supplied.unsignedContent() != null
                        ? supplied.unsignedContent() : message.decoratedContent();
                var decorated = server.getChatDecorator().decorate(sender, component);
                chatMessageChain.append(compat$filterText(content), filtered ->
                        compat$broadcastChat(message.withUnsignedContent(decorated).filter(filtered.mask())));
            });
        };
        if (server.isSameThread()) submit.run();
        else server.execute(submit);
    }
}
