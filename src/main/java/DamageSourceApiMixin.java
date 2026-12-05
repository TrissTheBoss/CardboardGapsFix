package compat.cardboard.mixin;

import java.util.Objects;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.craftbukkit.damage.CraftDamageSource;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CraftLivingEntity.class, remap = false)
abstract class DamageSourceApiMixin {
    @Shadow public abstract LivingEntity getHandle();

    @Inject(method = "damage(DLorg/bukkit/damage/DamageSource;)V", at = @At("HEAD"), cancellable = true)
    private void compat$damage(double amount, DamageSource source, CallbackInfo callback) {
        Objects.requireNonNull(source, "damage source");
        getHandle().hurt(((CraftDamageSource) source).getHandle(), (float) amount);
        callback.cancel();
    }
}
