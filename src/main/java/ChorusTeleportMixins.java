package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import compat.cardboard.ChorusTeleportContext;
import compat.cardboard.PlayerTeleportContext;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.consume_effects.TeleportRandomlyConsumeEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TeleportRandomlyConsumeEffect.class, remap = false)
abstract class ChorusConsumeMixin {
    @WrapOperation(method = "apply", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;randomTeleport(DDDZLnet/minecraft/tags/TagKey;)Z"))
    private boolean compat$chorusScope(LivingEntity actor, double x, double y, double z, boolean particles,
            TagKey<Block> forbidden, Operation<Boolean> original, @Local(argsOnly = true) ItemStack food) {
        if (!(actor instanceof ServerPlayer) || !food.is(Items.CHORUS_FRUIT)) {
            return original.call(actor, x, y, z, particles, forbidden);
        }
        var previous = ChorusTeleportContext.ACTOR.get();
        ChorusTeleportContext.ACTOR.set(actor);
        try {
            return original.call(actor, x, y, z, particles, forbidden);
        } finally {
            if (previous == null) ChorusTeleportContext.ACTOR.remove();
            else ChorusTeleportContext.ACTOR.set(previous);
        }
    }
}

@Mixin(value = LivingEntity.class, remap = false)
abstract class ChorusDestinationMixin {
    @Inject(method = "checkPositionAndTeleport", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;teleportTo(DDD)V"), cancellable = true)
    private void compat$chorusDestination(double x, double y, double z, boolean particles, Predicate<BlockState> allowed,
            BlockState ground, Level level, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof ServerPlayer player) || ChorusTeleportContext.ACTOR.get() != player) return;
        ChorusTeleportContext.ACTOR.remove();
        var transition = new TeleportTransition(player.level(), new Vec3(x, y, z), Vec3.ZERO,
                0, 0, Relative.union(Relative.DELTA, Relative.ROTATION), TeleportTransition.DO_NOTHING);
        var moved = PlayerTeleportContext.withCause(player, transition, TeleportCause.CHORUS_FRUIT,
                () -> player.teleport(transition));
        if (moved != null && particles) moved.level().broadcastEntityEvent(moved, (byte) 46);
        cir.setReturnValue(moved != null);
    }
}
