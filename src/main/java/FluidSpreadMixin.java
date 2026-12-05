package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.event.block.BlockFromToEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FlowingFluid.class, remap = false)
abstract class FluidSpreadMixin {
    @WrapOperation(method = {"spread", "spreadToSides"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FlowingFluid;spreadTo(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/material/FluidState;)V"), require = 2)
    private void compat$checkFluidSpread(FlowingFluid fluid, LevelAccessor level, BlockPos destination,
            BlockState blockState, Direction direction, FluidState fluidState, Operation<Void> original) {
        if (BlockFromToEvent.getHandlerList().getRegisteredListeners().length != 0) {
            var source = destination.relative(direction.getOpposite());
            if (!new BlockFromToEvent(CraftBlock.at(level, source), CraftBlock.at(level, destination)).callEvent()) return;
        }
        original.call(fluid, level, destination, blockState, direction, fluidState);
    }
}
