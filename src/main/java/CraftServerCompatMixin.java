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

    // Cardboard's fallback region scheduler dispatches all regions to the server thread.
    @Inject(method = {
            "isOwnedByCurrentRegion(Lorg/bukkit/World;Lio/papermc/paper/math/Position;)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/World;Lio/papermc/paper/math/Position;I)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/Location;)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/Location;I)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/World;II)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/World;III)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/World;IIII)Z",
            "isOwnedByCurrentRegion(Lorg/bukkit/entity/Entity;)Z"
    }, at = @At("HEAD"), cancellable = true, require = 8)
    private void compat$checkRegionThread(CallbackInfoReturnable<Boolean> callback) {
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
