package compat.cardboard;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.bukkit.Bukkit;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.cardboardpowered.bridge.commands.CommandSourceStackBridge;

public final class CardboardGapsFix implements DedicatedServerModInitializer {
    private static final String ADMIN = "cgf";
        private static final String LEGACY_ADMIN = "cgf.admin";
    private final ReleaseUpdater updater = new ReleaseUpdater();
    private final AtomicBoolean updating = new AtomicBoolean();

    @Override
    public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            var manager = Bukkit.getPluginManager();
            if (manager.getPermission(ADMIN) == null) {
                manager.addPermission(new Permission(ADMIN, "Manage CardboardGapsFix updates", PermissionDefault.OP));
            }
            updater.check(false).exceptionally(error -> {
                System.getLogger("CardboardGapsFix").log(System.Logger.Level.WARNING, errorMessage(error));
                return null;
            });
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> updater.applyOnStop());
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                dispatcher.register(Commands.literal("cgf").then(Commands.literal("update")
                        .requires(CardboardGapsFix::canUpdate)
                        .executes(context -> update(context.getSource())))));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var id = handler.player.getUUID();
            var connection = handler.player;
            updater.check(false).thenAccept(release -> {
                if (release.version().compareTo(updater.current) > 0) {
                    server.execute(() -> {
                        if (server.getPlayerList().getPlayer(id) != connection) return;
                        var player = Bukkit.getPlayer(id);
                        String hint = player != null && hasUpdatePermission(player) ? " Run /cgf update." : "";
                        connection.sendSystemMessage(Component.literal("[CGF] Update available: "
                                + release.version().getFriendlyString() + "." + hint));
                    });
                }
            });
        });
    }

    private static boolean canUpdate(CommandSourceStack source) {
        var sender = ((CommandSourceStackBridge) (Object) source).getBukkitSender();
        return sender != null && hasUpdatePermission(sender);
            }

            private static boolean hasUpdatePermission(org.bukkit.command.CommandSender sender) {
                return sender.isPermissionSet(ADMIN) ? sender.hasPermission(ADMIN)
                        : sender.hasPermission(ADMIN) || sender.hasPermission(LEGACY_ADMIN);
    }

    private int update(CommandSourceStack source) {
        if (!updating.compareAndSet(false, true)) {
            reply(source, "An update check is already running.");
            return 0;
        }
        reply(source, "Checking GitHub for a release...");
        updater.check(true).thenCompose(release -> {
            if (release.version().compareTo(updater.current) <= 0) {
                return java.util.concurrent.CompletableFuture.completedFuture("No newer release. Running "
                                        + updater.current.getFriendlyString() + "; latest release is "
                                        + release.version().getFriendlyString() + ".");
            }
            return updater.stage(release).thenApply(path -> "Staged " + release.version().getFriendlyString()
                    + ". Stop the server normally. Once the shutdown log or logs/cgf-update.log confirms installation, start it again.");
        }).whenComplete((message, error) -> {
            updating.set(false);
            source.getServer().execute(() -> {
                if (error == null) {
                    reply(source, message);
                } else {
                    source.sendFailure(Component.literal("[CGF] " + errorMessage(error)));
                }
            });
        });
        return 1;
    }

    private static void reply(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal("[CGF] " + message), false);
    }

    private static String errorMessage(Throwable error) {
        while (error instanceof java.util.concurrent.CompletionException && error.getCause() != null) {
            error = error.getCause();
        }
        return error instanceof IOException && error.getClass() == IOException.class
                ? error.getMessage() : "GitHub update failed (" + error.getClass().getSimpleName() + ").";
    }
}
