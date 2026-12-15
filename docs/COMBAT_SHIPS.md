# Combat ships

Read this before implementing or revising the combat side of the three fishing ships: their hulls, hullmods, weapons, ship systems, wings, combat rendering and combat AI. It records the approved concept, the decisions taken, the engine facts the design depends on, open questions and the build plan. It does not govern the ships' campaign role or quest flow ([FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md)), player-facing text ([DIALOGUE.md](DIALOGUE.md), [LORE.md](LORE.md)) or Java UI contracts ([UI.md](UI.md)). Move implemented technical detail to [ARCHITECTURE.md](ARCHITECTURE.md) and tick the plan here.

Engine facts below are from Starsector 0.98a-RC8 (the `starsector-knowledge` skill: `api/`, decompiled `obf/`, `data/`) unless marked otherwise. Line references are to that build.

## Ships

| Ship | Hull id | Class | Designation | Art |
|---|---|---|---|---|
| Stigmata | `catchrelease_harpoon_ship` | Destroyer | Harpoon Tug | `graphics/catchrelease/ships/harpoon_boat.png`; harpoon weapon `graphics/catchrelease/weapons/harpoon_harpoon.png` |
| Reliquary | `catchrelease_rod_ship` | Cruiser | LYNE Tender | `graphics/catchrelease/ships/done_boat.png` |
| Monstrance | `catchrelease_lamp_ship` | Cruiser | Breach Trawler | `graphics/catchrelease/ships/lightbulb.png` with `lightbulb_glow.png`; Breach Light weapon `graphics/catchrelease/weapons/spotlight.png` with `spotlight_glow.png` |

All three are midline, with their stats in `ship_data.csv`. The Stigmata has its Haul Drive, the Reliquary its Salvage Launch and the Monstrance its Breach Lights.

## Stigmata: harpoon tug

A fast destroyer with classic midline stats, a 180° omni shield (it hauls with its stern to the catch, so the shield must swing round), one modular launch bay, three small ballistic turrets and a built-in medium mount for the harpoon (`WS0001`: angle −59.5, arc 190). The mount's default angle lets the rope run past the hull while the tug burns straight away from its target. No `CIVILIAN` hint (removed 2026-12-16), for the reason given under the [Monstrance](#monstrance-breach-trawler).

### Tug hullmod

Built in as the Tug Drive Field (`catchrelease_tug_field`), placeholder icon (vanilla Augmented Drive Field).

- +1 maximum burn for the fleet per tug; several tugs stack.
- Campaign acceleration +20% for the first tug, each further tug adding half the previous one's bonus (+20%, +10%, +5%, …).
- No drawback.
- Inactive while the fleet's Sustained Burn is on. The point is to make a fleet that does not sustain-burn better at catching things.

Vanilla reference: the Ox tug's burn comes from the hidden Drive Field Stabilizer (+1 fleet burn and +200 sensor profile, `api/impl/hullmods/DriveFieldStabilizer.java:10-16`). Augmented Drive Field is a different hullmod (+2 to the ship's own burn). No vanilla hullmod changes campaign acceleration.

Implementation route: `HullModFleetEffect.onFleetSync(fleet)` writes `getFleetwideMaxBurnMod().modifyFlat` and `getAccelerationMult().modifyMult` under one key, or removes both. Those fleet stats take effect in the same frame (`obf/campaign/fleet/FleetData.java:798-823`, `CampaignFleet.java:794-795`). A ship-stat bonus would only reach the fleet at the next fleet sync, so it could not follow Sustained Burn. A campaign listener reapplies the player's bonus when Sustained Burn is toggled (`reportPlayerActivatedAbility`/`reportPlayerDeactivatedAbility`), so nothing runs every frame. Sustained Burn: `fleet.getAbility(Abilities.SUSTAINED_BURN)`, `isActive()`.

### Harpoon

A built-in weapon on `WS0001` with regenerating charges (`ammo`, `ammo/sec`, `reload size` in `weapon_data.csv`). Prefix its ids: vanilla already uses `harpoon` for a missile. The projectile sprite is still to come; until then it uses `graphics/catchrelease/weapons/harpoon_projectile.png`, a renamed copy of the vanilla Harpoon missile's sprite.

- **Damage:** it does real damage to enemies, as a harpoon should, and none to friendly ships, so a tug can drag a friend out of trouble. Non-zero damage also matters technically: `OnHitEffectPlugin` reports `shieldHit` only when shield damage was dealt (`obf/combat/entities/BallisticProjectile.java:255-257`).
- **Hits:** a shield hit glances off; only a hull or armour hit attaches. A deflected harpoon is a new projectile spawned at the hit point (`engine.spawnProjectile`); vanilla has no ricochet.
- **Targets:** anything with a hull: enemies, friendly ships and wrecks.
- **While attached:** the rope keeps its length. When taut it pulls both ships along the rope, split by mass, so lighter hulls are dragged more easily. Mass is a plain field (`CombatEntityAPI.getMass/setMass`), not a stat. LazyLib `CombatUtils.applyForce` does not scale by frame time. A ship above its top speed brakes on its own unless it is accelerating, decelerating or strafing (`obf/combat/entities/Ship.java:2031-2039`), and those commands clamp to top speed too (`obf/combat/entities/ship/null.java:740-815`); `blockCommandForOneFrame` cannot stop the brake. So a dragged ship needs a temporary top-speed allowance. The rope can go slack; slack must never pull.
- **Release:** firing again releases the current rope without launching another harpoon or spending a charge. The rope also breaks when its duration runs out and when the target is destroyed or removed. It does not break when it crosses the tug's own hull: that rule was tried and removed as unintuitive.
- **Turret return:** after firing or release the mount turns back fast but smoothly, never snapping.
- **Rope look:** about 2 px wide, a beige-white centre with brown edges, using half-pixel widths where that helps. Drawn as a feathered quad strip from a `CombatLayeredRenderingPlugin`, with its entity kept at the rope's midpoint and a render radius covering the rope (vanilla `NeuralTransferVisual` draws between two ships this way). The campaign harpoon's curve, spring slack and wobble maths in `HarpoonEntityPlugin` are portable; its classes are not.
- **Connection:** the line flies out at low alpha and "materialises" when the harpoon bites, possibly with EMP arcs racing along it.

### Drive system

Replaces the placeholder system. It uses the tug drive's field: while active it raises the tug's mass (restored when it ends), acceleration, turn acceleration and turn rate, so a hooked target can be hauled. Visuals: longer engine plumes (`ShipEngineControllerAPI.extendFlame`, `fadeToOtherColor`) spewing dirty black smoke, drawn below the ships (a MagicLib trail ribbon per nozzle plus the engines' own smoke contrail, darkened). Charges and regeneration come from the system's `max uses` and `regen` (charges per second).

### AI

- **Harpoon targets:** the Stigmata is a support ship with point defence only; the harpoon drags ships into the guns of friendly ships. Fire freely when friendly firepower is near the tug, and prefer exposed targets (shields down or flanked), fleeing or disabled ones, damaged ones and light ones. Never fire into a facing shield.
- **Rescue:** a friendly ship in a pinch (swarmed, or outweighed while overloaded, high on flux or badly damaged) is worth hooking when the pull toward the tug takes it away from the enemies; drag it back to friendly lines and let go once it is there or safe.
- **Scope:** the mod's AI only decides when to fire the harpoon, tows while a line is out, decides when to let go, and runs for a few seconds after letting go of a tow because it is swarmed. Positioning, target choice and shields stay with the default ship AI.
- **Towing:** no vanilla AI tows. Keep the default ship AI and override its movement afterwards from an `AdvanceableListener` on the ship (give the wanted commands, block the rest with `blockCommandForOneFrame`), as Knights of Ludd does. Drag the catch toward friendly ships and away from enemies, swinging round it when it lies between the tug and its friends, and hold it once it is within friendly guns. A later version could make a quick firepower estimate of the surroundings and drag the target into friendly firing arcs.
- **Drive system:** fire it when the rope is taut and the target resists, or to escape.
- References: Ed Shipyards (https://bitbucket.org/NickWWest/edshipyard/src/develop/) and Knights of Ludd (https://github.com/Dal-041/Knights_of_Ludd) have some of the best combat code to learn from.

## Reliquary: LYNE Tender

A classic midline carrier cruiser: slow and cumbersome, with high crew capacity. It is parasitic: one built-in wing of LYNE drones and no modular bays, so every other fighter it fields is one it salvaged. The hull has one fighter bay. Bay *i* launches from the *i*-th launch-bay slot in the `.ship` file (`obf/loading/specs/_.java:107-133`), so the LYNE wing launches from `LB 1`; `LB 2` and `LB 3` get bays only when the stored wings add bays (stage 6). Towed wrecks land at `LB 1`'s six points.

### LYNE drones

- Five per wing, unarmed, nimble, low hull, very fast, with a very short replacement time. They need to be fast enough to reach wrecks before they fade.
- Sprite: `graphics/catchrelease/ships/lyne_drone.png`, a copy of the vanilla drone art the campaign uses (`munitions_drone.png`), for now.
- Low target priority. A drone counts for 10% of a normal threat (`obf/combat/ai/OO0O.java:2981-2983`); whether autofire also ignores drones is untested.
- Custom fighter AI, chosen by a hull tag in `ModPlugin.pickShipAI`, which also covers bay-launched fighters.

### Wreck salvage

1. A drone picks an unclaimed eligible fighter wreck, attaches to it (one wreck per drone) and tows it back to the area of bay 1.
2. At the bay, drone and wreck shrink to look as if they land (`ShipAPI.beginLandingAnimation` shrinks and fades a ship; on a wreck it is untested). The bay shows the vanilla hit-particle work effect.
3. The recovered fighter goes into the ship's store.

Engine limits:

- **Wreck chance.** A dying fighter leaves a wreck only 50% of the time (`Ship.java:4821-4828`). `setHulkChanceOverride` raises it; use an adjustable setting, default 75%, for enemy fighters while a Reliquary is deployed.
- **Wreck lifetime.** Every fighter wreck fades about 10.5 seconds after it appears (`Ship.java:215-216`, `1962-1972`), whatever `setAlphaMult` says. While a Reliquary is deployed, a combat script extends every eligible fighter wreck to 30 seconds with the same once-a-second top-up of `timeBeforeFade`, so the drones have time to reach them.
- **Damage overlay.** The towed wreck should keep its damage decals. Keeping the real wreck does that; a drawn copy would lose them. Keeping it means topping up its private `timeBeforeFade` by reflection once a second (the class and field names are stable; the countdown starts at 10 seconds, so a one-second interval never lets it run out) and setting its collision class to `NONE` while it is towed.
- **Blacklist.**
  - Skip anything that is not a fighter, station or armour modules, drones and shuttle pods.
  - Skip hulls tagged `threat`, `swarm_fighter`, `fragment`, `dweller` or `monster`. Threat swarms and Dweller ships never leave wrecks anyway.
  - Omega "Aspect" fighters have no hull tag. Their wings are tagged `restricted` and `independent_of_carrier`, so exclude by wing tags as well.

### Recovered fighters

- **Store size:** a Reliquary holds at most 10 recovered fighters, counting those still being restored. The limit is a setting (LunaLib, Ruptures & Exploration or a new combat section). While the store is full, the drones ignore wrecks.
- **Restoration:** a recovered fighter is restored like a normal replacement (its wing's refit time and the ship's refit modifiers, with the usual CR rules), then waits in the store.
- **Launch system:** launches every stored fighter at the target for an attack run. Fighters of one type form wings up to their wing size, and never more instances than were recovered: one recovered Broadsword launches as one, two as two.
- **After launch:** they behave like normal fighters, return and land. A destroyed one is gone and leaves no wreck (`setHulkChanceOverride(0)` on every fighter the Reliquary launches), so no fighter is salvaged twice.
- **Bays must not rebuild them.** A bay builds whatever wing asks it for a replacement, using the requesting wing's variant and its own refit time (`obf/combat/entities/ship/A/C.java:161, 362`), and any wing with a source bay asks when it is under strength (`obf/combat/ai/M.java:260-272`). A recovered wing with a Reliquary bay as its source would be rebuilt endlessly. So the system spawns them itself and gives them a source ship but no source bay:
  - spawn with `CombatFleetManagerAPI.spawnShipOrWing` (only ids ending in `_wing` are treated as wings; other ids go through `createFleetMember(FIGHTER_WING, …)` and `spawnFleetMember`);
  - set the Reliquary as source ship (`setSourceShip`, never `setSourceBay`);
  - remove surplus members (`removeMember` plus `removeEntity`);
  - give each fighter what a bay would: the ship's CR through the CR plugin and its hullmods' `applyEffectsToFighterSpawnedByShip`;
  - `removeDeployed(wing, false)`, so the wing costs no deployment points and is cleaned up, as vanilla `SwarmLauncherEffect.java:152-178` does (which moves its members into another wing rather than trimming or setting CR).
  - Without a bay, vanilla never brings them home, so the mod lands them itself and counts landed fighters back into the store.
- **Status display:** the store shows on the combat screen where terrain effects live. `engine.maintainStatusForPlayerShip` gives one line per entry. A richer display can be drawn in `renderInUICoords`, or MagicLib's `MagicSubsystem` can host the launch ability with its own HUD bars and AI hook (`shouldActivateAI`).
- **Refit display:** while the refit screen is open, each Reliquary with stored fighters shows them as filled, locked built-in bays. The swap exists only while the refit is open, so saves, D-mod changes and carrier skill counts never see it. Engine facts below are from the 0.98a-RC8 refit, variant and hull-spec code (`obf/coreui/refit/`, `obf/loading/specs/`).
  - **Why a hull spec copy:** a fighter bay is locked only when the hull spec says it is built-in (`isBuiltInWing`). No variant flag is consulted. A copy of the spec with the stored wings appended to its built-in list shows them filled, locked and free of OP. Being built-in also keeps them out of the loot, scuttle and sell paths, which only take non-built-in wings.
  - **Making the copy:** the API has no clone, but the concrete spec class has a public `clone()` that copies the built-in wing list. Call it through `MethodHandles` (mods may not use `java.lang.reflect`) and set it with `ShipVariantAPI.setHullSpecAPI`. The variant must belong to this ship alone, since the refit reloads a stock variant from the registry. Clone it, set its source to `REFIT` and call `member.setVariant(v, false, true)`, as vanilla `PKDefenderPluginImpl` does.
  - **Open:** `CoreUITabListener.reportAboutToOpenCoreTab(REFIT, …)` builds the copy from the current store, with the LYNE wings first, then the stored wings (`setHullSpecAPI` re-adds built-in wings itself, so `refreshBuiltInWings()` is not needed), and the built-in Reliquary hullmod adds one bay per stored wing while the swap is active, for stats built without an entity. The callback fires after the refit already shows a clone of the first ship's variant (`obf/ui/newui/L.java:337-339`), so the displayed variant is swapped too and the refit panel resynced, as LunaLib's `refreshVariant` does. Leaving the display unswapped is not an option: a field-refit save compares wings by reference and charges CR for each one the saved variant lacks (`obf/loading/specs/HullVariantSpec.java:1594-1612`).
  - **Close:** no callback reports the refit closing. A script added on open checks each frame whether the refit is still the current tab (`CampaignUIAPI.getCurrentCoreTab`) and removes itself on revert, so this polling exists only while the swap does. On close it reverts whatever variant the member holds at that moment: the refit's undo history clones variants that share the copy. It restores the normal spec and removes the stored wing ids from the variant's wing list.
  - **Restore guard:** restoring a hull (removing D-mods) happens inside the refit and calls `setHullSpecAPI` with the normal spec. The same script re-applies the copy whenever the variant's spec is no longer the copy. Otherwise the extra bays would become modular and a stored fighter could be stripped into a free LPC.
  - **Combat:** the hullmod adds the extra bays only outside combat. Bays are created from the variant's wings at ship creation, after `applyEffectsBeforeShipCreation` has run with `stats.getEntity()` set (`Ship.java:841-850`, `obf/loading/specs/_.java:107-133`). So the stored wings never get bays, and only the launch system spawns them.
  - **Safety net:** on game load and when the ship leaves the fleet, strip any stored wing ids left in the variant.
  - **Refitting is otherwise unaffected:** weapons, hullmods, S-mods and OP are identical on the copy. Autofit fills only modular bays. Saving a variant skips built-in wings. The stats panel shows the extra bays while the refit is open.
  - **Fallback:** the built-in hullmod's tooltip (`HullModEffect.addPostDescriptionSection`, with the refit `ShipAPI` and its `getFleetMemberId()`) also lists the store, with sprites, counts and restoration progress. It is the fallback whenever the swap is not in place.
  - **Rejected:** drawing on the refit screen has no API hook. A PatchLib redirect of `isBuiltInWing` would need many fragile call-site patches.
- **Discarding stored fighters:** the player removes fighters they do not want through a LunaLib refit button on each Reliquary. LunaLib 2.0.1 (`lib/Lazylib_lunalib.zip`) has `lunalib.lunaRefit.BaseRefitButton`, registered with `LunaRefitManager.addRefitButton`. Its `shouldShow(member, variant, market)` limits it to Reliquaries, and `hasPanel`/`initPanel(CustomPanelAPI, …)` opens a custom panel listing the store with a discard control per fighter. After a change, `refreshVariant()` updates the ship, so the refit swap is rebuilt from the new store. A discarded fighter is gone; it gives no LPC. The panel is player-facing UI, so `UI.md` and the text route apply. The button's `advance` runs only while Luna's options list is open, and `onPanelClose` does not run when the refit closes with the panel open, so neither can replace the polling script (LunaLib 2.0.1 `RefitButtonAdder.kt`).
- **Persistence:** the store carries over between battles, kept per ship. Variant ids are shared by every ship of a stock variant, so key it by fleet member id. Purge it when the ship leaves the player's fleet, for example into storage.
- **AI:** fire when enough fighters are stored and a target in range is worth it.

## Monstrance: Breach Trawler

An escort cruiser for the battle line. Two Breach Lights are built into the hull, on the round housings either side of the reactor bulb, one covering each side from 15° to 143° off the bow. A light held on one spot opens a breach there, and the motes that surface in it strip shields and phase cloaks and clear fighters and missiles. The ship system turns the lights on.

- **Stats:** a sturdy, slow cruiser with a wide front shield, 3 small ballistic mounts and one modular bay. Dissipation stays above 5% of flux capacity so the lights can run while the guns fire. No `CIVILIAN` hint: the admiral AI keeps civilian hulls out of the fight (`obf/combat/ai/admiral/G.java`, 0.98.5a-RC4).
- **Standard variant:** 3 light dual machine guns and a Xyphos wing for point defence.
- **System:** a toggle. It charges up over 1.5 s, builds hard flux at 5% of the ship's flux capacity per second while on, takes 1 s to shut down and has a 4 s cooldown. While it runs, the reactor glow sprite shows over the hull, flickering in during the charge-up, and the hull jitters, hard through the charge-up and slightly once lit. The lights come on with the campaign beam's flash when the charge-up ends, and each lamp's lens glow lights with them. Sounds as in the campaign: each light plays the beam toggle sound, and the player's own ship the ability's on and off sounds.
- **Lights:** each light throws the campaign's fan beam: its fill, light and distortion lenses, drawn under the ships, brighter at rest than in the campaign, with a GraphicsLib light on hulls in the beam. The lights never overlap the hull (Philipp, 2026-12-12): each covers 15° to 143° off the bow on its side, so the two never meet and a strip about 100 wide straight ahead stays unlit.
- **Aim:** a light turns toward the cursor on the player's ship, and toward the ship's target, or else the enemy ship nearest its beam, under AI. A point just outside a light's arc pulls it to the arc's edge, so both lights bracket a target dead ahead. With nothing to aim at it sweeps its arc with the campaign's sine wobble.
- **Breach:** a light held on one spot opens a breach there over 1.5 s, 160 in radius and 280 to 800 out. The breach follows the aim point slowly (60/s), so a slow ship stays in it and a fast one leaves; when the aim point leaves it, it closes and opens again at the new spot. Chosen as option A of the 2026-12-12 rework; the other options (a school that swims up the beam, a shutter that sends every mote at the nearest enemy, a legendary that surfaces after a long hold) were not built.
- **Motes:** an open breach surfaces a mote about twice a second inside it, up to 10 per ship. A sweeping light surfaces about one a second at a random point in its cone, up to 4 per ship; a held light whose breach is not open yet surfaces none. A mote takes 0.4 s to surface, during which nothing touches it, lives 6 s, drifts slowly and is drawn like a campaign mote in a `FishRarity` colour and size with a short tail, never quest gold. They only affect the other side:
  - an enemy ship it touches, or surfaces inside, drops its shield or phase cloak and cannot raise it for 1 s, with a jitter, arcs and a sound on the ship;
  - an enemy fighter it touches is destroyed;
  - an enemy missile that reaches it is destroyed with it.
- **AI avoidance and counterplay:** motes are mine-flagged missiles, so ship AI steers around them and point defence can shoot them.
- **System AI:** turns the lights on with an enemy in reach and flux below 60%, and off above 85% flux or after 3 s with no enemy near.
- **Dropped:** the earlier idea of debuffing ships inside the light (flux build-up, vent rate, CR loss, malfunctions); the motes are the only effect.

## Dependencies

- `lib/MagicLib.zip` is MagicLib 1.5.6 (for 0.98a-RC7), which has `MagicSubsystem`. `mod_info.json` pins no MagicLib version; pin one if the mod comes to depend on `MagicSubsystem`.
- No part of this design needs PatchLib.

## Open questions

- Does `beginLandingAnimation` work on a wreck, and does the reflection reset of `timeBeforeFade` hold up in play?
- Does autofire ignore drones?
- Harpoon: rope length, duration, charge count, break-on-own-hull or not, and how mass ratios map to pull strength.
- Does the harpoon fire as a plain weapon, or through a `MagicSubsystem` with charges, a key binding and an AI hook?
- Do spawned recovered wings count toward deployment points?
- Do point defence weapons shoot at mine-flagged motes, and does the fan's resting brightness read over combat backgrounds?
- Not seen in game yet: the aimed lights and breach, the GraphicsLib hull light, the bulb glow, and whether a breach held on a slow ship (shield down for as long as the flux lasts) is too strong at 10 DP. Ship AI picks its facing from weapon arcs and ignores the decorative lights, so an AI Monstrance brackets a target ahead instead of turning a side to it.
- Refit swap: does the spec `clone()` work through `MethodHandles` at runtime, does `reportAboutToOpenCoreTab` fire when the core UI opens straight into the refit (if not, the close script also has to notice the refit opening), and do fighter wings change the crew figures shown while the swap is active?

## Implementation plan

### How the work is delivered

- One stage is one pull request, with one commit per numbered step, as in [FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md). Each stage ends with the compile gate, the checks below, the docs and the changelog.
- Every step that changes what the player sees in combat ends with an in-game test by the author. The PR lists what to try.
- Steps marked **spike** prove an untested engine assumption first, in a throwaway branch or behind a dev flag. If it fails, the step falls back as described, and this document is updated before the stage goes on.
- Player-facing text (descriptions, tooltips, settings, HUD labels) goes through [DIALOGUE.md](DIALOGUE.md); panels, renderers and HUD work through [UI.md](UI.md). UI design research goes to a Fable subagent (see `CLAUDE.md`); the main session writes the code.
- Ids use the `catchrelease_` prefix. Vanilla already owns `harpoon`.
- Combat code goes under `jars/src/catchrelease/combat/`, one package per ship: `tug`, `salvage` (Reliquary) and later `lights`. Shared helpers go in `combat/` itself. Each owner gets an `ARCHITECTURE.md` row when it lands.
- Checks go under `jars/src/catchrelease/tools/`, headless, in the style of the existing `*Checks` classes. Check the maths and rules, not restated code: rope constraint, acceleration falloff, store cap and wing grouping, blacklist, and refit-swap revert.

### Data files this introduces

| File | Contents |
|---|---|
| `data/hullmods/hull_mods.csv` | tug hullmod, Reliquary salvage hullmod |
| `data/weapons/weapon_data.csv`, `data/weapons/catchrelease_harpoon.wpn`, `data/weapons/proj/catchrelease_harpoon_shot.proj` | harpoon weapon and projectile |
| `data/shipsystems/ship_systems.csv`, `data/shipsystems/catchrelease_tug_drive.system`, `catchrelease_salvage_launch.system` | Stigmata drive, Reliquary launch |
| `data/hulls/wing_data.csv`, `data/hulls/catchrelease_lyne_drone.ship`, a `ship_data.csv` row, `data/variants/fighters/catchrelease_lyne_drone_wing.variant` | LYNE drone wing |
| `data/weapons/catchrelease_breach_light.wpn`, `catchrelease_breach_mote.wpn`, `proj/catchrelease_breach_mote.proj`, `data/shipsystems/catchrelease_breach_lights.system` | Monstrance lights, motes and system |
| `data/hulls/catchrelease_harpoon_ship.ship`, `catchrelease_rod_ship.ship` | `builtInWeapons`, `builtInMods`, `builtInWings`; these are the author's files, edited only for those keys |
| `data/strings/descriptions.csv`, `data/config/settings.json`, `sounds.json`, `LunaSettings.csv` | descriptions, sprites, sounds, settings |

### Stage 0: data and dependencies

- [x] 0.1 New designations: LYNE Tender, Breach Trawler.
- [x] 0.2 Stigmata and Reliquary stats in `ship_data.csv`; placeholder systems.
- [x] 0.3 Update `lib/MagicLib.zip`.
- [x] 0.4 Placeholder harpoon projectile sprite: `graphics/catchrelease/weapons/harpoon_projectile.png` (12×20, the author's sprite; it began as a copy of the vanilla Harpoon missile's). `TetherRenderer` reads the head's length from the sprite's height, and the `.proj` `length` matches it.

### Stage 1: tug hullmod

- [x] 1.1 `combat/tug/TugDriveHullmod` (Tug Drive Field, `catchrelease_tug_field`): a `BaseHullMod` that also implements `HullModFleetEffect`, built into the Stigmata. Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug).
  - On fleet sync, and for the player when Sustained Burn is toggled:
    - count the non-mothballed tugs: +1 burn per tug through `getFleetwideMaxBurnMod().modifyFlat`;
    - acceleration through `getAccelerationMult().modifyMult` with 20% × (1 + ½ + ¼ …);
    - remove both under the same key while `Abilities.SUSTAINED_BURN` is active.
  - The tooltip states the numbers and the Sustained Burn rule.
  - Check: the falloff sum for 1–5 tugs, and that the bonus is gone with Sustained Burn on.
  - Done when: a fleet with tugs gains burn and acceleration, and loses them the moment Sustained Burn starts.

### Stage 2: harpoon

- [x] 2.1 Weapon data. Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug).
  - `catchrelease_harpoon`: built-in MEDIUM ballistic-styled weapon on `WS0001`, real kinetic damage, `ammo`, `ammo/sec`, `reload size`.
  - The projectile uses the placeholder sprite.
  - The turret's return to its default angle is fast but smooth: a turn rate high enough to feel quick, no snap.
  - Done when: the Stigmata fires harpoons from its built-in mount in the simulator.
- [x] 2.2 Hit rule: `combat/tug/HarpoonOnHit` (`OnHitEffectPlugin`). Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug). The `onFire` hook is the weapon's `everyFrameEffect` (`HarpoonWeaponEffect`); `onFireEffect` is a `.proj` key.
  - A shield hit (`shieldHit`, reliable because the shot does damage) spawns a deflected copy.
  - A hull or armour hit on any ship or wreck creates a `Tether`: target, attachment point in the target's local frame, rope length = distance at impact.
  - Firing again releases the current tether.
- [x] 2.3 Tether physics: `combat/tug/Tether`, advanced by one `EveryFrameCombatPlugin` that owns every live tether. Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug). Duration 20 s.
  - **Pull:** when taut, remove the outward velocity along the rope and add an impulse split by mass, so the lighter ship moves more. Slack never pulls.
  - **Top speed:** a temporary max-speed allowance on a dragged target so its auto-brake does not fight the rope.
  - **Breaks** on:
    - duration;
    - target destroyed or removed.
  - Check: the constraint maths, i.e. mass split, slack, and no pull while slack.
  - Done when: the tug can hook and drag a frigate, struggles with a cruiser, and the rope behaves when slack.
- [x] 2.4 Rope rendering: `combat/tug/TetherRenderer`, a `BaseCombatLayeredRenderingPlugin` per tether, its entity kept at the rope's midpoint with a render radius covering the rope.
  - **Look:** about 2 px wide, beige-white centre, brown edges, as a feathered quad strip along the campaign rope's curve and slack maths, ported from `HarpoonEntityPlugin`. In flight it behaves like the campaign line, with no sideways bow. Once the harpoon bites it is a simulated rope: straight when taut, and when slack it keeps its momentum and folds and loops, as a loose line in space does.
  - **Flight and bite:** low alpha in flight, then it "materialises" on the bite, with EMP arcs racing along the rope.
  - Done when: the rope reads clearly at all zooms and looks right slack and taut.
  - Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug) and [UI.md](UI.md#drawing-gotchas). The renderer also draws the harpoon head, since a bullet sprite is always additive.
- [x] 2.5 Turret return polish and any feel tuning found in 2.3–2.4. The return is implemented ([ARCHITECTURE.md](ARCHITECTURE.md#combattug)); feel tuning waits for the author's in-game test.

### Stage 3: drive system

- [x] 3.1 `catchrelease_tug_drive` (Haul Drive) with `combat/tug/TugDriveStats` (`BaseShipSystemScript`). Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug).
  - **Stats while active:** raised mass (`setMass`, restored in `unapply`), acceleration, turn acceleration and turn rate.
  - **Visuals:** `extendFlame` and `fadeToOtherColor` on the engines; a soot ribbon per nozzle below the ships (`MagicTrailPlugin`, `base_trail_heavySmoke`) and the engines' smoke contrail darkened.
  - **Uses:** charges through `max uses`/`regen`.
  - It replaces `maneuveringjets` in `ship_data.csv`.
  - Done when: a hooked cruiser can be hauled with the drive on, and the smoke and plumes look right.

### Stage 4: Stigmata AI

- [x] 4.1 Harpoon targeting: a weapon autofire AI from `ModPlugin.pickWeaponAutofireAI`. Implemented with `TugPilot`; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug). The ship AI can fire any group by hand, past the autofire plugin, so `TugPilot` holds the harpoon with `setForceNoFireOneFrame` unless the plugin wants to fire. The AI lets go of a useless line without firing, rather than spending a charge.
  - Prefer vulnerable targets (exposed hull, shields down or flanked) that friendly ships are not already hammering, or that are fleeing.
  - Fire again to release when the tether is no longer useful.
- [x] 4.2 Towing movement: while a tether is live, `TugPilot` (an `AdvanceableListener`, which runs after the ship AI and before commands are processed) overrides movement with `giveCommand` and `blockCommandForOneFrame`. A wrapper around the default AI is not possible: `BasicShipAI.advance` throws when the ship's AI is not itself, and about 36 engine checks test for `BasicShipAI` itself.
  - v1 drags the target toward friendly ships and away from the strongest enemy group.
  - Study Ed Shipyards and Knights of Ludd for movement-override patterns first.
  - Implemented in `TugPilot`; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug). Knights of Ludd's pattern: give the wanted movement commands and block the rest from an `AdvanceableListener`.
- [x] 4.3 `ShipSystemAIScript` for the drive: use it when the rope is taut and the target resists, or to escape. Implemented as `TugDriveAI`; see [ARCHITECTURE.md](ARCHITECTURE.md#combattug).
- Done when: an AI Stigmata in the simulator hooks sensible targets and drags them somewhere useful.

### Stage 5: LYNE wing

- [x] 5.1 Data. Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage). The sprite is `graphics/catchrelease/ships/lyne_drone.png` (32×30), a copy of the drone art.
  - LYNE drone fighter hull: unarmed, fast, nimble, low hull, `munitions_drone.png`.
  - Its variant and a `wing_data.csv` row: 5 drones, very short refit.
  - One `builtInWings` entry on the Reliquary.
- [ ] 5.2 **Spike**, all three in the simulator:
  - `ShipAPI.setHulkChanceOverride` on enemy fighters;
  - topping up `timeBeforeFade` by reflection (`ReflectionUtils`) once a second;
  - `beginLandingAnimation` on a wreck.

  Fallbacks: if the timer cannot be held, the drone carries a drawn copy (losing the damage overlay); if the landing shrink fails on a wreck, fade it out with the drone.

  Built straight into 5.3 and 5.4, since no simulator is available to the agent; the author confirms all three in game. Safeguards in place: a missing fade field is logged once and wrecks fade normally; a towed wreck that still collides is logged; a wreck that does not shrink is still removed when the drone lands. Also to confirm: whether `setCollisionClass(NONE)` holds on wrecks whose engines are disabled, since such a fighter reports `SHIP` whatever is set.
- [x] 5.3 `combat/salvage/WreckTracker`: an `EveryFrameCombatPlugin` active only while a Reliquary is deployed. Implemented with the Reliquary's built-in Salvage Bays hullmod; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage). The wreck chance is set from a `HullDamageAboutToBeTakenListener` just before a fighter is hit, rather than by scanning ships.
  - Sets the wreck chance (setting, default 75%) on eligible enemy fighters.
  - Keeps their wrecks for 30 seconds.
  - Hands out claims, one wreck per drone.
  - Applies the blacklist: non-fighters, station modules, drones, shuttle pods; hull tags `threat`, `swarm_fighter`, `fragment`, `dweller`, `monster`; wing tags `restricted`, `independent_of_carrier`.
  - Check: the blacklist rules.
- [x] 5.4 `combat/salvage/LyneDroneAI` (`ShipAIPlugin`), picked in `ModPlugin.pickShipAI` by a hull tag. Implemented; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage). The store-full rule waits for the store in 6.1.
  - Cycle: claim → fly → attach → tow (wreck collision class `NONE`) → reach `LB 1` → landing shrink, with hit particles at the bay.
  - Drones ignore wrecks while the store is full.
- Done when: the drones visibly salvage fighter wrecks in a simulator fight.

### Stage 6: recovered fighters

- [x] 6.1 `combat/salvage/FighterStore`, saved per fleet member id, on the sector's persistent data. Implemented with `TenderBays`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage). Restoration runs in combat only and keeps partial progress; fighters still out when a battle ends count as returned; the simulator works on a copy.
  - Wing id, count and restoration progress per entry.
  - Cap 10 (setting), counting fighters still restoring.
  - Restoration at the wing's refit time with the ship's refit modifiers.
  - Purged when the member leaves the player's fleet: a fleet callback, as `FishingShips` uses.
  - Check: cap, restoration and grouping into wings no larger than the wing size.
- [x] 6.2 Launch system: `catchrelease_salvage_launch` with `combat/salvage/SalvageLaunchStats`. It replaces `targetingfeed`. Implemented with `RecoveredWings`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage).
  - Spawns every restored fighter with `spawnShipOrWing`, groups them into wings, removes surplus members, sets the source ship (no source bay) and CR, and calls `removeDeployed` on the spawned wing.
  - Every launched fighter gets `setHulkChanceOverride(0)`.
  - Landed fighters go back into the store; destroyed ones are gone.
- [x] 6.3 `ShipSystemAIScript` for the launch: fire when enough fighters are restored and a target in range is worth it. Implemented as `SalvageLaunchAI`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage).
- [x] 6.4 Combat status display: one `maintainStatusForPlayerShip` line per stored type, or a richer `renderInUICoords` panel. Fable research first. Implemented with status lines in `SalvageBaysHullmod`; see [UI.md](UI.md#drawing-gotchas). MagicLib's `MagicSubsystem` HUD was not used: it would replace the vanilla ship system.
- [x] 6.5 Refit display, in this order (implemented as `RefitStoreView`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage)). The spike in item 1 could not be run here; the author confirms the swap in game. A failed spec copy leaves the tooltip as the only display, and a failed display refresh reverts the swap:
  1. **Spike** the spec `clone()` through `MethodHandles` and whether `reportAboutToOpenCoreTab` fires when the core UI opens straight into the refit.
  2. `combat/salvage/RefitStoreView`:
     - takes the variant for this member alone;
     - swaps in the spec copy on open;
     - extra bays from the salvage hullmod only outside combat;
     - reverts on close;
     - the restore guard;
     - strips stray wings on load and on leaving the fleet.
  3. Check: revert leaves no stored wing ids in the variant.
- [x] 6.6 Salvage hullmod tooltip listing the store, the fallback display. Implemented in `SalvageBaysHullmod`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage).
- [x] 6.7 LunaLib refit button and panel to discard stored fighters (`BaseRefitButton`). Afterwards, `refreshVariant()`. Implemented as `FighterStoreRefitButton`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatsalvage). After a discard `RefitStoreView.rebuild` runs Luna's `refreshVariant` sequence itself, since it also has to put the new spec on the shown variant first.
- [x] 6.8 Early Reliquary skin: since removed.
- Done when: fighters are salvaged in one battle, show in the refit, can be discarded, launch in the next battle and return.

### Stage 7: Monstrance

- [x] 7.1 Hull art and data, escort cruiser stats and one modular bay.
- [x] 7.2 Light projectors and the light system: cone rendering ported from the campaign renderers, motes as mine-flagged missiles, and system AI. Implemented in `combat/lights`; see [ARCHITECTURE.md](ARCHITECTURE.md#combatlights).
- [x] 7.3 Aimed lights and the held breach (rework option A), with the brighter fan, hull light, bulb glow, larger motes and the shield break cue.
