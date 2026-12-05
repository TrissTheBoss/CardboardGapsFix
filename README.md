# CardboardGapsFix

CardboardGapsFix (CGF) is a server-side Fabric companion mod that fixes specific Bukkit API and event behavior in Cardboard. It is intended for **any plugin** that uses those APIs. [Slimefun Legacy](https://github.com/wickidcow/Slimefun-Legacy) is one of the larger plugins used to exercise the fixes; it is not required, bundled, or the focus of the project.

## Install

- **Minecraft:** 26.3
- **Cardboard:** [slyphmp4/Cardboard 26.3.0](https://github.com/slyphmp4/Cardboard/releases/tag/v26.3.0)
- **Java:** 25 or later
- **Fabric Loader:** 0.20.1 or later, with compatible Fabric API and the MixinExtras version declared in `fabric.mod.json`

Stop the server, download the JAR from [GitHub Releases](https://github.com/TrissTheBoss/CardboardGapsFix/releases/latest), and put it in `mods/` next to Cardboard and Fabric API. Remove any older active CGF JAR; keep only one. Start the server normally. Bukkit plugins still belong in `plugins/`.

CGF targets this specific Cardboard build because it hooks implementation details. Production fixes live at the native Minecraft/Cardboard boundary: they expose Bukkit/Paper behavior and let installed plugins decide policy. The mod does not query any third-party plugin's configuration, flags, or permissions. It is not a replacement for Cardboard or a guarantee of Paper parity. Test your plugin and mod combination on a copy of your world.

## What it fixes

| Area | Behavior |
| --- | --- |
| Block-item placement | Dispatches one Bukkit placement event for the native placement, with the clicked block, correct hand, and pre-placement snapshots. Multi-block placements such as doors use a single `BlockMultiPlaceEvent`. Denied placements restore captured blocks before item consumption. Listener writes are excluded from the placement capture. Special item-use paths that do not use `BlockItem.place` retain Cardboard's handling. |
| Spell particles | Converts Bukkit `Particle.Spell` for `EFFECT` and `INSTANT_EFFECT` to native particle options. |
| Fireworks | Returns mutable metadata for Bukkit-spawned rockets and retains edits when the original backing item was empty. |
| World clock | `World.getTime()` reports relative time from the default world clock; elapsed game time and absolute clock time are unchanged. |
| Rich chat | Preserves Spigot click and hover events, and bridges plugin-redispatched player chat to the native filtering and broadcast path. |
| Fluid spread | Fires a cancellable Bukkit `BlockFromToEvent` for downward and sideways flow. WorldGuard's `water-flow` flag still requires `regions.high-frequency-flags: true`. |
| Fire and snow golem trails | Dispatches cancellable Bukkit events before fire burns a block, spreads into air, or starts from lava, and before a snow golem leaves a trail. |
| Lava hardening | Fires a cancellable `BlockFormEvent` when lava hardens in place into obsidian, cobblestone, or basalt. |
| Natural block changes | Bridges snow, ice, coral and soil fade, grass and mycelium spread, farmland trampling, and dripleaf tilt. Honors Cardboard's existing leaf-decay cancellation before drops or removal. |
| Ender pearl landings | Preserves the `ENDER_PEARL` cause on Cardboard's existing teleport event. This does not block throwing the item. |
| Explosion knockback | Fires entity knockback events before applying an entity-caused blast's impulse to the server and client. |
| Riding, vehicles and potions | Fires cancellable Bukkit mount and attack-driven vehicle destruction events, and honors splash potion cancellation and per-target intensity. |
| TNT detonation | Fires `ExplosionPrimeEvent` before primed TNT detonates, honoring cancellation, radius, and fire settings. |
| Scheduler thread checks | `isGlobalTickThread()` and region-ownership checks distinguish the native server thread from async scheduler jobs on Cardboard's single-threaded region fallback. |
| World dimension query | Implements the deprecated `World.isNatural()` using Paper 26.3's dimension-attribute predicate. |
| Spigot settings path | Honors dedicated-server `--spigot-settings <file>` / `-S <file>` instead of always reading `spigot.yml`. |
| Typed damage and sent chunks | Applies Bukkit `DamageSource` damage through the native path and exposes the player's native tracked chunks, excluding pending sends. |
| Paper implementation bridges | Exposes the dedicated CraftServer return descriptor, aliases CraftBukkit map types to Cardboard's implementations in plugin bytecode, and forwards the legacy player command method through Cardboard's normal unsigned command path. |

### Compatibility observations

On the target stack, WorldEdit 7.4.6, WorldGuard 7.0.21, Multiverse-Portals 5.3.0, VotingPlugin development build 2493, and InteractiveChat 2026.1.3.0 enabled in a disposable server smoke test. This is not a guarantee of in-game compatibility. Cardboard's runtime `Server#createWorld` path is incomplete, so enabling Multiverse does not imply world creation or import works. QuickShop's database checks are not bypassed. Plugins that parse a legacy versioned CraftBukkit package name need a compatible build; CGF does not spoof the server package or version.

See the [Cardboard API audit](CARDBOARD_API_AUDIT.md) for source-backed Bukkit, Spigot, and Paper coverage and gaps. See the [WorldGuard flag matrix](WORLDGUARD.md) for the audited WorldGuard 7.0.21 flags, their dependencies, and what still needs gameplay verification. For InteractiveChat's `%player_name%`, install PlaceholderAPI's Player expansion (`/papi ecloud download Player`, then `/papi reload`); CGF does not provide it.

See the [changelog](CHANGELOG.md) for development history.

## Update from the server

Players see a notice on joining when a newer stable release is available. `/cgf update` requires `cgf` (operators by default; `cgf.admin` is a legacy alias). It downloads the public release without credentials and checks the asset digest, mod ID, version, and declared platform dependencies.

Once the command reports `Staged`, stop the server normally. On Windows, wait for `Installed staged update` in `logs/cgf-update.log` after Java exits. Then start the server again with your usual launcher. The new JAR gets its versioned filename and the old JAR becomes a non-loadable `.jar.bak`. No extra flags, token, or special launcher are needed. A forced kill does not apply the update. GitHub API rate limits may delay checks.

To roll back, stop the server, move the current JAR out of `mods/`, and rename the backup to end in `.jar`. To remove CGF entirely, stop the server and remove its JAR.

## Build and test

Start a matching Fabric/Cardboard server once and stop it so the build libraries are available. With JDK 25 on `PATH`, run `sh build.sh /path/to/server` (Git Bash on Windows). The path can be omitted for a sibling directory named `Test Server`. The script downloads compile-only JetBrains annotations on first use and writes the mod JAR to `build/`.

Run `BUILD_PROBE=1 sh build.sh /path/to/server` to build the optional Bukkit probe in `build/cardboard-compat-probe.jar`. Install it in `plugins/` **only on a disposable server**: it changes blocks and temporarily changes world time. It checks adjacent head placement with both hands, cancelled placement, listener changes, multi-block rollback, spell particles, fireworks, the world clock, and global-vs-async thread identity. With Slimefun enabled and clear skies, it also checks basic solar output. The core mod and this probe build do not require any Bukkit plugin JAR on the compile classpath. Look for `PASS:` lines and remove the probe afterward.

For the separate WorldGuard consumer regression suite, run `BUILD_WORLDGUARD_PROBE=1 sh build.sh /path/to/server` with WorldEdit and WorldGuard in that server's `plugins/`. Install `build/cardboard-worldguard-probe.jar` only on a disposable server. It verifies the native DENY/ALLOW cases listed in the flag matrix. Disable competing protections such as global fire-spread prevention for the ALLOW controls. Neither probe ships with the mod.

For in-game validation, reproduce the issue with the exact plugin and item. Check that the existing support and new placement both remain, item count drops by one on success, and denied placement consumes nothing. When reporting an issue, include exact Minecraft, Cardboard, CGF, and plugin versions, reproduction steps, and the relevant log excerpt.

### Publish a release

Update the version in `src/main/resources/fabric.mod.json` and `build.sh`, record changes in `CHANGELOG.md`, build, run the probe, and push the source commit. Publish a stable GitHub Release tagged `vMAJOR.MINOR.PATCH` with `cardboard-compat-patches-MAJOR.MINOR.PATCH.jar` from that commit. Do not upload server files, logs, or the probe JAR.
