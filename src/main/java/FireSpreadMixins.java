package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.LavaFluid;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FireBlock.class, remap = false)
abstract class FireSpreadMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean compat$spread(ServerLevel level, BlockPos target, BlockState fire, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos source) {
        if (BlockIgniteEvent.getHandlerList().getRegisteredListeners().length != 0
                && !new BlockIgniteEvent(CraftBlock.at(level, target), BlockIgniteEvent.IgniteCause.SPREAD,
                        CraftBlock.at(level, source)).callEvent()) return false;
        if (BlockSpreadEvent.getHandlerList().getRegisteredListeners().length == 0) return original.call(level, target, fire);
        return CraftEventFactory.handleBlockSpreadEvent(level, source, target, fire, Block.UPDATE_ALL);
    }
}

@Mixin(value = LavaFluid.class, remap = false)
abstract class LavaIgniteMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 2)
    private boolean compat$ignite(ServerLevel level, BlockPos target, BlockState fire, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos source) {
        if (BlockIgniteEvent.getHandlerList().getRegisteredListeners().length != 0
                && !new BlockIgniteEvent(CraftBlock.at(level, target), BlockIgniteEvent.IgniteCause.LAVA,
                        CraftBlock.at(level, source)).callEvent()) return false;
        return original.call(level, target, fire);
    }
}
