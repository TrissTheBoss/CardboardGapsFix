package compat.cardboard.mixin;

import org.cardboardpowered.impl.world.CraftWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftWorld.class, remap = false)
abstract class WorldTimeMixin {
    @Shadow
    public abstract long getFullTime();

    @Inject(method = "getTime()J", at = @At("HEAD"), cancellable = true, require = 1)
    private void compat$relativeWorldTime(CallbackInfoReturnable<Long> callback) {
        // getFullTime uses the native default clock (zero when absent).
        callback.setReturnValue(Math.floorMod(getFullTime(), 24_000L));
    }
}
