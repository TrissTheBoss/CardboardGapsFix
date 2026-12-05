package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import compat.cardboard.LeafDecayContext;
import org.bukkit.event.block.LeavesDecayEvent;
import org.cardboardpowered.bridge.world.level.LevelBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LeavesBlock.class, remap = false)
abstract class LeafDecayCompatMixin {
    @WrapMethod(method = "randomTick")
    private void compat$trackDecay(BlockState state, ServerLevel level, BlockPos pos, RandomSource random,
            Operation<Void> original) {
        var previous = LeafDecayContext.ACTIVE.get();
        LeafDecayContext.ACTIVE.set(new LeafDecayContext(level, pos));
        try {
            original.call(state, level, pos, random);
        } finally {
            if (previous == null) LeafDecayContext.ACTIVE.remove();
            else LeafDecayContext.ACTIVE.set(previous);
        }
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/LeavesBlock;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"))
    private void compat$protectDrops(BlockState state, Level level, BlockPos pos, Operation<Void> original) {
        var active = LeafDecayContext.ACTIVE.get();
        if (active == null || !active.denied) original.call(state, level, pos);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean compat$protectLeaves(ServerLevel level, BlockPos pos, boolean moving, Operation<Boolean> original) {
        var active = LeafDecayContext.ACTIVE.get();
        return (active == null || !active.denied) && original.call(level, pos, moving);
    }
}

@Mixin(value = LeavesDecayEvent.class, remap = false)
abstract class LeafDecayDecisionMixin {
    // Cardboard dispatches before drops but the native hook discards the cancellation decision.
    @Inject(method = "setCancelled", at = @At("RETURN"))
    private void compat$recordDecayDecision(boolean cancelled, CallbackInfo ci) {
        var active = LeafDecayContext.ACTIVE.get();
        if (active == null) return;
        var block = ((LeavesDecayEvent) (Object) this).getBlock();
        if (block.getWorld() == ((LevelBridge) active.level).cardboard$getWorld()
                && block.getX() == active.pos.getX() && block.getY() == active.pos.getY()
                && block.getZ() == active.pos.getZ()) active.denied = cancelled;
    }
}
