# CardboardGapsFix

Server-side Fabric mod for **Minecraft 26.3 / [Cardboard 26.3.0](https://github.com/slyphmp4/Cardboard/releases/tag/v26.3.0)**. It does not depend on Slimefun or modify plugin JARs, permissions, inventories, or saved data directly. See the [changelog](CHANGELOG.md) for development history.

This is a set of targeted compatibility fixes, not a replacement for Cardboard or a guarantee of Paper parity. Test your plugin and mod combination on a copy of your world.

## Build and install

1. With JDK 25 on `PATH`, run `sh build.sh` from this folder (Git Bash on Windows). The script uses an already-initialized Fabric server as its compile classpath. Start a matching Minecraft 26.3 server with Fabric Loader 0.20.1 or later, compatible Fabric API, and Cardboard 26.3.0 once to populate the libraries, then stop it. Run `sh build.sh /path/to/server` or omit the path if it is in a sibling folder named `Test Server`. Server files are not included in this repository.
2. Stop a **copy** of your test server, remove any older `cardboard-compat-patches-*.jar` from `mods/`, and put `build/cardboard-compat-patches-0.3.0.jar` there alongside Cardboard and Fabric API. Start the server normally. Do not put the mod JAR in `plugins/`. The build downloads JetBrains annotations from Maven Central on first use (compile-only; not bundled).
3. To roll back, stop the server and remove the patch JAR. Revalidate before changing Cardboard or Minecraft versions; the mod pins both because it hooks implementation details.

## First patch: duplicate single-block placement events

In the installed Cardboard JAR, `BlockItemMixin` dispatches `BlockPlaceEvent` inside `BlockItem.place`, before item consumption. `ItemStackMixin` captures the old state during the same use and can dispatch `BlockPlaceEvent` again after the item action. Slimefun Legacy's `BlockListener.onBlockPlaceExisting` can interpret that second event as a stale Slimefun block at an air replacement, drop the stored item, and remove its data. It can also cancel the event if it still identifies a Slimefun item in hand. This is the likely cause of the reported behavior, based on the installed bytecode.

The patch retires the captured snapshot only when the inner event has already been dispatched for that position and the same snapshot is the sole entry. The first event, its cancellation and `canBuild` checks, and native placement remain in place. Multi-block captures and item actions without an inner placement event are outside this patch's scope.

## In-game regression checklist

- Place the Slimefun Energy Regulator (or the exact head that failed) in Survival. It should stay placed without spawning an item, consume one held item, and retain its texture and Slimefun behavior.
- Repeat with a stack, offhand placement, and a wall-mounted head if supported by that item. Try a vanilla head and an ordinary block as controls.
- Break the placed Slimefun block and verify it drops the correct item once. Restart the test server and check that another placed copy retains its data.
- With a protection plugin that cancels `BlockPlaceEvent`, confirm a denied placement leaves both the world and held item unchanged. An event-counting listener should see one event per ordinary single-block placement.

## Additional fixes in 0.2.0

- Translate typed Bukkit `Particle.Spell` payloads for `EFFECT` and `INSTANT_EFFECT` into native 26.3 particle options. The old fallback cast the payload to `Void`, which paused Slimefun's Energy Regulator ticker during network visualization.
- Return mutable firework metadata even for unmodified Bukkit-spawned rockets. When the backing item is empty, materialize a rocket before applying metadata so changes are retained. The normal metadata and synchronization paths still handle rockets that already have a backing stack.

## World clock fix in 0.3.0

Cardboard returned elapsed game ticks from `World.getTime()`, so Slimefun solar generators could report night even in clear daylight. The patch returns the world's default clock modulo 24,000, or zero in dimensions without a default clock. It leaves `getFullTime()`, `getGameTime()`, and solar generation rules unchanged.

## Runtime probe

Run `BUILD_PROBE=1 sh build.sh`, then add `build/cardboard-compat-probe.jar` to `plugins/` only on a disposable test server running the patch. On startup it checks spell particles, firework metadata, and the world clock. With Slimefun enabled and clear skies in a fresh test world, it also calls the basic solar generator at noon and at night. Look for `PASS:` lines and remove the probe after testing.

The probe passed on a separate Cardboard server copy. It does not exercise client rendering or Slimefun's full network and research flows. In game, toggle a connected regulator's network visualization and unlock a research with celebration fireworks enabled.
