package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import compat.cardboard.PearlTeleportContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.level.portal.TeleportTransition;
import org.bukkit.entity.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ThrownEnderpearl.class, remap = false)
abstract class PearlTeleportMixin {
    @WrapOperation(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;"))
    private ServerPlayer compat$pearlTeleport(ServerPlayer player, TeleportTransition transition,
            Operation<ServerPlayer> original) {
        var previous = PearlTeleportContext.ACTIVE.get();
        var bukkit = (Player) ((org.cardboardpowered.bridge.server.level.ServerPlayerBridge) player).getBukkitEntity();
        var destination = transition.position();
        PearlTeleportContext.ACTIVE.set(new PearlTeleportContext(bukkit, destination.x, destination.y, destination.z));
        try {
            return original.call(player, transition);
        } finally {
            if (previous == null) PearlTeleportContext.ACTIVE.remove();
            else PearlTeleportContext.ACTIVE.set(previous);
        }
    }
}
