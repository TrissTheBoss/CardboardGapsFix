package compat.cardboard.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import compat.cardboard.PearlTeleportContext;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = PlayerTeleportEvent.class, remap = false)
abstract class PearlTeleportCauseMixin {
    // Correct Cardboard's existing event rather than firing a second teleport event.
    @ModifyVariable(method = "<init>(Lorg/bukkit/entity/Player;Lorg/bukkit/Location;Lorg/bukkit/Location;Lorg/bukkit/event/player/PlayerTeleportEvent$TeleportCause;)V",
            at = @At("HEAD"), argsOnly = true)
    private static TeleportCause compat$pearlCause(TeleportCause cause, @Local(argsOnly = true) Player player,
            @Local(argsOnly = true, ordinal = 1) Location to) {
        var active = PearlTeleportContext.ACTIVE.get();
        if (cause == TeleportCause.UNKNOWN && active != null && active.player() == player && to != null
                && active.x() == to.getX() && active.y() == to.getY() && active.z() == to.getZ()) {
            PearlTeleportContext.ACTIVE.remove();
            return TeleportCause.ENDER_PEARL;
        }
        return cause;
    }
}
