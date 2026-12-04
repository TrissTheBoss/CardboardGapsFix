package compat.cardboard.mixin;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import org.bukkit.Particle;
import org.bukkit.craftbukkit.CraftParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftParticle.class, remap = false)
abstract class SpellParticleMixin {
    @Inject(method = "createParticleParam(Lorg/bukkit/Particle;Ljava/lang/Object;)Lnet/minecraft/core/particles/ParticleOptions;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void compat$convertSpell(Particle particle, Object data,
            CallbackInfoReturnable<ParticleOptions> callback) {
        if (!(data instanceof Particle.Spell spell)) {
            return;
        }
        var type = particle == Particle.INSTANT_EFFECT ? ParticleTypes.INSTANT_EFFECT
                : particle == Particle.EFFECT ? ParticleTypes.EFFECT : null;
        if (type != null) {
            callback.setReturnValue(SpellParticleOption.create(type, spell.getColor().asARGB(), spell.getPower()));
        }
    }
}
