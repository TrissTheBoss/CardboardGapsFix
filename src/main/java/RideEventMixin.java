package compat.cardboard.mixin;

import net.minecraft.world.entity.Entity;
import org.bukkit.event.entity.EntityMountEvent;
import org.cardboardpowered.bridge.world.entity.EntityBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Entity.class, remap = false)
abstract class RideEventMixin {
    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;isPassenger()Z"), cancellable = true)
    private void compat$checkMount(Entity mount, boolean force, boolean emitEvent, CallbackInfoReturnable<Boolean> cir) {
        var rider = (Entity) (Object) this;
        if (!emitEvent || rider.level().isClientSide() || EntityMountEvent.getHandlerList().getRegisteredListeners().length == 0) return;
        if (!new EntityMountEvent(((EntityBridge) rider).getBukkitEntity(), ((EntityBridge) mount).getBukkitEntity()).callEvent()) {
            cir.setReturnValue(false);
        }
    }
}
