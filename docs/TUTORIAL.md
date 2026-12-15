# Tutorial flow

**Status: approved design, implemented. All stages of the [plan](#implementation-plan) are merged; the live test in game is still open.** No open questions remain. This document records the author's decisions for the reordered tutorial, the gates each step opens, the tutorial shop, the changed first chain quest and the skip, plus the open questions and the work each part needs. Read it before revising the tutorial lessons, their gates or the skip.

It does not govern lore, prose, conversation structure or Java UI contracts. [LORE.md](LORE.md) remains the authority on facts, knowledge limits and voice, [DIALOGUE.md](DIALOGUE.md) owns the text workflow, [RULES_WRITING.md](RULES_WRITING.md) owns conversation structure and [UI.md](UI.md) owns panel contracts. Text described here is a brief, not approved dialogue. Until a stage of the [plan](#implementation-plan) is merged, [ARCHITECTURE.md](ARCHITECTURE.md) and [FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md) describe the game as built; move implemented technical detail there and tick the plan here.

## Framing

- The tutorial walks the player through the mod's features in the order they are needed, and puts the Outfitter in front of the player early, because upgrades are how the frustrating parts get easier.
- Eight steps. Steps 1 to 4 are the basic tutorial and replace today's four lessons. Steps 5 to 8 are the [Fisherman chain](FISHERMAN_CHAIN.md) (T1 to T4); only T1 changes.
- Each step teaches one thing:
  - Step 1: LYNE drones land a catch from a rupture.
  - Step 2: Breach Lights and the Harpoon land a catch in open space.
  - Step 3: the Outfitter improves the gear, and fish pay for it.
  - Step 4: range data and the fishing planner find a named pattern.
  - Step 5 (T1): lamp catches pay better, and a module can be bought with your own fish.
  - Step 6 (T2): fleets have work, and epics are hunted.
  - Step 7 (T3): equipment wins hunts; the Reliquary comes from a bar.
  - Step 8 (T4): rumours lead to the legendaries.
- Today's second lesson (an assigned catch with the ROD at a natural rupture in low-coherence space) is removed. The basic tutorial teaches no coherence (decided 2026-12-14: too much to start); it is taught by an optional errand offered beside T1 ([FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md#side-errand-a-catch-from-thin-fabric)).
- Step 1 uses the player's system (else the nearest lesson system), step 2 the nearest other lesson system (decided 2026-12-13), and step 4's range data stays near the core worlds (`CoreWorlds`), as today.
- The entry points do not change: the wreck, the stranded crewman, the bar spacer, the Fisherman's interception and a direct hail.

## Sequence

1. The player meets a Fisherman, receives the ROD and is sent to the marked rupture (step 1).
2. Hand-in of step 1. The Fisherman takes the catch, hands over the Breach Lights and the Harpoon and sends the player out for step 2.
3. Hand-in of step 2. From here the player cannot leave the conversation: it runs through the whole of step 3 and ends only when the player accepts step 4.
4. Step 4 is fished and handed in. This ends the basic tutorial.
5. T1 is offered in that conversation, as today.

## Gates

| Content | Today | New |
|---|---|---|
| ROD and rupture fishing | Start of lesson 1 | Start of step 1 (unchanged) |
| Breach Lights and Harpoon | After the second hand-in | Start of step 2 |
| Outfitter | After the second hand-in (`FishingIntro.FISH_TWO`), lamp and harpoon shelves after the third (`isShelfOpen`) | The whole shop, every shelf, when step 3 completes. Before that only the [tutorial shop](#step-3-outfitter) inside the step 3 conversation |
| Bar jobs, camp jobs | After the first hand-in (`isOpenForWork`) | When step 3 completes |
| Fleet quests, distress calls | Graduation (`isComplete`) | When step 3 completes |
| Range-data shop, Fisherman's work (chart requests), rumours, Crablobab, legendary spawns and reports, the T1 offer | Graduation | Graduation, now the end of step 4 (unchanged) |
| Legendary rumours | Graduation and one finished chart request (`FishRumors.areLegendaryReportsUnlocked`) | Unchanged. Decided: the chart-request gate stays |
| Selling fish to the Fisherman | After the first hand-in | Not discussed; stays as it is |

"The mod quest content can spawn" after step 3 means the two job rows above. Step 3 runs straight into step 4 inside one conversation, so in play these open the moment the player leaves with step 4 accepted.

## Step 1: drones and the first fish

Today's first lesson, unchanged in content.

- The Fisherman grants the ROD and marks a rupture near himself. Any catch landed by the drones in that system counts.
- The Outfitter and range data are locked.
- At hand-in he takes the catch. The first-catch questions stay.
- The conversation then hands over the Breach Lights and the Harpoon, with the questions that go with them today (the light, the harpoon line, whether it is a weapon), and sends the player to step 2.

## Minigame lesson

Decided 2026-12-13. The first catch of the tutorial teaches the catch minigame, the way the tutorial shop teaches the Outfitter.

- It shows on the first catch after the ROD is granted and before graduation. A skipped tutorial never shows it. A legendary catch never carries it; the next catch does. It counts as seen only when the lesson catch lands.
- The lesson catch cannot be lost: the meter never empties and Escape does nothing.
- Four steps, each a box that pauses the game until its Continue button is pressed. Clicking is the game's own input, so a click elsewhere never moves the tour on.
  1. The catching bar. After Continue only the bar moves; step 2 comes when it has been lifted and released.
  2. The catch. The catch moves, the meter holds; step 3 comes after two seconds with the catch inside the bar.
  3. The catch meter. The meter runs; step 4 comes when it has gained 12 points. Until the tour ends the meter stops at 85%, or at the start value when that is higher, so the catch cannot land mid-lesson.
  4. A chest. The chest the catch rolled, a quest chest if one is due, or else a Common chest is put on the track. Continue ends the tour and the catch plays out normally; a missed chest runs out as usual.
- The step box sits at a fixed place left of the dialog and the step's target glows; nothing is dimmed. A box right of the dialog lists the basics (bar, catch, meter, chest, the movement warning while that setting is on, Escape) from the first frame until the result appears. Its last line is "This first catch cannot get away." Contract in [UI.md](UI.md#minigame-lesson).

## Step 2: lights, harpoon and the second fish

Today's third lesson, moved up.

- One assigned pattern in open space in the nearest other lesson system that has a lights catch, caught under the Breach Lights with the Harpoon. It is never the system of the hand-in (decided 2026-12-13).
- The single-target protection stays, on the third valid catch: after two valid catches of the same rarity that are not the assigned pattern, the next one is (decided 2026-12-13).
- A Fisherman's boat waits in that system, so a captain who meets him there can ask "I just left you in another system." The scene moved here from the removed rupture lesson (decided 2026-12-13).
- At hand-in the Fisherman does **not** take the catch. It pays for the upgrade in step 3.
- The hand-in leads straight into the Outfitter introduction. There is no "I'll look later" and no Leave option, so the player cannot miss the Outfitter.

## Step 3: Outfitter

The player stays in the conversation for all of this step.

**Flow**
1. The Fisherman introduces the Outfitter. The existing optional questions (modules, upgrades, where schematics come from) may stay as questions before the shop opens.
2. The conversation opens the tutorial shop itself. The opening is a step of the conversation, not an option on the Fisherman's menu.
3. The player buys a harpoon charge (first rung of `harpoon_charges`).
4. Closing the shop continues the conversation with step 4's briefing. The player is never returned to the Fisherman's menu in between.

**Tutorial shop**
- It is the normal Outfitter (`FishShopDialog`) in a lesson mode.
- Every entry is shown but unavailable, except the harpoon charge upgrade's first rung.
- That rung costs 0 credits and one specimen of the step 2 pattern: the catch the player just brought. It is free, and it is paid with the player's own fish.
- The Leave button and Escape do nothing until the rung is owned.
- Undo stays available. Undoing the purchase disables Leave and Escape again.
- It opens on the Outfitter's default tab and shelf (Upgrades, Breach Lights), so the player has to navigate to the Harpoon shelf.
- An overlay explains the screen and shows where to click, one step at a time: the shelf, then the row, then the purchase, then Leave. It is the same kind of overlay Industrial Evolution uses to explain its pet screen. Each step moves on when the player has done it.
- Approved look (boards of 2026-12-13): the first three steps dim everything but their target and take no clicks elsewhere; the Leave step only glows, so Undo and the other shelves stay usable. There is no opening "this is the Outfitter" step, since the Fisherman has just introduced it. Unavailable entries are dimmed and selectable, with a grey button and a reason line but no price. No shopping-list stars are shown during the lesson.
- If no matching specimen is aboard when the tutorial shop opens, the rung costs nothing. This can only happen on the [resume path](#behaviour-to-keep-in-mind).

**On completion**
- The entire shop is open from then on: every tab and shelf, including the lamp and harpoon shelves. Schematic requirements for modules and the last two upgrade rungs stay.
- Bar jobs, camp jobs, fleet quests and distress calls may spawn.
- The free Spool Governor schematic that today's Outfitter introduction gives is dropped. The free schematic moves to [step 5](#step-5-t1-the-treasure-rumour).

## Step 4: range data

Today's fourth lesson.

- The briefing follows the shop inside the same conversation. Accepting it is the first point at which the player may leave.
- As today: the Fisherman gives range data for two common patterns near the core, and the player uses the fishing planner on the map to find, catch and return both.
- The catch protection of step 2 covers both patterns: after two valid catches of the same rarity that are neither, the next one is a pattern not yet aboard. Each pattern gets its own count.
- No coherence: neither charted catch has to come from low-coherence space, and the briefing does not mention the coherence view.
- At hand-in, as today: four more range-data entries (two common, one uncommon, one rare), and the basic tutorial is complete (`FishingIntro.isComplete()`).
- Completion opens range-data purchasing, the Fisherman's work, rumours and everything else listed under graduation in [Gates](#gates).

## Step 5 (T1): the treasure rumour

T1 keeps its premise, chest, compass and lost-compass handling ([FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md#t1-the-treasure-rumour)). Its rewards change:

| | Before the reorder | Now |
|---|---|---|
| At the start | Nothing | The Glitter Lens schematic, and range data for a pattern that satisfies the lens's fish payment |
| At the compass hand-in | The schematic, the exact fish for the payment and the lens's credit price | The lens's credit price only (25,000 at the default cost) |

- The lens stays a module. This is the free schematic of the tutorial.
- The player catches the payment fish themselves. The range data replaces the fish so the pattern can be found.
- The lens goes on the Outfitter shopping list at the start, not at the hand-in.
- Buying the lens is not required to complete T1. The old buy-the-lens follow-up (`T1_LENS`, `LensIntel`) is dropped: T1 ends at the compass hand-in, the rumour's two months of raised bycatch start there, and the shopping-list mark is the only reminder to buy.
- A player who already knows the pattern's range gets the usual credit fallback for known range data.

Steps 6 to 8 (T2, T3 with the Reliquary trade, T4) run as they do today.

## Skip

- The skip covers steps 1 to 5. The first new content after a skip is T2 (the captain's fleet).
- It grants every item, upgrade and reward the player would have received on the way: the ROD, the Breach Lights, the Harpoon, the harpoon charge upgrade's first rung, step 4's range data and graduation's range data, and T1's rewards: the Glitter Lens schematic, the range data for its payment and its credit price. It does not grant the lens itself, because a player who played step 5 need not own it either.
- It leaves no T1 behind: no rumour, no compass, no errand intel.
- It is offered where it is today: before the ROD lesson starts, to a player whose skip setting is on.
- The skip setting turns on when step 5 ends, not at graduation, so the skip never passes over content the player has not played.

## Engine and code facts

Checked against master `ac28faa`, game sources 0.98.5a-RC9. Game-side behaviour marked unverified is a spike in the plan.

- The Outfitter closes only through `FishShopDialog.Delegate`: its Leave button (`leave()`), its own Escape handling (`processInput`) and the manual payment picker (`selectedPaymentClicked`, which reopens the shop afterwards). In the game source, the dialog `showCustomVisualDialog` builds sets its keyboard cancel and confirm options to -1, so Escape, Enter, Space and a right click do not dismiss it by themselves, and it never sets left-click-outside-cancels; it swallows every key its children leave unconsumed. Unverified in game, and for other mods.
- After the Outfitter closes, `CatchReleaseCMD.resume` fires `CatchReleaseFisherResume` with `FireBest`. A higher-scoring row conditioned on the tutorial state can continue the conversation instead of rebuilding the Fisherman's menu.
- Unverified: that Escape does nothing in a rules conversation whose options carry no `SetShortcut ... ESCAPE`.
- Upgrade and module fish payments are generated by `ShopFishPayments.generate` from every pattern in range anywhere in the sector with the gear the player owns, not from ranges the player knows, and are cached per entry in `ShopPricing`. The tutorial rung does not go through this generator or its cache: `ShopLesson` prices it.
- `ShopFishPayments.pickSpecies` picks one pattern that satisfies a saved payment, one the fleet can catch now where there is one. T1's range data uses it.
- `FishBuyer` does not sell specimens an active `FishAsker` wants. The tutorial intel is a `FishAsker`, so the step 2 catch cannot be sold while the lesson is open.
- Tutorial stages are integers in sector memory (`$catchrelease_intro_stage`), compared in Java and on 62 `rules.csv` lines through `$catchreleaseStage`.
- `FishingIntro.enableFutureSkip` turns the skip setting on. It runs when T1 ends: `TreasureRumour.complete` and `TreasureRumour.skip`.

## Open questions

None. The last two were decided: T1's buy-the-lens follow-up is dropped (2026-12-13, [step 5](#step-5-t1-the-treasure-rumour)), and coherence moved to an optional errand beside T1 (2026-12-14, [FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md#side-errand-a-catch-from-thin-fabric)).

## Implementation plan

Four stages, done in order. Stage 0 changes no visible behaviour. Player-facing text goes through [DIALOGUE.md](DIALOGUE.md) and [LORE.md](LORE.md), rules rows through [RULES_WRITING.md](RULES_WRITING.md). UI scoping for the tutorial shop goes to the UI subagent ([CLAUDE.md](../CLAUDE.md#claude-model-assignments)); the main session writes the code.

### Architecture

| Area | Owner (new or changed) | Role |
|---|---|---|
| Stages and gates | `campaign/fish/tutorial/FishingIntro` (done) | New stage order; one named predicate per gate. See [ARCHITECTURE.md](ARCHITECTURE.md#campaignfishtutorial). |
| Job gates | `FishJob`, `FleetQuestSpawner`, `FleetQuest`, `CatchReleaseDistressProvider` (done) | All read `FishingIntro.isOpenForWork()`, true once step 3 is complete. |
| Shelves | `shop/ShopGroup` (done) | The per-shelf tutorial gate is gone; the ability check stays. |
| Lesson price | `shop/ShopLesson` (done) | Its own entry for the first `harpoon_charges` rung prices it at 0 credits and one specimen of the requirement it is given, without `ShopPricing`, so nothing is generated or cached. `FishingIntro.createShopLesson` passes the step 2 pattern. |
| Tutorial shop | `shop/FishShopDialog`, `ShopLesson`, `ShopRowPlugin`, `ui/UiTour` (done) | Lesson mode through `FishShopDialog(OnClose, ShopLesson)`: one purchasable entry, Leave and Escape locked until it is owned, relocked by undo, the step overlay. Contract in [UI.md](UI.md#tutorial-shop). |
| Conversation | `data/campaign/rules.csv`, `dialogue/rules/CatchReleaseCMD` (done) | Step 2 hand-in without `takeTarget`, shop opened from the flow, a `CatchReleaseFisherResume` row that continues into step 4, a resume row for a broken-off step 3. Rows in [ARCHITECTURE.md](ARCHITECTURE.md#campaignfishtutorial). |
| T1 rewards | `fisherman/chain/TreasureRumour`, `FishermanChain` (done) | Schematic, range data and shopping-list mark in `equip`, run by the accepted reply after its text; credits and the rumour extension in `complete`; `skip` pays what is still owed, each part once. The lens purchase no longer gates the chain. See [ARCHITECTURE.md](ARCHITECTURE.md#campaignfishfisherman). |
| Minigame lesson | `minigame/LessonMinigame`, `LessonOverlay`, `FishingIntro.isMinigameLessonDue`, `ui/UiTour` (done) | The tutorial's first catch; see [ARCHITECTURE.md](ARCHITECTURE.md#campaignfishminigame). |
| Skip | `FishingIntro.skip`, `ShopLesson.grantRung`, `TreasureRumour.skip`, `testing/DevShortcut` (done) | Grants through step 5 and sets the chain to `T1_DONE`; `DevShortcut` calls the same skip. See [ARCHITECTURE.md](ARCHITECTURE.md#campaignfishtutorial). |
| Checks | `tools/TutorialFlowChecks`, `tools/TutorialRewardChecks`, `tools/MinigameLessonChecks` (done) | Gate predicates per stage and the step 3 lock; T1's reward split and the skip's grants; the minigame lesson's steps. |

### Stages

Each stage is one pull request and depends on the stages before it. Within a stage, do the subtasks in order, one commit each. Tick a subtask when it is merged. Every stage finishes with the compile gate, the checks named in it, its Changelog entries and its `ARCHITECTURE.md` routes. A finished stage's technical detail then moves from this document to `ARCHITECTURE.md`.

**Stage 0: groundwork.** No visible change.
- [x] 0.1 Gate predicates in `FishingIntro` for the Outfitter, jobs and graduation; `CatchReleaseCMD.writeTokens`, `FishJob`, `FleetQuestSpawner`, `FleetQuest` and `CatchReleaseDistressProvider` read them. Values as today. Done when: behaviour is unchanged and no caller outside `FishingIntro` names a lesson stage.
- [ ] 0.2 **Spike:** confirm in game that the Outfitter panel closes only through its own Leave and Escape handling, and that a rules conversation without an Escape shortcut cannot be left with Escape. If either fails, find the engine path and record it under [Engine and code facts](#engine-and-code-facts) before the stage goes on. The Outfitter half is source-checked on 0.98.5a-RC9; both in-game checks are still open and go with stage 1's live test.
- [x] 0.3 UI scoping for the lesson mode by the UI subagent: the overlay and its steps, read from Industrial Evolution's pet screen overlay first, and the unavailable look of other entries. Update this document with the result.
- [x] 0.4 Lesson price (`ShopLesson`, not a `ShopPricing` hook) and `FishShopDialog` lesson mode, reachable only through a constructor argument nothing passes yet.
  - Check: the lesson price for the rung, and that no payment is cached under its key.
  - Done when: the normal Outfitter is unchanged.

**Stage 1: steps 1 to 4.**
- [x] 1.1 New stage order in `FishingIntro`: lights and harpoon granted after the first hand-in, the natural-rupture lesson and its boat reservation (`ensureTargetBoat`, `TutorialBoatKeeper`) removed unless step 2 needs them, the step 2 target kept through step 3. Keep the value of `DONE`.
- [x] 1.2 `rules.csv`: step 1 hand-in into the gear handover; step 2 hand-in into the Outfitter introduction without a Leave option; shop opened from the flow; resume into step 4; step 4 briefing and hand-in. Intel text in `IntroIntel` for the new order.
- [x] 1.3 Gates: whole shop, jobs, fleet quests and distress calls at step 3; `isShelfOpen` removed.
- [x] 1.4 Coherence in step 4. Removed again on the author's decision of 2026-12-14 (`giveLowCoherenceChart`, `Target.lowCoherenceId` and the three `...Thin` rows); coherence is now [an errand beside T1](FISHERMAN_CHAIN.md#side-errand-a-catch-from-thin-fabric).
- [x] 1.5 `TutorialFlowChecks`: every gate at every stage, and that step 3 cannot end without the rung.
- [x] 1.6 Text review pass, including the tutorial shop strings in `ShopLesson` (drafts from the UI scoping), then the dialogue and rules checks.
  - Done when: a new game plays steps 1 to 4 in order, the player cannot leave between the step 2 hand-in and accepting step 4, and the rung is owned at graduation. Live test by the author, still open, together with spike 0.2.
  - The Starsector Editor pass on the new lines has not been run.

**Stage 2: T1 rewards.**
- [x] 2.1 `TreasureRumour.equip` (the accepted reply) grants the schematic, the range data and the shopping-list mark; `complete` pays the credit price; `skip` (an early legendary report) pays whichever of these is still owed. The lens follow-up goes: `T1_LENS`, `LensIntel` and the release in `checkLensBought`; the extension starts in `complete`.
  - Check: the reward split at each T1 stage, with the lens bought before the compass, after it and never (`TutorialRewardChecks`).
- [x] 2.2 `rules.csv` and intel text for the new hand-over; update [FISHERMAN_CHAIN.md](FISHERMAN_CHAIN.md#t1-the-treasure-rumour) to the new rewards.
- [x] 2.3 Text review pass, then the dialogue and rules checks.
  - Not tested in game. The Starsector Editor pass on the new lines has not been run.

**Stage 3: skip.**
- [x] 3.1 `FishingIntro.skip` grants through step 5 and sets the chain to `T1_DONE`; `DevShortcut` keeps sharing its grants. `enableFutureSkip` moves from `FishingIntro.finish` to the end of T1.
  - Check: a skipped campaign owns what a played one owns, and T2 is the next offer (`TutorialRewardChecks`).
- [x] 3.2 Skip dialogue text and the skip setting's description, then the dialogue and rules checks.
  - Not tested in game. The Starsector Editor pass on the new lines has not been run.

**Stage 4: minigame lesson.**
- [x] 4.1 UI scoping by the UI subagent, boards approved by the author.
- [x] 4.2 `LessonMinigame`, `LessonOverlay`, the lesson predicate, the `UiTour` placement and Continue button, the text pass.
  - Check: the tour step by step (`MinigameLessonChecks`) and the predicate per stage (`TutorialFlowChecks`).
  - Not tested in game. The Starsector Editor pass on the new lines has not been run.

### Behaviour to keep in mind

- **Resume.** A conversation cannot be saved, but it can end without the player choosing to (another mod, a crash caught by the game). If step 3 is open when the player next hails a Fisherman, his first option goes straight back into it (`catchrelease_introOutfitterResume`), as `catchrelease_introDeepResume` does for the gear handover. The step 2 target stays the tutorial's ask until the rung is bought, so the intel and the sale protection keep the catch.
- **Session undo.** The Outfitter's undo refunds within a visit. The lesson is complete when the shop closes with the rung owned, never on the purchase itself.
- **Stage numbers.** Cross-version saves are unsupported ([CLAUDE.md](../CLAUDE.md#make-and-record-changes)), so mid-tutorial saves from older versions are not migrated. Keeping `DONE` at its value keeps graduated saves valid.
- **Shared rumour cooldown.** T1's held rumour starts the 30-day cooldown that every rumour shares, so the Fisherman has no second rumour to give during step 5.
- **Early legendary report.** `LegendaryHunt.skipChain` pays the open chain steps. With T1's rewards split over two moments, it must pay each part once.
- **Settings.** The lesson price ignores the upgrade credit and fish payment settings; it is fixed.
