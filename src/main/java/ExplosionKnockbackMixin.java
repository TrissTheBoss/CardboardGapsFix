package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityKnockbackByEntityEvent;
import org.bukkit.event.entity.EntityKnockbackEvent.KnockbackCause;
import org.bukkit.util.Vector;
import org.cardboardpowered.bridge.world.entity.EntityBridge;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ServerExplosion.class, remap = false)
abstract class ExplosionKnockbackMixin {
    @Shadow @Final private Entity source;

    @ModifyExpressionValue(method = "hurtEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 compat$filterImpulse(Vec3 impulse, @Local Entity victim,
            @Share("cancelImpulse") LocalBooleanRef cancelled) {
        cancelled.set(false);
        if (source == null || impulse.lengthSqr() == 0) return impulse;
        boolean paper = EntityPushedByEntityAttackEvent.getHandlerList().getRegisteredListeners().length != 0;
        boolean bukkit = EntityKnockbackByEntityEvent.getHandlerList().getRegisteredListeners().length != 0;
        if (!paper && !bukkit) return impulse;
        var target = ((EntityBridge) victim).getBukkitEntity();
        var attacker = ((EntityBridge) source).getBukkitEntity();
        var vector = new Vector(impulse.x, impulse.y, impulse.z);
        if (paper) {
            var event = new EntityPushedByEntityAttackEvent(target, EntityKnockbackEvent.Cause.EXPLOSION, attacker, vector);
            if (!event.callEvent()) {
                cancelled.set(true);
                return Vec3.ZERO;
            }
            vector = event.getKnockback();
        }
        if (bukkit && target instanceof LivingEntity living) {
            var event = new EntityKnockbackByEntityEvent(living, attacker, KnockbackCause.EXPLOSION,
                    impulse.length(), new Vector(impulse.x, impulse.y, impulse.z), vector);
            if (!event.callEvent()) {
                cancelled.set(true);
                // Vanilla also sends this impulse to the affected player's client.
                return Vec3.ZERO;
            }
            vector = event.getFinalKnockback();
        }
        return new Vec3(vector.getX(), vector.getY(), vector.getZ());
    }

    @WrapOperation(method = "hurtEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;pushFromExplosion(Lnet/minecraft/world/phys/Vec3;)V"))
    private void compat$applyImpulse(Entity victim, Vec3 impulse, Operation<Void> original,
            @Share("cancelImpulse") LocalBooleanRef cancelled) {
        if (!cancelled.get()) original.call(victim, impulse);
    }
}
