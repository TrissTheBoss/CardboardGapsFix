package compat.cardboard;

import org.bukkit.entity.Player;

public record PearlTeleportContext(Player player, double x, double y, double z) {
    public static final ThreadLocal<PearlTeleportContext> ACTIVE = new ThreadLocal<>();
}
