package compat.cardboard.mixin;

import java.util.UUID;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.BaseComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import org.bukkit.craftbukkit.util.CraftChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@SuppressWarnings("deprecation")
@Mixin(targets = "org.bukkit.craftbukkit.entity.CraftPlayer$2", remap = false)
abstract class RichChatMixin {
    @WrapOperation(method = "sendMessage(Lnet/md_5/bungee/api/ChatMessageType;Ljava/util/UUID;[Lnet/md_5/bungee/api/chat/BaseComponent;)V",
            at = @At(value = "NEW", target = "(Lnet/minecraft/network/chat/Component;Z)Lnet/minecraft/network/protocol/game/ClientboundSystemChatPacket;"), require = 1)
    private ClientboundSystemChatPacket compat$preserveComponent(Component flattened, boolean overlay,
            Operation<ClientboundSystemChatPacket> original, ChatMessageType position, UUID sender, BaseComponent[] components) {
        return original.call(CraftChatMessage.bungeeToVanilla(components), overlay);
    }
}
