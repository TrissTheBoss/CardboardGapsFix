package compat.cardboard.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.craftbukkit.CraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ServerGamePacketListenerImpl.class, remap = false)
abstract class PlayerCommandCompatMixin {
    @Shadow public ServerPlayer player;

    @Invoker("performUnsignedChatCommand")
    protected abstract void compat$performUnsignedChatCommand(String command);

    @Unique
    private void handleCommand(String rawCommand) {
        String command = rawCommand.startsWith("/") ? rawCommand.substring(1) : rawCommand;
        if (command.isBlank()) return;
        var server = CraftServer.console;
        var sender = player;
        Runnable dispatch = () -> {
            if (server.getPlayerList().getPlayer(sender.getUUID()) == sender) {
                compat$performUnsignedChatCommand(command);
            }
        };
        if (server.isSameThread()) dispatch.run();
        else server.execute(dispatch);
    }
}
