package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.event.block.BlockBurnEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FireBlock.class, remap = false)
abstract class FireBurnMixin {
    @Unique private static final ThreadLocal<BlockPos> compat$burnSource = new ThreadLocal<>();

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/FireBlock;checkBurnOut(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;I)V"), require = 6)
    private void compat$withBurnSource(FireBlock fire, Level level, BlockPos target, int chance,
            RandomSource random, int age, Operation<Void> original, BlockState state,
            ServerLevel tickLevel, BlockPos source) {
        BlockPos previous = compat$burnSource.get();
        compat$burnSource.set(source);
        try {
            original.call(fire, level, target, chance, random, age);
        } finally {
            if (previous == null) compat$burnSource.remove();
            else compat$burnSource.set(previous);
        }
    }

    // The second state lookup is after the burn roll and before both mutation and TNT priming.
    @Inject(method = "checkBurnOut", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), cancellable = true)
    private void compat$checkBurn(Level level, BlockPos target, int chance, RandomSource random,
            int age, CallbackInfo ci) {
        BlockPos source = compat$burnSource.get();
        if (source != null && BlockBurnEvent.getHandlerList().getRegisteredListeners().length != 0
                && !new BlockBurnEvent(CraftBlock.at(level, target), CraftBlock.at(level, source)).callEvent()) {
            ci.cancel();
        }
    }
}
