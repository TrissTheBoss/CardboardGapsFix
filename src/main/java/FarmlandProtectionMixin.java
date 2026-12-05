package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockFadeEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FarmlandBlock.class, remap = false)
abstract class FarmlandProtectionMixin {
    @Shadow @Final private Block baseBlock;

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FarmlandBlock;turnToBaseBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void compat$dry(FarmlandBlock block, Entity source, BlockState old, Level level, BlockPos pos, Operation<Void> original) {
        if (BlockFadeEvent.getHandlerList().getRegisteredListeners().length == 0
                || !CraftEventFactory.callBlockFadeEvent(level, pos, baseBlock.defaultBlockState()).isCancelled()) {
            original.call(block, source, old, level, pos);
        }
    }

    @WrapOperation(method = "fallOn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FarmlandBlock;turnToBaseBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void compat$trample(FarmlandBlock block, Entity source, BlockState old, Level level, BlockPos pos, Operation<Void> original) {
        if (CraftEventFactory.callEntityChangeBlockEvent(source, pos, baseBlock.defaultBlockState())) {
            original.call(block, source, old, level, pos);
        }
    }
}
