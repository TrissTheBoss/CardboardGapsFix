package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockFormEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LiquidBlock.class, remap = false)
abstract class LavaHardeningMixin {
    @WrapOperation(method = "shouldSpreadLiquid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 2)
    private boolean compat$formHardenedLava(Level level, BlockPos pos, BlockState state,
            Operation<Boolean> original, @Share("formed") LocalBooleanRef formed) {
        boolean result = level instanceof ServerLevel && BlockFormEvent.getHandlerList().getRegisteredListeners().length != 0
                ? CraftEventFactory.handleBlockFormEvent(level, pos, state, Block.UPDATE_ALL, null, true)
                : original.call(level, pos, state);
        formed.set(result);
        return result;
    }

    @WrapOperation(method = "shouldSpreadLiquid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LiquidBlock;fizz(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)V"), require = 2)
    private void compat$hardeningEffect(LiquidBlock lava, LevelAccessor level, BlockPos pos,
            Operation<Void> original, @Share("formed") LocalBooleanRef formed) {
        if (formed.get()) original.call(lava, level, pos);
    }
}
