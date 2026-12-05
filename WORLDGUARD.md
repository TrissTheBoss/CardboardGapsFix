# WorldGuard 7.0.21 coverage

Inventory source: `javap -c -p -classpath worldguard-bukkit-7.0.21.jar com.sk89q.worldguard.protection.flags.Flags`. This covers the built-in registration names, not custom flags from other plugins. A producer listed as **present** was found by static inspection, not verified in gameplay. **Partial** means at least one path is missing or not located. **Verified** means the disposable-server regression probe checked event cancellation and final world state with both WorldGuard DENY and ALLOW. **Query** means there is no dedicated Bukkit event for the flag.

Test on a disposable server: use a non-op with no `worldguard.region.bypass.<world>` and no conflicting plugin restrictions. Use an isolated region, check priorities and inheritance, and use `-g all` for deny/allow comparisons before testing default groups. Enable `regions.high-frequency-flags` for the relevant flags. Compare the same native action with DENY and ALLOW, recording final block/entity/player state, not just emitted events. For flows, put the source inside the region. Use separate controls for projectile, redstone, and direct player actions.

| Built-in flags | Dependency and status | Native check |
|---|---|---|
| `passthrough`, `nonplayer-protection-domains`, `build`, `deny-message` | Query: region membership, associables and prevention delegation | Compare outsider/member block and piston actions; check denial text |
| `block-break`, `block-place` | Present: break, place and multi-place events | Mine a block; place ordinary, multipart and attached blocks; compare rollback and inventory |
| `use`, `interact`, `chest-access`, `use-anvil`, `item-frame-rotation`, `vehicle-place` | Present ordinary interactions; partial coverage of special actions | Operate buttons, doors, chests and anvils, rotate a filled frame (use `item-frame-rotation`, not `use`), and place boat/cart |
| `respawn-anchors` | Verified: a non-op region member without bypass could not activate a charged Overworld anchor with DENY; it exploded with ALLOW. | Glowstone charging, Nether spawn binding, and off-hand paths still need separate tests. |
| `block-trampling`, `use-dripleaf` | Verified: a native entity fall on farmland and initial body-weight dripleaf tilt obey DENY/ALLOW. | Test projectile-triggered tilt separately. |
| `sleep`, `lighter` | Partial: bed enter missing; lighter uses interaction | Enter a bed at night; light a block |
| `ride`, `vehicle-destroy` | Verified: native boat and minecart mounting and survival/creative melee destruction obey DENY/ALLOW. | Test other mounts and damage sources separately. |
| `entity-painting-destroy`, `entity-item-frame-destroy` | Partial: hanging damage/break producers not located | Test mob/projectile damage, explosion and support loss separately. |
| `fall-damage` | Verified: native fall damage emits Bukkit `FALL` and obeys DENY/ALLOW. | Compare final health. |
| `damage-animals`, `pvp`, `mob-damage`, `invincible`, `firework-damage` | Partial: damage listener exists but damage cause/source mapping incomplete | Test melee, projectile, firework, fall and environmental damage separately; compare health |
| `potion-splash` | Verified: a native Slowness splash obeys DENY/ALLOW. Lingering impact and cloud application still lack verified bridges. | Compare actual status effects; particles alone are not a failure. |
| `item-pickup`, `item-drop`, `exp-drops` | Partial: item hooks present; mining XP producer not located | Drop and pick up items; mine XP ore, kill mobs, and throw XP bottle separately |
| `tnt` | Verified: TNT block damage denied/allowed; a separate Bukkit listener verified that cancelling the new pre-detonation `ExplosionPrimeEvent` prevents the blast. | Non-op main-hand flint-and-steel ignition also passed DENY/ALLOW. Redstone/chain ignition, minecart TNT, and entity damage/knockback still need separate tests. |
| `creeper-explosion`, `ghast-fireball`, `other-explosion`, `enderdragon-block-damage` | Partial: explode events exist; prime and source-specific damage incomplete | Compare prime, entity damage, and block destruction for each source; TNT includes flame, redstone and chain ignition |
| `wither-damage` | Verified: the Wither's post-hit block-clearing AI obeys DENY/ALLOW. | Spawn blast, Wither skulls, and entity damage need separate controls. |
| `wind-charge-burst`, `breeze-charge-explosion` | Verified: native bursts skip protected lever activation and player knockback with DENY, including the client impulse; ALLOW restores both. | Burst sound/particles are not the enforcement target. Direct-hit damage and other affected entities need separate controls. |
| `enderman-grief`, `ravager-grief` | Verified: native Enderman pickup and placement and Ravager crop destruction obey DENY/ALLOW. | Ravager leaf destruction is bridged but needs a separate gameplay control. |
| `snowman-trails` | Verified: native golem `EntityBlockFormEvent` before write | Native golem AI placed a snow layer with ALLOW and left air with DENY |
| `mob-spawning`, `deny-spawn` | Partial: Bukkit creature spawning exists; natural and pre-spawn paths not located | Natural spawn, egg, spawner and breeding; compare denied type to allowed type |
| `pistons` | Verified: a loaded piston extended with ALLOW and did not extend with DENY. WorldGuard checks affected blocks and does not treat an empty extension as moving a protected block. | Sticky retraction and cross-boundary moves still need tests. |
| `fire-spread`, `lava-fire` | Verified: adjacent-block consumption, spread into air, and native lava ignition obey DENY/ALLOW. | EssentialsXProtect's global `protect.prevent.fire-spread` and `protect.prevent.lava-fire-spread` can independently block the ALLOW controls. |
| `lightning` | Partial: API lightning differs from native weather | Verify natural storm strike, not just `/summon` or a plugin strike |
| `snow-fall`, `ice-form`, `frosted-ice-form` | Partial: block form paths | Test snowfall, freezing water, and walking with Frost Walker |
| `snow-melt`, `ice-melt`, `frosted-ice-melt` | Verified: native ticks preserved protected snow and ice with DENY and let them melt with ALLOW. | Snow layer, ordinary ice, and final-age frosted ice were tested; don't confuse player breaking with melting. |
| `soil-dry`, `coral-fade` | Verified: dry farmland conversion and coral block fade obey DENY/ALLOW. | Coral plant bridge added; plant and fan variants still need independent controls. |
| `copper-fade` | Partial: native fade paths | Let unwaxed copper age |
| `grass-growth` | Verified: grass spread from a grass block into adjacent dirt obeys DENY/ALLOW. | Mycelium shares this native path; verify its separate flag independently. |
| `mushroom-growth`, `mycelium-spread`, `vine-growth`, `rock-growth`, `sculk-growth`, `crop-growth` | Partial: block spread/grow, structure grow and fertilize paths | Trigger each natural change and test bone meal separately; rock includes pointed dripstone |
| `leaf-decay` | Verified: native oak leaf decay honors the existing Bukkit event cancellation before drops or removal. | Compare unsupported natural leaves under DENY and ALLOW; player breaking is a separate action. |
| `water-flow`, `lava-flow` | Present: sideways and downward events; water confirmed in user gameplay, lava not yet verified | Place each source and compare horizontal and vertical target fluid |
| `moisture-change` | Partial: native moisture producer not located | Hydrate farmland |
| `lava-harden` | Verified: cancellable `BlockFormEvent` for in-place lava hardening into obsidian, cobblestone, and basalt. | Downward lava forming stone in a water block is a separate path; WorldGuard's lava-hardening check expects the old block to be lava. |
| `weather-lock`, `time-lock` | Query: player session and per-client weather/time APIs | Compare client display inside/outside while server clock and weather remain unchanged |
| `send-chat`, `receive-chat`, `blocked-cmds`, `allowed-cmds` | Present: legacy asynchronous chat and command preprocessing; plugin redispatch not verified | Use two clients inside/outside; test plain chat and InteractiveChat independently; run allowed and denied commands |
| `teleport`, `teleport-message`, `spawn` | Present: WorldGuard teleport command and respawn event paths | Use region teleport; respawn after death; compare member/nonmember defaults |
| `entry`, `exit`, `exit-override`, `exit-via-teleport`, `entry-deny-message`, `exit-deny-message` | Present: movement and ordinary teleport; special ways of moving may differ | Walk and teleport in/out as nonmember; check overrides and denial text |
| `enderpearl` | Verified: a native pearl landing fired `ENDER_PEARL` once and obeyed DENY/ALLOW. | The throw itself is not blocked; compare the player's final position. |
| `chorus-fruit-teleport` | Verified: native chorus fruit teleport uses the correct Bukkit cause and obeys DENY/ALLOW. | Compare final position, not item consumption. |
| `greeting`, `farewell`, `greeting-title`, `farewell-title`, `notify-enter`, `notify-leave`, `game-mode` | Query: movement sessions, message/title/game mode APIs and notification permissions | Cross boundary in both directions; observe messages, titles, observer notifications and game mode |
| `natural-health-regen` | Verified: native saturation healing emits `SATIATED` and obeys DENY/ALLOW. | Test other natural regeneration rate separately. |
| `natural-hunger-drain` | Present: hunger hook not verified in gameplay. | Exhaust hunger by sprinting. |
| `heal-delay`, `heal-amount`, `heal-min-health`, `heal-max-health`, `feed-delay`, `feed-amount`, `feed-min-hunger`, `feed-max-hunger` | Query: periodic session and health/food APIs | Take damage and lose hunger; compare delay, increment and caps; disable vanilla regeneration |

Multiverse runtime world creation is separate. The installed Cardboard `CraftServer.createWorld(WorldCreator)` returns `null` on the new-world path. Do not treat successful registration alone as a fix: verify independent storage, save/restart, reload, and unload before releasing a bridge for that path.
