package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import compat.cardboard.NativeHealthContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = LivingEntity.class, remap = false)
abstract class FallDamageContextMixin {
    @WrapMethod(method = "hurtServer")
    private boolean compat$fallDamage(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        var previous = NativeHealthContext.FALL.get();
        if (source.is(DamageTypeTags.IS_FALL)) {
            NativeHealthContext.FALL.set(((LivingEntity) (Object) this).getUUID());
        } else if (previous == null) {
            return original.call(level, source, amount);
        } else {
            NativeHealthContext.FALL.remove();
        }
        try {
            return original.call(level, source, amount);
        } finally {
            NativeHealthContext.restore(NativeHealthContext.FALL, previous);
        }
    }
}

@Mixin(value = EntityDamageEvent.class, remap = false)
abstract class FallDamageCauseMixin {
    @ModifyVariable(method = "<init>(Lorg/bukkit/entity/Entity;Lorg/bukkit/event/entity/EntityDamageEvent$DamageCause;D)V",
            at = @At("HEAD"), argsOnly = true)
    private static DamageCause compat$fallCause(DamageCause cause, @Local(argsOnly = true) Entity entity) {
        if (cause == DamageCause.CUSTOM && entity.getUniqueId().equals(NativeHealthContext.FALL.get())) {
            NativeHealthContext.FALL.remove();
            return DamageCause.FALL;
        }
        return cause;
    }
}

@Mixin(value = FoodData.class, remap = false)
abstract class SatiatedHealthContextMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"), require = 2)
    private void compat$naturalHeal(ServerPlayer player, float amount, Operation<Void> original) {
        var previous = NativeHealthContext.SATIATED.get();
        NativeHealthContext.SATIATED.set(player.getUUID());
        try {
            original.call(player, amount);
        } finally {
            NativeHealthContext.restore(NativeHealthContext.SATIATED, previous);
        }
    }
}

@Mixin(value = EntityRegainHealthEvent.class, remap = false)
abstract class SatiatedHealthReasonMixin {
    @ModifyVariable(method = "<init>(Lorg/bukkit/entity/Entity;DLorg/bukkit/event/entity/EntityRegainHealthEvent$RegainReason;)V",
            at = @At("HEAD"), argsOnly = true)
    private static RegainReason compat$satiatedReason(RegainReason reason, @Local(argsOnly = true) Entity entity) {
        if (reason == RegainReason.CUSTOM && entity.getUniqueId().equals(NativeHealthContext.SATIATED.get())) {
            NativeHealthContext.SATIATED.remove();
            return RegainReason.SATIATED;
        }
        return reason;
    }
}
