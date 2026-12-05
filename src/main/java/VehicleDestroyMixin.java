package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.cardboardpowered.bridge.world.entity.EntityBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = VehicleEntity.class, remap = false)
abstract class VehicleDestroyMixin {
    @WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/VehicleEntity;destroy(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void compat$checkDestroy(VehicleEntity vehicle, ServerLevel level, DamageSource source, Operation<Void> original) {
        if (compat$allowDestroy(vehicle, source)) original.call(vehicle, level, source);
    }

    @WrapOperation(method = "hurtServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/VehicleEntity;discard()V"))
    private void compat$checkCreativeDestroy(VehicleEntity vehicle, Operation<Void> original,
            @Local(argsOnly = true) DamageSource source) {
        if (compat$allowDestroy(vehicle, source)) original.call(vehicle);
    }

    @Unique
    private static boolean compat$allowDestroy(VehicleEntity vehicle, DamageSource source) {
        if (VehicleDestroyEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        if (!(((EntityBridge) vehicle).getBukkitEntity() instanceof Vehicle bukkit)) return true;
        var attacker = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if (new VehicleDestroyEvent(bukkit, new org.bukkit.craftbukkit.damage.CraftDamageSource(source), attacker == null ? null : ((EntityBridge) attacker).getBukkitEntity()).callEvent()) return true;
        vehicle.setDamage(Math.min(vehicle.getDamage(), 40));
        return false;
    }
}
