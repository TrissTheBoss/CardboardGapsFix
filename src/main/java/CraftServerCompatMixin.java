package compat.cardboard.mixin;

import net.minecraft.server.dedicated.DedicatedServer;
import org.bukkit.craftbukkit.CraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftServer.class, remap = false)
abstract class CraftServerCompatMixin {
    @Inject(method = "isGlobalTickThread()Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void compat$checkGlobalThread(CallbackInfoReturnable<Boolean> callback) {
        var server = CraftServer.console;
        callback.setReturnValue(server != null && server.isSameThread());
    }

    // Paper plugins link against this exact return descriptor. The JVM can keep
    // it alongside Cardboard's existing getServer():MinecraftServer method.
    @Unique
    public DedicatedServer getServer() {
        return (DedicatedServer) CraftServer.console;
    }
}
