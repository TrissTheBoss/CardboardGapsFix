package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.monster.Enderman$EndermanTakeBlockGoal", remap = false)
abstract class EndermanPickupMixin {
    @Shadow @Final private Enderman enderman;

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), cancellable = true)
    private void compat$pickup(CallbackInfo ci, @Local(index = 2) Level level, @Local(index = 6) BlockPos pos) {
        if (!CraftEventFactory.callEntityChangeBlockEvent(enderman, pos, level.getFluidState(pos).createLegacyBlock())) ci.cancel();
    }
}

@Mixin(targets = "net.minecraft.world.entity.monster.Enderman$EndermanLeaveBlockGoal", remap = false)
abstract class EndermanPlacementMixin {
    @Shadow @Final private Enderman enderman;

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), cancellable = true)
    private void compat$place(CallbackInfo ci, @Local(index = 6) BlockPos pos, @Local(index = 10) BlockState state) {
        if (!CraftEventFactory.callEntityChangeBlockEvent(enderman, pos, state)) ci.cancel();
    }
}

@Mixin(value = CropBlock.class, remap = false)
abstract class RavagerCropMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"))
    private boolean compat$crop(ServerLevel level, BlockPos pos, boolean drops, Entity mob, Operation<Boolean> original) {
        return CraftEventFactory.callEntityChangeBlockEvent(mob, pos, level.getFluidState(pos).createLegacyBlock())
                && original.call(level, pos, drops, mob);
    }
}

@Mixin(value = Ravager.class, remap = false)
abstract class RavagerLeavesMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"))
    private boolean compat$leaves(ServerLevel level, BlockPos pos, boolean drops, Entity mob, Operation<Boolean> original) {
        return CraftEventFactory.callEntityChangeBlockEvent(mob, pos, level.getFluidState(pos).createLegacyBlock())
                && original.call(level, pos, drops, mob);
    }
}

@Mixin(value = WitherBoss.class, remap = false)
abstract class WitherBlockDamageMixin {
    @WrapOperation(method = "customServerAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"))
    private boolean compat$blockDamage(ServerLevel level, BlockPos pos, boolean drops, Entity mob, Operation<Boolean> original) {
        return CraftEventFactory.callEntityChangeBlockEvent(mob, pos, level.getFluidState(pos).createLegacyBlock())
                && original.call(level, pos, drops, mob);
    }
}
