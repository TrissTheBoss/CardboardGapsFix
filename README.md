# CardboardGapsFix

Server-side Fabric mod for **Minecraft 26.3 / [Cardboard 26.3.0](https://github.com/slyphmp4/Cardboard/releases/tag/v26.3.0)**. It does not depend on Slimefun or modify plugin JARs, permissions, inventories, or saved data directly. See the [changelog](CHANGELOG.md) for development history.

This is a set of targeted compatibility fixes, not a replacement for Cardboard or a guarantee of Paper parity. Test your plugin and mod combination on a copy of your world.

## Build and install

1. With JDK 25 on `PATH`, run `sh build.sh` from this folder (Git Bash on Windows). The script uses an already-initialized Fabric server as its compile classpath. Start a matching Minecraft 26.3 server with Fabric Loader 0.20.1 or later, compatible Fabric API, and Cardboard 26.3.0 once to populate the libraries, then stop it. Run `sh build.sh /path/to/server` or omit the path if it is in a sibling folder named `Test Server`. Server files are not included in this repository.
2. Stop a **copy** of your test server, remove any older `cardboard-compat-patches-*.jar` from `mods/`, and put `build/cardboard-compat-patches-0.5.0.jar` there alongside Cardboard and Fabric API. Start the server normally. Do not put the mod JAR in `plugins/`. The build downloads JetBrains annotations from Maven Central on first use (compile-only; not bundled).
3. To roll back, stop the server and remove the patch JAR. Revalidate before changing Cardboard or Minecraft versions; the mod pins both because it hooks implementation details.

## Updates

The server checks GitHub on startup and on player join (cached for ten minutes). Players who join when a newer stable release is available see a notice. `/cgf update` requires `cgf.admin` (granted to operators by default); it checks immediately and downloads the next JAR in the background. Public releases need no token. For the private repository, set `CGF_GITHUB_TOKEN` in the server process environment to a fine-grained GitHub token with **Contents: Read-only** on `TrissTheBoss/CardboardGapsFix`. Organization approval or SSO authorization may also be required. Do not put the token in source, batch files, or chat. GitHub does not allow access to private releases without authorization.

The updater verifies the GitHub asset digest, mod ID, version, and declared platform dependencies. It writes a `.jar.pending` next to the active JAR; no server code is replaced or restarted while running. The update-aware test-server `start.bat` applies it on the next launch and leaves a `.jar.bak` backup. On other launchers, stop the server, back up the active JAR outside `mods/`, and rename the pending file over the original `.jar` before restarting. Keep only one active CGF JAR.

### Publishing a release

Update the version in `src/main/resources/fabric.mod.json` and `build.sh`, record changes in `CHANGELOG.md`, build and run the runtime probe, and push the source commit. Create a stable GitHub Release tagged `vMAJOR.MINOR.PATCH` at that commit with the exact asset name `cardboard-compat-patches-MAJOR.MINOR.PATCH.jar`. Do not upload the server, logs, token, or probe JAR. The updater uses GitHub's Latest Release endpoint; drafts and prereleases are not used.

## First patch: duplicate single-block placement events

In the installed Cardboard JAR, `BlockItemMixin` dispatches `BlockPlaceEvent` inside `BlockItem.place`, before item consumption. `ItemStackMixin` captures the old state during the same use and can dispatch `BlockPlaceEvent` again after the item action. Slimefun Legacy's `BlockListener.onBlockPlaceExisting` can interpret that second event as a stale Slimefun block at an air replacement, drop the stored item, and remove its data. It can also cancel the event if it still identifies a Slimefun item in hand. This is the likely cause of the reported behavior, based on the installed bytecode.

The patch retires the captured snapshot only when the inner event has already been dispatched for that position and the same snapshot is the sole entry. The first event, its cancellation and `canBuild` checks, and native placement remain in place. Multi-block captures and item actions without an inner placement event are outside this patch's scope.

Version 0.4.0 isolates item-use captures, excludes world changes made by placement listeners from the capture, and corrects `getBlockAgainst()` for block-item placement. These changes prevent stale or unrelated snapshots from being reused by Cardboard's fallback placement handler.

## In-game regression checklist

- Place the Slimefun Energy Regulator (or the exact head that failed) in Survival. It should stay placed without spawning an item, consume one held item, and retain its texture and Slimefun behavior.
- Place two network components adjacent by clicking the first one while placing the second. Both should remain, and the regulator should recognize both. Deny a placement, then retry in an allowed location and check that neither the existing block nor the held item disappears.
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
