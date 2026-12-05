package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SnowGolem.class, remap = false)
abstract class SnowTrailMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean compat$formTrail(Level level, BlockPos pos, BlockState state, Operation<Boolean> original,
            @Share("trailPlaced") LocalBooleanRef placed) {
        boolean result = EntityBlockFormEvent.getHandlerList().getRegisteredListeners().length == 0
                ? original.call(level, pos, state)
                : CraftEventFactory.handleBlockFormEvent(level, pos, state, Block.UPDATE_ALL,
                        (SnowGolem) (Object) this, true);
        placed.set(result);
        return result;
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;gameEvent(Lnet/minecraft/core/Holder;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V"))
    private void compat$trailGameEvent(Level level, Holder<GameEvent> event, BlockPos pos,
            GameEvent.Context context, Operation<Void> original, @Share("trailPlaced") LocalBooleanRef placed) {
        if (placed.get()) original.call(level, event, pos, context);
    }
}
