# Changelog

## 0.3.0

- Use the default world clock for Bukkit's relative `World.getTime()` instead of elapsed game ticks. This fixes the daylight check used by Slimefun's solar generators without altering the clock or generation rules.
- Extend the runtime probe to check the world clock and, when Slimefun is installed, basic solar output. The tested generator returned 2 in clear daylight and 0 at night.

## 0.2.0

- Convert typed `Particle.Spell` data for `EFFECT` and `INSTANT_EFFECT`. The previous conversion could throw and pause Slimefun's Energy Regulator ticker during network visualization.
- Supply mutable firework metadata for Bukkit-spawned rockets and create a backing rocket item when needed to retain edits. This addresses Slimefun research celebration errors.
- Add a runtime probe for particle conversion and firework metadata round-trips.

## 0.1.0

- Add a server-side Fabric patch targeting Minecraft 26.3 and Cardboard 26.3.0.
- Prevent duplicate `BlockPlaceEvent` dispatch for a single captured placement without bypassing the first event or its cancellation checks. Duplicate events could cause a newly placed Slimefun head to drop as if it were stale block data.
