package compat.cardboard.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockFadeEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IceBlock.class, remap = false)
abstract class IceMeltMixin {
    @Inject(method = "melt", at = @At("HEAD"), cancellable = true)
    private void compat$checkMelt(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (!(level instanceof ServerLevel) || BlockFadeEvent.getHandlerList().getRegisteredListeners().length == 0) return;
        var replacement = level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)
                ? Blocks.AIR : Blocks.WATER;
        if (CraftEventFactory.callBlockFadeEvent(level, pos, replacement.defaultBlockState()).isCancelled()) {
            // Frosted ice uses scheduled ticks and assumes melt() removed it.
            if (state.is(Blocks.FROSTED_ICE) && level.getBlockState(pos).is(Blocks.FROSTED_ICE)) {
                level.scheduleTick(pos, Blocks.FROSTED_ICE, 40);
            }
            ci.cancel();
        }
    }
}
