package compat.cardboard.mixin;

import compat.cardboard.MapClassAliases;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;
import org.bukkit.plugin.PluginDescriptionFile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftMagicNumbers.class, remap = false)
abstract class MapClassAliasesMixin {
    @Inject(method = "processClass", at = @At("RETURN"), cancellable = true, require = 1)
    private void compat$aliasMapClasses(PluginDescriptionFile plugin, String path, byte[] input,
            CallbackInfoReturnable<byte[]> callback) {
        callback.setReturnValue(MapClassAliases.remap(callback.getReturnValue()));
    }
}

@Mixin(targets = "io.papermc.paper.plugin.entrypoint.classloader.PaperClassloaderBytecodeModifier", remap = false)
abstract class PaperMapClassAliasesMixin {
    @Inject(method = "modify", at = @At("RETURN"), cancellable = true, require = 1)
    private void compat$aliasMapClasses(PluginMeta plugin, byte[] input, CallbackInfoReturnable<byte[]> callback) {
        callback.setReturnValue(MapClassAliases.remap(callback.getReturnValue()));
    }
}
