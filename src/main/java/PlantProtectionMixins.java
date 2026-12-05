package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BigDripleafBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CoralBlock;
import net.minecraft.world.level.block.CoralPlantBlock;
import net.minecraft.world.level.block.SpreadingSnowyBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Tilt;
import net.minecraft.sounds.SoundEvent;
import org.bukkit.craftbukkit.block.CraftBlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {CoralBlock.class, CoralPlantBlock.class}, remap = false)
abstract class CoralFadeMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean compat$fade(ServerLevel level, BlockPos pos, BlockState dead, int flags, Operation<Boolean> original) {
        if (BlockFadeEvent.getHandlerList().getRegisteredListeners().length == 0) return original.call(level, pos, dead, flags);
        var event = CraftEventFactory.callBlockFadeEvent(level, pos, dead);
        return !event.isCancelled() && original.call(level, pos, ((CraftBlockState) event.getNewState()).getHandle(), flags);
    }
}

@Mixin(value = SpreadingSnowyBlock.class, remap = false)
abstract class GrassSpreadMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean compat$spread(ServerLevel level, BlockPos target, BlockState state, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos source) {
        if (BlockSpreadEvent.getHandlerList().getRegisteredListeners().length == 0) return original.call(level, target, state);
        return CraftEventFactory.handleBlockSpreadEvent(level, source, target, state, Block.UPDATE_ALL);
    }
}

@Mixin(value = BigDripleafBlock.class, remap = false)
abstract class DripleafTiltMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BigDripleafBlock;setTiltAndScheduleTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/properties/Tilt;Lnet/minecraft/sounds/SoundEvent;)V"))
    private void compat$checkTilt(BigDripleafBlock block, BlockState state, Level level, BlockPos pos,
            Tilt tilt, SoundEvent sound, Operation<Void> original, @Local(argsOnly = true) Entity source) {
        if (CraftEventFactory.callEntityChangeBlockEvent(source, pos, state.setValue(BlockStateProperties.TILT, tilt))) {
            original.call(block, state, level, pos, tilt, sound);
        }
    }
}
