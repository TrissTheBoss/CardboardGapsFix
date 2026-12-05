package compat.probe;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftParticle;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.plugin.java.JavaPlugin;

public final class CompatProbe extends JavaPlugin {
    @Override
    public void onEnable() {
        try {
            Class.forName("org.bukkit.craftbukkit.event.CraftEventFactory", false,
                    CraftParticle.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Missing placement event factory", e);
        }
        check(getServer().isGlobalTickThread(), "Server thread must own the global tick");
        getServer().getScheduler().runTaskLaterAsynchronously(this, () -> {
            check(!getServer().isGlobalTickThread(), "An asynchronous worker must not own the global tick");
            getLogger().info("PASS: global tick thread and async worker are distinguished");
        }, 1);
        checkSpell(Particle.EFFECT, ParticleTypes.EFFECT);
        checkSpell(Particle.INSTANT_EFFECT, ParticleTypes.INSTANT_EFFECT);
        var world = getServer().getWorlds().getFirst();
        var location = world.getSpawnLocation().add(0, 2, 0);
        world.spawnParticle(Particle.INSTANT_EFFECT, location, 1, new Particle.Spell(Color.RED, 0.5f));
        var rocket = (Firework) world.spawnEntity(location, EntityType.FIREWORK_ROCKET);
        try {
            var meta = rocket.getFireworkMeta();
            check(meta != null, "Missing initial rocket metadata");
            var effect = FireworkEffect.builder().withColor(Color.RED).build();
            var name = net.kyori.adventure.text.Component.text("Compatibility probe");
            meta.displayName(name);
            meta.addEffect(effect);
            meta.setPower(2);
            rocket.setFireworkMeta(meta);
            var roundTrip = rocket.getFireworkMeta();
            var stack = ((org.bukkit.craftbukkit.entity.CraftFirework) rocket).getHandle().getItem();
            check(roundTrip.getPower() == 2 && roundTrip.getEffects().equals(meta.getEffects())
                                        && name.equals(roundTrip.displayName()),
                    "Rocket metadata did not round-trip: power=" + roundTrip.getPower()
                                                + ", effects=" + roundTrip.getEffects() + ", stack=" + stack);
        } finally {
            rocket.remove();
        }
        getLogger().info("PASS: spell particle conversion and firework metadata round-trip");
        checkWorldTime(world);
        PlacementProbe.run(this);
        FluidProbe.run(this);
                if (getServer().getPluginManager().isPluginEnabled("WorldGuard")) {
                    WorldGuardProbe.run(this);
                }
    }

    private void checkWorldTime(World world) {
        long originalClock = world.getFullTime();
        long gameTime = world.getGameTime();
        try {
            world.setFullTime(54_000);
            check(world.getFullTime() == 54_000 && world.getTime() == 6_000,
                    "World time did not report noon on the third day: " + world.getTime());
            check(world.getGameTime() == gameTime, "Setting the world clock also changed game time");
            var slimefun = getServer().getPluginManager().getPlugin("Slimefun");
            if (slimefun != null && slimefun.isEnabled()) {
                checkSolarOutput(world, slimefun.getClass().getClassLoader());
            }
            world.setTime(1_000);
            check(world.getFullTime() == 73_000 && world.getTime() == 1_000,
                    "Setting an earlier time did not advance to the next day");
            for (var candidate : getServer().getWorlds()) {
                if (candidate.getEnvironment() == World.Environment.NETHER) {
                    check(candidate.getTime() == 0, "A clockless world had nonzero time");
                }
            }
            getLogger().info("PASS: relative world clock and independent game time");
        } finally {
            world.setFullTime(originalClock);
        }
    }

    private void checkSolarOutput(World world, ClassLoader slimefunLoader) {
        var location = world.getSpawnLocation();
        world.getChunkAt(location);
        location.setY(world.getMaxHeight() - 1);
        check(!world.hasStorm() && !world.isThundering() && location.getBlock().getLightFromSky() == 15,
                "Solar probe needs a clear Overworld test site with full skylight");
        try {
            var itemType = slimefunLoader.loadClass("io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem");
            var blockData = slimefunLoader.loadClass("com.xzavier0722.mc.plugin.slimefun4.storage.controller.ASlimefunDataContainer");
            var generator = itemType.getMethod("getById", String.class).invoke(null, "SOLAR_GENERATOR");
            check(generator != null, "Missing Slimefun SOLAR_GENERATOR");
            var output = generator.getClass().getMethod("getGeneratedOutput", Location.class, blockData);
            int day = (int) output.invoke(generator, location, null);
            world.setFullTime(66_000);
            int night = (int) output.invoke(generator, location, null);
            check(day > 0 && night == 0, "Unexpected basic solar output: day=" + day + ", night=" + night);
            getLogger().info("PASS: Slimefun solar output, day=" + day + ", night=" + night);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not call the Slimefun solar generator", e);
        } finally {
            world.setFullTime(54_000);
        }
    }

    private static void checkSpell(Particle bukkit, ParticleType<SpellParticleOption> nativeType) {
        var converted = CraftParticle.createParticleParam(bukkit, new Particle.Spell(Color.RED, 0.5f));
        check(converted instanceof SpellParticleOption spell && spell.getType() == nativeType
                        && spell.getPower() == 0.5f && spell.getRed() == 1f && spell.getGreen() == 0f
                        && spell.getBlue() == 0f,
                "Wrong spell particle options for " + bukkit);
    }

    private static void check(boolean passed, String message) {
        if (!passed) {
            throw new IllegalStateException(message);
        }
    }
}
