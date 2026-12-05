# Changelog

## 0.6.10

- Implement the deprecated `World.isNatural()` using Paper 26.3's dimension-attribute predicate.
- Honor the dedicated-server `--spigot-settings` and `-S` options when loading Cardboard's Spigot configuration.
- Verify both option names load the selected configuration without changing the default file.

## 0.6.9

- Route `LivingEntity#damage(double, DamageSource)` through native damage handling.
- Return real native tick-thread ownership from all eight Cardboard region ownership overloads.
- Expose Paper sent-chunk queries from native tracking state without forcing chunk loads.
- Add plugin-independent regression checks for all three API gaps.

## 0.6.8

- Preserve native fall-damage and food-regeneration causes on Cardboard's existing Bukkit events.
- Share a cause-preserving player teleport bridge for pearl landings and chorus fruit.
- Emit cancellable entity block-change events before Enderman pickup/placement, Ravager crop and leaf destruction, and Wither collision clearing.
- Separate the generic Bukkit probe from the optional WorldGuard consumer regression suite.

## 0.6.7

- Bridge native farmland trample and drying, initial dripleaf tilt, coral block and plant fade, and grass/mycelium spread to Bukkit protection events.
- Bridge fire spreading into air and lava ignition with distinct Bukkit ignition causes.
- Verify WorldGuard DENY/ALLOW for seven reported block-mutating paths on the disposable server.

## 0.6.6

- Fire cancellable entity mount and vehicle destruction events on native riding and attack paths.
- Bridge native splash potion application to Bukkit with per-target intensities.
- Verify WorldGuard DENY/ALLOW for boat and minecart mounts and melee destruction, and a Slowness splash.

## 0.6.5

- Preserve the `ENDER_PEARL` cause on Cardboard's existing player teleport event.
- Emit cancellable snow and ice fade events, retry denied frosted-ice melts, and honor leaf-decay cancellation before drops and removal.
- Dispatch explosion knockback events for entity-caused blasts and apply the resulting impulse to both server physics and the player packet.
- Verify WorldGuard DENY/ALLOW for pearl landings, snow and ice melt, leaf decay, and player/Breeze wind charge block triggers and knockback.

## 0.6.4

- Emit cancellable block formation events for in-place lava hardening into obsidian, cobblestone, and basalt.
- Verify WorldGuard DENY/ALLOW for all three products, main-hand flint-and-steel TNT ignition, and charged Overworld anchor activation without operator bypass.

## 0.6.3

- Fire a cancellable `ExplosionPrimeEvent` before primed TNT detonates, honoring plugin changes to blast radius and fire.
- Verify WorldGuard DENY/ALLOW for loaded piston extension and TNT block damage on the target stack.

## 0.6.2

- Dispatch cancellable Bukkit events for native fire consumption and snow golem trails.
- Verify WorldGuard DENY/ALLOW controls for both native paths and document the full WorldGuard 7.0.21 flag inventory.

## 0.6.1

- Preserve Spigot chat click and hover data without changing action-bar routing.
- Bridge plugin-redispatched player chat to native validation, decoration, filtering, and broadcast.
- Dispatch cancellable Bukkit fluid-flow events for downward and sideways spread.

## 0.6.0

- Return the correct native thread identity from `isGlobalTickThread()` instead of classifying scheduler workers as global tick threads.
- Bridge Paper's dedicated CraftServer return descriptor, map rendering class names, and player command method without modifying plugin JARs.
- Smoke-test WorldEdit, WorldGuard, Multiverse-Portals, VotingPlugin, and InteractiveChat with the new bridges.

## 0.5.9

- Dispatch one Bukkit event per native block-item placement, including a multi-block event when needed. Use the actual clicked block and placement hand, and restore pre-placement snapshots on denial before consuming the item.
- Add a placement regression probe and document CGF as a general Cardboard compatibility mod.

## 0.5.8

- Version-only test release for verifying the JAR filename change when updating from 0.5.7.

## 0.5.7

- Install updates under the new release's versioned JAR filename. Move the old JAR to a non-loadable backup and restore it if promoting the staged download fails.

## 0.5.6

- Version-only test release for verifying updates from 0.5.5.

## 0.5.5

- Use `cgf` for update permission and continue accepting older `cgf.admin` grants.
- Show the running and latest release versions when no update is available, and identify GitHub rate-limit errors.

## 0.5.4

- Publish a follow-up release to verify the launcher-independent upgrade from 0.5.3. No gameplay changes.

## 0.5.3

- Apply verified staged updates on a normal server shutdown without a custom launcher. On Windows, a helper waits for Java to release the loaded JAR before replacing it.
- Retain the previous JAR as a backup.

## 0.5.2

- Download public GitHub release assets without credentials or extra launch configuration. Keep SHA-256 and mod compatibility verification.

## 0.5.1

- Display the mod as CardboardGapsFix while retaining the existing Fabric mod ID and update asset naming convention.

## 0.5.0

- Add `/cgf update` with the `cgf.admin` permission and join notices for newer stable GitHub releases.
- Support private release downloads with a server-side read-only GitHub token. Validate downloads and stage them for the next launch instead of replacing a running mod.

## 0.4.0

- Scope Cardboard's captured block states to each item use so a failed placement cannot leave snapshots for the next placement.
- Exclude Bukkit placement listeners' own world writes from the placement capture and report the actual clicked block as `getBlockAgainst()` for ordinary block-item placement.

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
