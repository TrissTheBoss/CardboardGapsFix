package compat.cardboard.mixin;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.bukkit.Chunk;
import org.bukkit.craftbukkit.CraftChunk;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CraftPlayer.class, remap = false)
abstract class PlayerSentChunksMixin {
    @Shadow public abstract ServerPlayer getHandle();

    @Inject(method = "getSentChunkKeys()Ljava/util/Set;", at = @At("HEAD"), cancellable = true)
    private void compat$sentChunkKeys(CallbackInfoReturnable<Set<Long>> callback) {
        callback.setReturnValue(compat$collectSent(getHandle()));
    }

    @Inject(method = "getSentChunks()Ljava/util/Set;", at = @At("HEAD"), cancellable = true)
    private void compat$sentChunks(CallbackInfoReturnable<Set<Chunk>> callback) {
        var player = getHandle();
        var level = player.level();
        var chunks = new HashSet<Chunk>();
        for (long key : compat$collectSent(player)) {
            chunks.add(new CraftChunk(level, ChunkPos.getX(key), ChunkPos.getZ(key)));
        }
        callback.setReturnValue(Set.copyOf(chunks));
    }

    @Inject(method = "isChunkSent(J)Z", at = @At("HEAD"), cancellable = true)
    private void compat$isChunkSent(long key, CallbackInfoReturnable<Boolean> callback) {
        var player = getHandle();
        compat$requireServerThread(player);
        callback.setReturnValue(compat$isTracked(player, ChunkPos.getX(key), ChunkPos.getZ(key)));
    }

    @Unique
    private static Set<Long> compat$collectSent(ServerPlayer player) {
        compat$requireServerThread(player);
        var keys = new HashSet<Long>();
        player.getChunkTrackingView().forEach(pos -> {
            if (compat$isTracked(player, pos.x(), pos.z())) keys.add(pos.pack());
        });
        return Set.copyOf(keys);
    }

    @Unique
    private static boolean compat$isTracked(ServerPlayer player, int x, int z) {
        return player.connection != null && player.level().getChunkSource().chunkMap.isChunkTracked(player, x, z);
    }

    @Unique
    private static void compat$requireServerThread(ServerPlayer player) {
        if (!player.level().getServer().isSameThread()) {
            throw new IllegalStateException("Sent chunks must be queried on the server thread");
        }
    }
}
