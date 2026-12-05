package compat.cardboard;

import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.cardboardpowered.bridge.server.level.ServerPlayerBridge;

public final class PlayerTeleportContext {
    private record Transition(Player player, TeleportTransition target, TeleportCause cause) {}
    private static final ThreadLocal<Transition> ACTIVE = new ThreadLocal<>();

    private PlayerTeleportContext() {}

    public static ServerPlayer withCause(ServerPlayer player, TeleportTransition target, TeleportCause cause,
            Supplier<ServerPlayer> teleport) {
        var previous = ACTIVE.get();
        var bukkit = (Player) ((ServerPlayerBridge) player).getBukkitEntity();
        ACTIVE.set(new Transition(bukkit, target, cause));
        try {
            return teleport.get();
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static TeleportCause resolve(Player player, Location to, TeleportCause cause) {
        if (cause != TeleportCause.UNKNOWN || to == null) return cause;
        var active = ACTIVE.get();
        if (active == null || active.player() != player) return cause;
        var pos = active.target().position();
        if (pos.x != to.getX() || pos.y != to.getY() || pos.z != to.getZ()) return cause;
        ACTIVE.remove();
        return active.cause();
    }
}
