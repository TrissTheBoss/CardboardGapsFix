package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.cardboardpowered.bridge.world.entity.EntityBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PrimedTnt.class, remap = false)
abstract class TntExplosionPrimeMixin {
    @WrapOperation(method = "explode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)V"))
    private void compat$primeExplosion(Level level, Entity source, DamageSource damage,
            ExplosionDamageCalculator calculator, double x, double y, double z, float radius,
            boolean fire, Level.ExplosionInteraction interaction, Operation<Void> original) {
        if (ExplosionPrimeEvent.getHandlerList().getRegisteredListeners().length != 0) {
            var event = new ExplosionPrimeEvent(((EntityBridge) source).getBukkitEntity(), radius, fire);
            if (!event.callEvent()) return;
            radius = event.getRadius();
            fire = event.getFire();
        }
        original.call(level, source, damage, calculator, x, y, z, radius, fire, interaction);
    }
}
