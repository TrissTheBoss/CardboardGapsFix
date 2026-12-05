package compat.probe;

import org.bukkit.plugin.java.JavaPlugin;

public final class WorldGuardCompatProbe extends JavaPlugin {
    @Override
    public void onEnable() {
        WorldGuardProbe.run(this);
        WorldGuardRemainingProbe.run(this);
    }
}
