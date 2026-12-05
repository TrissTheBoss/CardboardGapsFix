package compat.cardboard.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import org.cardboardpowered.impl.world.CraftWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftWorld.class, remap = false)
abstract class WorldNaturalMixin {
    @Shadow public abstract ServerLevel getHandle();

    @Inject(method = "isNatural()Z", at = @At("HEAD"), cancellable = true)
    private void compat$isNatural(CallbackInfoReturnable<Boolean> callback) {
        // Paper 26.3 derives the legacy predicate from the dimension's environment attributes.
        var attributes = getHandle().environmentAttributes();
        callback.setReturnValue(attributes.getDimensionValue(EnvironmentAttributes.CREAKING_ACTIVE)
                && attributes.getDimensionValue(EnvironmentAttributes.EYEBLOSSOM_OPEN).toBoolean(true)
                && attributes.getDimensionValue(EnvironmentAttributes.NETHER_PORTAL_SPAWNS_PIGLINS));
    }
}
