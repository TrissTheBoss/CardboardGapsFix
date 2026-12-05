package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.entity.PotionSplashEvent;
import org.cardboardpowered.bridge.world.entity.EntityBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ThrownSplashPotion.class, remap = false)
abstract class SplashPotionMixin {
    @ModifyExpressionValue(method = "onHitAsPotion", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<LivingEntity> compat$checkSplash(List<LivingEntity> candidates, @Local(ordinal = 0) AABB impact,
                @Local(argsOnly = true) HitResult hit,
            @Share("splash") LocalRef<PotionSplashEvent> decision) {
        if (PotionSplashEvent.getHandlerList().getRegisteredListeners().length == 0) return candidates;
        var potion = (ThrownSplashPotion) (Object) this;
        double margin = ProjectileUtil.computeMargin(potion);
        var affected = new LinkedHashMap<org.bukkit.entity.LivingEntity, Double>();
        var nativeTargets = new ArrayList<LivingEntity>();
        for (var candidate : candidates) {
            if (!candidate.isAffectedByPotions()) continue;
            double distance = impact.distanceToSqr(candidate.getBoundingBox().inflate(margin));
            if (distance >= 16) continue;
            affected.put((org.bukkit.entity.LivingEntity) ((EntityBridge) candidate).getBukkitEntity(),
                    1 - Math.sqrt(distance) / 4);
            nativeTargets.add(candidate);
        }
        var entity = hit instanceof EntityHitResult entityHit ? ((EntityBridge) entityHit.getEntity()).getBukkitEntity() : null;
        var block = hit instanceof BlockHitResult blockHit ? CraftBlock.at(potion.level(), blockHit.getBlockPos()) : null;
        var face = hit instanceof BlockHitResult blockHit ? CraftBlock.notchToBlockFace(blockHit.getDirection()) : null;
        var event = new PotionSplashEvent((ThrownPotion) ((EntityBridge) potion).getBukkitEntity(), entity, block, face, affected);
        if (!event.callEvent()) return List.of();
        decision.set(event);
        nativeTargets.removeIf(target -> event.getIntensity((org.bukkit.entity.LivingEntity)
                ((EntityBridge) target).getBukkitEntity()) <= 0);
        return nativeTargets;
    }

    @ModifyVariable(method = "onHitAsPotion", at = @At("STORE"), index = 16)
    private double compat$splashIntensity(double intensity, @Local LivingEntity target,
            @Share("splash") LocalRef<PotionSplashEvent> decision) {
        var event = decision.get();
        return event == null ? intensity : event.getIntensity((org.bukkit.entity.LivingEntity)
                ((EntityBridge) target).getBukkitEntity());
    }
}
