package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import compat.cardboard.SpigotSettingsPath;
import java.io.File;
import java.util.List;
import joptsimple.OptionParser;
import joptsimple.OptionSet;
import net.minecraft.server.Main;
import org.spigotmc.SpigotConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = Main.class, remap = false)
abstract class SpigotSettingsOptionsMixin {
    @WrapOperation(method = "main", at = @At(value = "INVOKE", target = "Ljoptsimple/OptionParser;parse([Ljava/lang/String;)Ljoptsimple/OptionSet;"))
    private static OptionSet compat$parseSpigotSettings(OptionParser parser, String[] arguments, Operation<OptionSet> original) {
        var option = parser.acceptsAll(List.of("S", "spigot-settings"), "File for Spigot settings")
                .withRequiredArg().ofType(File.class);
        var options = original.call(parser, arguments);
        SpigotSettingsPath.select(options.valueOf(option));
        return options;
    }
}

@Mixin(value = SpigotConfig.class, remap = false)
abstract class SpigotSettingsLoadMixin {
    @ModifyVariable(method = "init(Ljava/io/File;)V", at = @At("HEAD"), argsOnly = true)
    private static File compat$useSelectedSpigotSettings(File file) {
        return SpigotSettingsPath.resolve(file);
    }
}
