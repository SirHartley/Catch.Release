package catchrelease.campaign.fish.tutorial;

import catchrelease.ModPlugin;
import catchrelease.achievements.Achievements;
import catchrelease.campaign.fish.data.Aberration;
import catchrelease.campaign.fish.data.CatchImplement;
import catchrelease.campaign.fish.data.FishCatch;
import catchrelease.campaign.fish.data.FishLog;
import catchrelease.campaign.fish.data.FishLogEntry;
import catchrelease.campaign.fish.data.FishRarity;
import catchrelease.campaign.fish.data.FishRanges;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.fisherman.CoreFisherSpawner;
import catchrelease.campaign.fish.fisherman.CoreWorlds;
import catchrelease.campaign.fish.fisherman.FishermanConstants;
import catchrelease.campaign.fish.fisherman.FishermanIdentity;
import catchrelease.campaign.fish.fisherman.FishermanSpawner;
import catchrelease.campaign.fish.fisherman.OuterReaches;
import catchrelease.campaign.fish.fisherman.chain.FishermanChain;
import catchrelease.campaign.fish.fisherman.chain.TreasureRumour;
import catchrelease.campaign.fish.intel.FishIntelIcon;
import catchrelease.campaign.fish.intel.FishIntelMapButton;
import catchrelease.campaign.fish.intel.FishIntelNotifications;
import catchrelease.campaign.fish.jobs.QuestPond;
import catchrelease.campaign.fish.shop.FishCurrency;
import catchrelease.campaign.fish.shop.FishRequirement;
import catchrelease.campaign.fish.jobs.FishReward;
import catchrelease.campaign.fish.shop.ShopLesson;
import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.helper.loading.FishSpecLoader;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PersistentUIDataAPI.AbilitySlotAPI;
import com.fs.starfarer.api.campaign.PersistentUIDataAPI.AbilitySlotsAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;
import lunalib.backend.ui.settings.LunaSettingsLoader;
import lunalib.lunaSettings.LunaSettings;
import org.lazywizard.lazylib.JSONUtils;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public class FishingIntro {

    public static final int UNSTARTED = 0;
    public static final int POINTED = 1;
    public static final int RODDED = 2;

    public static final int LIGHTS = 3;
    // the step 2 catch is handed in and pays for the outfitter lesson, which ends only with its tier owned
    public static final int OUTFITTER = 4;
    public static final int CHARTS = 5;
    public static final int DONE = 6;

    public static class TutorialBoatKeeper implements EveryFrameScript, Serializable {

        private final CampaignFleetAPI boat;
        private final String systemId;
        private final boolean temporary;
        private boolean done;

        public TutorialBoatKeeper(CampaignFleetAPI boat, String systemId, boolean temporary) {
            this.boat = boat;
            this.systemId = systemId;
            this.temporary = temporary;
        }

        @Override
        public void advance(float amount) {
            if (boat == null || boat.isExpired() || !boat.isAlive()) {
                done = true;
                return;
            }

            Target target = getTarget();
            if (getStage() == LIGHTS && target != null
                    && systemId.equals(target.systemId)) return;

            if (catchrelease.helper.CampaignHelper.isPlayerHere(boat)) return;

            boat.getMemoryWithoutUpdate().unset(FishermanConstants.TUTORIAL_TARGET_KEY);
            if (temporary) {
                boat.getMemoryWithoutUpdate().unset(FishermanConstants.TUTORIAL_TEMPORARY_KEY);
                boat.despawn();
            }
            done = true;
        }

        @Override
        public boolean isDone() {
            return done;
        }

        @Override
        public boolean runWhilePaused() {
            return false;
        }
    }

    public static class Target implements Serializable {

        public int stage;
        public List<String> speciesIds = new ArrayList<>();

        public String systemId;
        public String systemName;
        public String sourceId;
        public long assignedAt;

        public float x;
        public float y;
        public boolean atPond;
        public boolean needsDeepGear;
        public boolean anySpecies;
        public boolean landed;
        public int qualifyingCatches;
        public String lowCoherenceId;
    }

    public static class Keeper implements com.fs.starfarer.api.EveryFrameScript {

        protected final com.fs.starfarer.api.util.IntervalUtil interval =
                new com.fs.starfarer.api.util.IntervalUtil(
                        TutorialConstants.KEEP_CHECK_SECONDS, TutorialConstants.KEEP_CHECK_SECONDS);

        public static void register() {
            Global.getSector().addTransientScript(new Keeper());
        }

        @Override
        public boolean isDone() {
            return false;
        }

        @Override
        public boolean runWhilePaused() {
            return false;
        }

        @Override
        public void advance(float amount) {
            interval.advance(amount);
            if (!interval.intervalElapsed()) return;

            Target target = getTarget();
            if (target == null) return;

            if (target.stage == LIGHTS) ensureTargetBoat(target);

            setLanded(target, isTargetMet());
            if (target.landed || target.stage == OUTFITTER) return;

            ensureTargetPondClaim(target);

            CampaignFleetAPI player = Global.getSector().getPlayerFleet();
            if (player == null) return;

            StarSystemAPI system = asSystem(player.getContainingLocation());
            if (system == null || !system.getId().equals(target.systemId)) return;

            for (String speciesId : target.speciesIds) {
                if (isPlanted(system, speciesId)) continue;

                plant(target, system, speciesId);
            }
        }
    }

    public static class IntroIntel extends BaseIntelPlugin
            implements catchrelease.campaign.fish.shop.FishAsker {

        @Override
        public List<FishRequirement> getAsks() {
            return FishingIntro.getAsks(getTarget());
        }

        @Override
        public String getAskerName() {
            return "Fishing lessons";
        }

        @Override
        public String getName() {
            if (isCarryingFisherProperty() && !isAtLeast(RODDED)) {
                return "Return the service assembly";
            }
            if (!isAtLeast(RODDED)) return "Fishing: find a boat";

            if (isReturning(getTarget())) return "Fishing: take it back";

            return "Fishing: " + describeTarget();
        }

        @Override
        public String getSmallDescriptionTitle() {
            Target target = getTarget();
            if (target == null) return getName();
            if (isReturning(target)) return "Fishing: take it back";
            return "Fishing lesson";
        }

        @Override
        public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
            info.addPara(getName(), getTitleColor(mode), 0f);

            addBulletPoints(info, mode);
        }

        @Override
        protected void addBulletPoints(TooltipMakerAPI info, ListInfoMode mode) {
            Color text = getBulletColorForMode(mode);
            float pad = mode == ListInfoMode.IN_DESC ? 10f : 3f;

            bullet(info);

            Target target = getTarget();
            if (target == null) {
                SectorEntityToken at = getMapLocation(null);
                if (at != null && at.getContainingLocation() != null) {
                    info.addPara("Nearest boat: %s", pad, text, Misc.getHighlightColor(),
                            at.getContainingLocation().getName());
                }
            } else {
                pad = addProgressLines(info, target, text, pad);

                if (isReturning(target)) {
                    info.addPara("Return to the nearest fishing boat", text, pad);
                } else {
                    pad = addDestinationLine(info, target, text, pad);

                    if (target.needsDeepGear) {
                        info.addPara("Breach Lights and Harpoon only", text, pad);
                    } else if (target.atPond) {
                        info.addPara("ROD/LYNE at the marked rupture", text, pad);
                    }
                }
            }

            unindent(info);
        }

        protected float addProgressLines(TooltipMakerAPI info, Target target, Color text,
                                         float pad) {
            if (target.anySpecies) {
                List<FishRequirement> asks = getAsks();
                int aboard = asks.isEmpty() ? 0 : Math.min(1, FishCurrency.count(asks.get(0)));
                info.addPara("%s anything you can land", pad, text, Misc.getHighlightColor(),
                        aboard + "/1");
                return 0f;
            }

            for (FishRequirement ask : getAsks()) {
                int aboard = Math.min(ask.count, FishCurrency.count(ask));
                String progress = ask.describeProgress(aboard);
                LabelAPI line = info.addPara(progress, text, pad);
                FishRequirement.highlight(line,
                        java.util.Collections.singletonList(ask), progress,
                        aboard + "/" + ask.count);
                pad = 0f;
            }

            return pad;
        }

        protected float addDestinationLine(TooltipMakerAPI info, Target target, Color text,
                                           float pad) {
            if (target.systemName == null) {
                info.addPara("Known ranges on the fishing map", text, pad);
            } else if (target.atPond) {
                info.addPara("Marked rupture in %s", pad, text, Misc.getHighlightColor(),
                        target.systemName);
            } else {
                info.addPara("Open space in %s", pad, text, Misc.getHighlightColor(),
                        target.systemName);
            }

            return 0f;
        }

        @Override
        public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
            Target target = getTarget();
            float opad = 10f;
            Color highlight = Misc.getHighlightColor();
            Color text = getBulletColorForMode(ListInfoMode.IN_DESC);

            FactionAPI faction = getFishermanFaction();
            if (target != null) {
                info.addImages(width, 128, opad, opad,
                        FishermanIdentity.getPortrait(0f), faction.getCrest());
            }

            if (target != null) {
                info.addPara("Fishing lessons given by the Fisherman.", opad,
                        faction.getBaseUIColor(),
                        faction.getDisplayNameWithArticleWithoutArticle());
                info.addPara(getIntelPurpose(target), opad);
            }

            if (target == null) {
                if (isCarryingFisherProperty()) {
                    info.addPara("The LYNE service assembly still carries its last accepted"
                            + " handshake. Take it to a fishing boat.", opad);
                } else {
                    info.addPara("There is a trade working the far edges of the inhabited systems."
                            + " Find one of their boats and hail it.", opad);
                }

                info.addPara("Next step:", opad);
                bullet(info);
                SectorEntityToken at = getMapLocation(null);
                if (at != null && at.getContainingLocation() != null) {
                    info.addPara("Find the nearest fishing boat in %s", 0f, text, highlight,
                            at.getContainingLocation().getName());
                } else {
                    info.addPara("Find and hail a fishing boat", text, 0f);
                }
                unindent(info);
            } else {
                String catchWord = target.speciesIds.size() > 1 ? "catches" : "catch";
                info.addPara("The Fisherman is waiting for the lesson's " + catchWord + ".", opad);

                info.addPara("What is wanted:", opad);
                bullet(info);
                addProgressLines(info, target, text, 0f);
                unindent(info);

                info.addPara(isReturning(target) ? "Return to:" : "Where and how:", opad);
                bullet(info);
                if (isReturning(target)) {
                    info.addPara("The nearest fishing boat", text, 0f);
                } else {
                    addDestinationLine(info, target, text, 0f);

                    if (target.needsDeepGear) {
                        info.addPara("Use the Breach Lights, then land it with the Harpoon",
                                text, 0f);
                    } else if (target.atPond) {
                        info.addPara("Use the ROD/LYNE at the marked rupture", text, 0f);
                    }
                }
                unindent(info);
            }

            if (target != null && target.systemId != null && !isReturning(target)) {
                FishIntelMapButton.addPlotRoute(info, width, getMapLocation(null));
            } else if (target == null || isReturning(target)) {
                FishIntelMapButton.addSetAutopilot(info, width, getMapLocation(null));
            } else {
                FishIntelMapButton.add(info, width, getAsks());
            }

            //addBulletPoints(info, ListInfoMode.IN_DESC);
        }

        protected String getIntelPurpose(Target target) {
            if (target.stage == RODDED) {
                return "The first lesson covers basic ROD/LYNE retrieval: land any catch and "
                        + "bring it back to the Fisherman. Use the ROD ability to open a patch of unstable fabric, then use it again to catch something.";
            }
            if (target.stage == OUTFITTER) {
                return "Bring the catch back to the Fisherman. It pays for your first upgrade at the outfitter.";
            }
            if (target.stage == CHARTS) {
                return target.lowCoherenceId == null
                        ? "The final lesson works from range data: use the fishing planner in the hyperspace map to locate"
                        + " both charted patterns, catch them, and bring them back."
                        : "The final lesson works from range data: use the fishing planner in the hyperspace map to locate"
                        + " both charted patterns, catch them, and bring them back. One must be caught in low-coherence"
                        + " space: Show Coherence on the map's fishing pane marks where the fabric is thin.";
            }

            return "This lesson moves to open space: use Breach Lights and the Harpoon ability to "
                    + "make the assigned catch, then bring it back.";
        }

        @Override
        public void buttonPressConfirmed(Object buttonId, IntelUIAPI ui) {
            Target target = getTarget();
            if ((target == null || isReturning(target))
                    && FishIntelMapButton.handleSetAutopilot(buttonId, getMapLocation(null))) return;

            if (target != null && target.systemId != null
                    && FishIntelMapButton.handlePlotRoute(buttonId, getMapLocation(null))) return;

            List<catchrelease.campaign.fish.shop.FishRequirement> mapAsks = target == null
                    ? null : getAsks();
            SectorEntityToken center = target == null ? getMapLocation(null) : null;

            if (FishIntelMapButton.handle(buttonId, ui, mapAsks, center, null)) return;
            super.buttonPressConfirmed(buttonId, ui);
        }

        @Override
        public String getIcon() {
            int stage = getStage();

            if (stage <= POINTED) {
                return Global.getSettings().getSpriteName(ModPlugin.MOD_ID, "intel_tutorial");
            }
            if (stage == RODDED) return FishIntelIcon.get(CatchImplement.POND);
            if (stage == LIGHTS || stage == OUTFITTER) return FishIntelIcon.get(CatchImplement.BREACH_LAMP);

            return FishIntelIcon.get(getAsks());
        }

        @Override
        public FactionAPI getFactionForUIColors() {
            return Global.getSector().getPlayerFaction();
        }

        public FactionAPI getFishermanFaction() {
            return Global.getSector().getFaction(FishermanConstants.FACTION);
        }

        @Override
        public String getSortString() {
            return getSortStringNewestFirst();
        }

        @Override
        public Set<String> getIntelTags(SectorMapAPI map) {
            Set<String> tags = super.getIntelTags(map);
            tags.add(Tags.INTEL_EXPLORATION);
            tags.add(Tags.INTEL_MISSIONS);
            tags.add(Tags.INTEL_ACCEPTED);

            return tags;
        }

        @Override
        public SectorEntityToken getMapLocation(SectorMapAPI map) {
            Target target = getTarget();

            // once it is aboard the water is not where the player is being sent
            if (target != null && !isReturning(target)) {
                if (target.systemId == null) return null;

                for (StarSystemAPI system : Global.getSector().getStarSystems()) {
                    if (!system.getId().equals(target.systemId)) continue;

                    if (target.atPond) {
                        SectorEntityToken pond = QuestPond.findPondAt(system, target.x, target.y,
                                TutorialConstants.SPOT_SPREAD);

                        if (pond != null) return pond;
                    }

                    return system.getHyperspaceAnchor();
                }

                // A target that names a system which no longer resolves is still a target. It is not an instruction to substitute the nearest boat and point somewhere unrelated.
                return null;
            }

            return getNearestBoat();
        }
    }

    public static int getStage() {
        return Global.getSector().getMemoryWithoutUpdate().getInt(TutorialConstants.STAGE_KEY);
    }

    public static boolean isAtLeast(int stage) {
        return getStage() >= stage;
    }

    public static boolean isComplete() {
        return Global.getSector() != null && isAtLeast(DONE);
    }

    protected static void setStage(int stage) {
        if (getStage() >= stage) return;

        Global.getSector().getMemoryWithoutUpdate().set(TutorialConstants.STAGE_KEY, stage);
    }

    public static boolean isPointed() {
        return isAtLeast(POINTED);
    }

    public static boolean isUnderway() {
        return isAtLeast(RODDED);
    }

    public static boolean isLightsLesson() {
        return getStage() == LIGHTS;
    }

    public static boolean isOutfitterLessonOpen() {
        return getStage() == OUTFITTER;
    }

    // step 3 is complete: the whole outfitter, bar and camp jobs, fleet quests and distress calls
    public static boolean isOpenForWork() {
        return isAtLeast(CHARTS);
    }

    public static boolean isOutfitterOpen() {
        return isAtLeast(CHARTS);
    }

    // the skip jumps straight to DONE, so a skipped tutorial never gets the lesson
    public static boolean isMinigameLessonDue() {
        return isUnderway() && !isComplete()
                && !Global.getSector().getMemoryWithoutUpdate().getBoolean(TutorialConstants.MINIGAME_LESSON_KEY);
    }

    public static void finishMinigameLesson() {
        Global.getSector().getMemoryWithoutUpdate().set(TutorialConstants.MINIGAME_LESSON_KEY, true);
    }

    public static boolean hasGear(String abilityId) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();

        return player != null && player.hasAbility(abilityId);
    }

    public static boolean canSkip() {
        return Boolean.TRUE.equals(LunaSettings.getBoolean(
                ModPlugin.MOD_ID, TutorialConstants.SKIP_SETTING))
                && !isAtLeast(RODDED);
    }

    public static void enableFutureSkip() {
        try {
            JSONUtils.CommonDataJSONObject settings = JSONUtils.loadCommonJSON(
                    "LunaSettings/" + ModPlugin.MOD_ID + ".json",
                    "data/config/LunaSettingsDefault.default");
            if (settings == null) throw new IllegalStateException("Luna settings unavailable");

            settings.put(TutorialConstants.SKIP_SETTING, true);
            settings.save();

            // LunaLib has no public setter; mirror the saved object without firing its global settings lifecycle.
            LunaSettingsLoader.getSettings().put(ModPlugin.MOD_ID, settings);
        } catch (Exception e) {
            // A shortcut nobody can offer is a slower first hour, not a broken campaign.
            Global.getLogger(FishingIntro.class).warn(
                    "Could not enable the tutorial skip setting", e);
        }
    }

    // Steps 1 to 5 (TUTORIAL.md, Skip): what the lessons and T1 would have given, then the chain waits at T2's offer.
    public static void skip(TextPanelAPI text) {
        grant(TutorialConstants.ROD, text);
        for (String ability : TutorialConstants.DEEP_GEAR) grant(ability, text);

        FishReward.Receipt rung = ShopLesson.grantRung();
        if (rung != null) FishReward.showReceipts(text, List.of(rung));

        giveCharts(TutorialConstants.FREE_COMMONS, null, text);
        for (int rank = 0; rank < TutorialConstants.GRADUATION_CHARTS.length; rank++) {
            giveChartsOfRarity(FishRarity.ofRank(rank),
                    TutorialConstants.GRADUATION_CHARTS[rank], null, text);
        }

        clearTarget();
        Global.getSector().getMemoryWithoutUpdate().set(TutorialConstants.STAGE_KEY, DONE);
        Global.getSector().getMemoryWithoutUpdate().unset(TutorialConstants.DEEP_HANDOFF_KEY);

        dropNote();

        if (FishermanChain.isBefore(FishermanChain.Stage.T1_DONE)) {
            List<FishReward.Receipt> receipts = new ArrayList<>();
            TreasureRumour.skip(receipts);
            FishermanChain.setStage(FishermanChain.Stage.T1_DONE);
            FishReward.showReceipts(text, receipts);
        }
    }

    public static void point() {
        if (isAtLeast(POINTED)) return;

        setStage(POINTED);

        IntroIntel intel = new IntroIntel();
        FishIntelNotifications.queue(intel);
    }

    public static void giveRod(TextPanelAPI text, SectorEntityToken fisherman) {
        point();
        setStage(RODDED);

        grant(TutorialConstants.ROD, text);

        setTarget(rollTarget(RODDED, fisherman));
    }

    // a boat waits in the step 2 system, so a captain who meets it there can ask about the one who sent them
    protected static void ensureTargetBoat(Target target) {
        if (target == null || target.stage != LIGHTS || target.systemId == null) return;

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (!target.systemId.equals(system.getId())) continue;

            CampaignFleetAPI boat = CoreFisherSpawner.ensureBoat(system);

            if (boat != null) {
                Object reserved = boat.getMemoryWithoutUpdate()
                        .get(FishermanConstants.TUTORIAL_TARGET_KEY);
                if (target.systemId.equals(reserved)) return;

                // Only an uninhabited-system standing boat is the disposable directed posting. A visitor or an ordinary core trawler returns to its normal lifecycle afterwards.
                boolean temporary = !FishermanSpawner.isVisiting(boat)
                        && !OuterReaches.isPopulated(system);
                boat.getMemoryWithoutUpdate().set(FishermanConstants.TUTORIAL_TARGET_KEY,
                        target.systemId);
                if (temporary) {
                    boat.getMemoryWithoutUpdate().set(FishermanConstants.TUTORIAL_TEMPORARY_KEY,
                            true);
                }

                boat.addScript(new TutorialBoatKeeper(boat, target.systemId, temporary));
            }

            return;
        }
    }

    public static boolean isDeepHandoffPending() {
        return Global.getSector().getMemoryWithoutUpdate()
                .getBoolean(TutorialConstants.DEEP_HANDOFF_KEY);
    }

    public static void giveDeepGear(TextPanelAPI text) {
        setStage(LIGHTS);

        for (String ability : TutorialConstants.DEEP_GEAR) grant(ability, text);
        Global.getSector().getMemoryWithoutUpdate().unset(TutorialConstants.DEEP_HANDOFF_KEY);

        Target target = rollTarget(LIGHTS, null);
        setTarget(target);
        ensureTargetBoat(target);
    }

    // the catch stays aboard and stays the lesson's ask, so the intel and the sale protection keep it until it pays; no update, the landed note already said "take it back"
    public static boolean startOutfitterLesson() {
        Target target = getTarget();
        if (getStage() != LIGHTS || target == null || !isTargetMet()) return false;

        setStage(OUTFITTER);
        target.stage = OUTFITTER;

        return true;
    }

    // one specimen of the step 2 catch, or free when none is aboard (only on the resume path)
    public static ShopLesson createShopLesson() {
        Target target = getTarget();
        FishRequirement payment = null;

        if (getStage() == OUTFITTER && target != null) {
            List<FishRequirement> asks = getAsks(target);
            if (!asks.isEmpty() && FishCurrency.count(asks.get(0)) >= 1) payment = asks.get(0);
        }

        return new ShopLesson(payment);
    }

    public static boolean giveCharts(TextPanelAPI text) {
        if (getStage() != OUTFITTER || !ShopLesson.isRungOwned()) return false;

        setStage(CHARTS);

        List<String> given = new ArrayList<>();
        String low = giveLowCoherenceChart(given, text);
        giveNearbyCommonCharts(TutorialConstants.FREE_COMMONS - given.size(), given, text);

        Target target = new Target();
        target.stage = CHARTS;
        target.speciesIds = given;
        target.lowCoherenceId = low;

        setTarget(target);

        return true;
    }

    public static void finish(TextPanelAPI text) {
        setStage(DONE);
        Achievements.complete(Achievements.LESSONS_DONE);

        clearTarget();
        dropNote();

        for (int rung = 0; rung < TutorialConstants.GRADUATION_CHARTS.length; rung++) {
            giveChartsOfRarity(FishRarity.ofRank(rung),
                    TutorialConstants.GRADUATION_CHARTS[rung], null, text);
        }

        FishermanChain.offerFirst();
    }

    public static boolean showCurrentIntel(TextPanelAPI text) {
        if (text == null) return false;

        IntelManagerAPI manager = Global.getSector().getIntelManager();
        List<IntelInfoPlugin> entries = manager.getCommQueue(IntroIntel.class);
        if (entries.isEmpty()) entries = manager.getIntel(IntroIntel.class);
        if (entries.isEmpty()) return false;

        FishIntelNotifications.showAdded((IntroIntel) entries.get(0), text);
        return true;
    }

    public static Target getTarget() {
        Object stored = Global.getSector().getPersistentData().get(TutorialConstants.TARGET_KEY);

        return stored instanceof Target ? (Target) stored : null;
    }

    protected static void setTarget(Target target) {
        if (target == null) {
            clearTarget();
            return;
        }

        // the outgoing errand lets go of its water before the incoming one is stored, or the mark on the old rupture outlives every reference to what put it there
        letGo(getTarget());

        Global.getSector().getPersistentData().put(TutorialConstants.TARGET_KEY, target);
        ensureTargetPondClaim(target);
        updateIntel();
    }

    protected static void clearTarget() {
        letGo(getTarget());

        Global.getSector().getPersistentData().remove(TutorialConstants.TARGET_KEY);
    }

    protected static void updateIntel() {
        IntelManagerAPI manager = Global.getSector().getIntelManager();
        if (!manager.getCommQueue(IntroIntel.class).isEmpty()) return;

        List<IntelInfoPlugin> active = manager.getIntel(IntroIntel.class);
        if (active.isEmpty()) return;

        sendIntelUpdate(active);
    }

    protected static void sendIntelUpdate(List<IntelInfoPlugin> entries) {
        for (IntelInfoPlugin intel : entries) {
            FishIntelNotifications.update((IntroIntel) intel, null);
        }
    }

    protected static void letGo(Target target) {
        if (target == null) return;

        QuestPond.releaseAll(TutorialConstants.TARGET_KEY);
        QuestPond.clearMotes(TutorialConstants.TARGET_KEY);
    }

    protected static void ensureTargetPondClaim(Target target) {
        if (target == null || !target.atPond || target.systemId == null) return;

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (!target.systemId.equals(system.getId())) continue;

            SectorEntityToken pond = QuestPond.findPondAt(system, target.x, target.y,
                    TutorialConstants.SPOT_SPREAD);

            if (pond != null) {
                target.sourceId = pond.getId();
                if (!QuestPond.isClaimedBy(pond, TutorialConstants.TARGET_KEY)) {
                    QuestPond.claim(pond, TutorialConstants.TARGET_KEY);
                }
            }
            return;
        }
    }

    protected static void setLanded(Target target, boolean landed) {
        if (target == null || target.landed == landed) return;

        target.landed = landed;

        if (landed) letGo(target);

        updateIntel();
    }

    public static void onCatchStored(FishCatch caught) {
        Target target = getTarget();
        if (target == null || caught == null) return;

        List<FishRequirement> asks = getAsks(target);
        boolean relevant = false;
        for (FishRequirement ask : asks) {
            if (!ask.matches(caught)) continue;

            relevant = true;
            break;
        }
        if (!relevant) return;

        if (isTargetMet()) {
            setLanded(target, true);
        } else if (asks.size() > 1) {
            updateIntel();
        }
    }

    public static FishSpec applyCatchTargetProtection(FishSpec rolled,
                                                       FishLogEntry.Method method,
                                                       CatchImplement implement,
                                                       LocationAPI where,
                                                       String planterId) {
        Target target = getTarget();
        FishSpec wanted = getProtectedTarget(target);
        if (rolled == null || wanted == null || rolled.rarity != wanted.rarity) return rolled;
        if (!isTargetAvailable(target, wanted, method, implement, where)) return rolled;
        if (planterId != null && !TutorialConstants.TARGET_KEY.equals(planterId)) return rolled;
        if (target.qualifyingCatches < TutorialConstants.TARGET_PROTECTION_CATCHES - 1) {
            return rolled;
        }

        return wanted;
    }

    public static void recordCatchForTargetProtection(FishCatch caught, LocationAPI where) {
        Target target = getTarget();
        if (caught == null) return;

        FishSpec wanted = getProtectedTarget(target);
        FishSpec landed = caught.getSpec();
        if (wanted == null || landed == null || landed.rarity != wanted.rarity) return;
        if (wanted.id.equals(landed.id)) return;
        if (!isTargetAvailable(target, wanted, caught.method, caught.implement, where)) return;

        target.qualifyingCatches = Math.min(
                TutorialConstants.TARGET_PROTECTION_CATCHES - 1,
                target.qualifyingCatches + 1);
    }

    protected static FishSpec getProtectedTarget(Target target) {
        if (target == null || target.landed || target.anySpecies) return null;
        if (target.stage != LIGHTS) return null;
        if (target.speciesIds == null || target.speciesIds.size() != 1) return null;

        return FishSpecLoader.getFishSpec(target.speciesIds.get(0));
    }

    protected static boolean isTargetAvailable(Target target, FishSpec wanted,
                                               FishLogEntry.Method method,
                                               CatchImplement implement,
                                               LocationAPI where) {
        return matchesTargetMethod(target, method, implement)
                && FishRanges.matches(wanted, where, implement);
    }

    protected static boolean matchesTargetMethod(Target target,
                                                 FishLogEntry.Method method,
                                                 CatchImplement implement) {
        return target != null && (!target.needsDeepGear
                || (method == FishLogEntry.Method.HARPOON
                && implement == CatchImplement.BREACH_LAMP));
    }

    public static boolean isLanded() {
        Target target = getTarget();

        return target != null && target.landed;
    }

    // landed, or handed in and waiting on the outfitter lesson: either way the player is sent to a boat
    protected static boolean isReturning(Target target) {
        return target != null && (target.landed || target.stage == OUTFITTER);
    }

    protected static Target rollTarget(int stage, SectorEntityToken fisherman) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return null;

        StarSystemAPI current = asSystem(player.getContainingLocation());
        StarSystemAPI system = stage == RODDED ? pickRodSystem(current) : pickSystem(stage);

        if (system == null && isLessonSystem(current)) system = current;
        if (system == null) return null;

        Target target = new Target();
        target.stage = stage;
        target.systemId = system.getId();
        target.systemName = system.getName();
        target.assignedAt = Global.getSector().getClock().getTimestamp();
        target.needsDeepGear = stage == LIGHTS;
        target.anySpecies = stage == RODDED;

        CatchImplement implement = target.needsDeepGear
                ? CatchImplement.BREACH_LAMP : CatchImplement.POND;
        FishSpec spec = pickSpecies(stage, system, implement);
        if (spec == null) {
            StarSystemAPI fallbackSystem = pickFallbackSystem(stage, implement);
            FishSpec fallbackSpec = pickFallbackSpecies(stage, fallbackSystem, implement);

            if (fallbackSystem == null || fallbackSpec == null) {
                Global.getLogger(FishingIntro.class).warn("No valid "
                        + getMaxTargetRarity(stage).name().toLowerCase()
                        + "-or-below tutorial target for stage " + stage
                        + "; refusing to create an impossible target.");
                return null;
            }

            Global.getLogger(FishingIntro.class).warn("No valid "
                    + getMaxTargetRarity(stage).name().toLowerCase()
                    + "-or-below tutorial target in " + system.getName()
                    + " for stage " + stage + "; using deterministic fallback "
                    + fallbackSpec.id + " in " + fallbackSystem.getName() + ".");
            system = fallbackSystem;
            target.systemId = system.getId();
            target.systemName = system.getName();
            spec = fallbackSpec;
        }
        target.speciesIds.add(spec.id);

        Vector2f origin = stage == RODDED ? getRodOrigin(system, fisherman, player) : null;
        SectorEntityToken pond = target.needsDeepGear ? null
                : origin != null ? QuestPond.findNearestFreePond(system, origin)
                : QuestPond.findFreePond(system);

        if (pond != null) {
            target.atPond = true;
            target.sourceId = pond.getId();
            target.x = pond.getLocation().x;
            target.y = pond.getLocation().y;
        } else {
            Vector2f at = catchrelease.campaign.fish.fisherman.OuterReaches.center(system);

            target.atPond = false;
            target.x = at.x + Misc.getUnitVectorAtDegreeAngle(
                    (float) Math.random() * 360f).x * 6000f;
            target.y = at.y + Misc.getUnitVectorAtDegreeAngle(
                    (float) Math.random() * 360f).y * 6000f;
        }

        return target;
    }

    protected static Vector2f getRodOrigin(StarSystemAPI system, SectorEntityToken fisherman,
                                           CampaignFleetAPI player) {
        if (fisherman != null && fisherman.getContainingLocation() == system) return fisherman.getLocation();
        if (player.getContainingLocation() == system) return player.getLocation();
        return null;
    }

    protected static StarSystemAPI asSystem(Object location) {
        return location instanceof StarSystemAPI ? (StarSystemAPI) location : null;
    }

    protected static boolean isLessonSystem(StarSystemAPI system) {
        if (system == null || system.getId() == null || system.getCenter() == null) return false;
        if (system.hasTag(Tags.SYSTEM_CUT_OFF_FROM_HYPER)) return false;
        if (system.hasTag(Tags.THEME_SPECIAL) || system.hasTag(Tags.THEME_HIDDEN)) return false;

        // hasPulsar() also covers a neutron star that is the secondary or tertiary star.
        return !system.hasPulsar();
    }

    protected static StarSystemAPI pickRodSystem(StarSystemAPI current) {
        if (isLessonSystem(current)) return current;

        Vector2f from = current != null ? current.getLocation()
                : Global.getSector().getPlayerFleet().getLocationInHyperspace();
        StarSystemAPI nearest = null;
        float best = Float.MAX_VALUE;

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (!isLessonSystem(system)) continue;
            if (getSpeciesCandidates(RODDED, system, CatchImplement.POND).isEmpty()) continue;

            float distance = Misc.getDistanceLY(from, system.getLocation());
            if (distance < best) {
                best = distance;
                nearest = system;
            }
        }

        return nearest;
    }

    protected static StarSystemAPI pickSystem(int stage) {
        WeightedRandomPicker<StarSystemAPI> thin = new WeightedRandomPicker<>();
        WeightedRandomPicker<StarSystemAPI> any = new WeightedRandomPicker<>();

        for (StarSystemAPI system : getLessonBand(stage, null)) {
            any.add(system, 1f);

            if (Aberration.baseAt(system.getLocation(), system)
                    >= TutorialConstants.SECOND_MIN_DRIFT) {
                thin.add(system, 1f);
            }
        }

        StarSystemAPI pick = thin.pick();

        return pick != null ? pick : any.pick();
    }

    // lesson systems near the core worlds, at the usual distance from the player or as close to it as the core allows
    protected static List<StarSystemAPI> getLessonBand(int stage, CatchImplement implement) {
        List<StarSystemAPI> candidates = new ArrayList<>();

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (!isLessonSystem(system)) continue;
            if (implement != null && getSpeciesCandidates(stage, system, implement).isEmpty()) continue;

            candidates.add(system);
        }

        return CoreWorlds.inBand(CoreWorlds.keepNear(candidates),
                TutorialConstants.SECOND_MIN_LY, TutorialConstants.SECOND_MAX_LY);
    }

    protected static FishSpec pickSpecies(int stage, StarSystemAPI system,
                                          CatchImplement implement) {
        List<FishSpec> candidates = getSpeciesCandidates(stage, system, implement);
        WeightedRandomPicker<FishSpec> picker = new WeightedRandomPicker<>();

        for (FishSpec spec : candidates) {
            picker.add(spec, spec.spawnWeight
                    * (spec.rarity == FishRarity.COMMON ? 4f : 1f));
        }

        return picker.pick();
    }

    protected static FishRarity getMaxTargetRarity(int stage) {
        return stage == LIGHTS ? FishRarity.UNCOMMON : FishRarity.COMMON;
    }

    protected static List<FishSpec> getSpeciesCandidates(int stage, StarSystemAPI system,
                                                          CatchImplement implement) {
        List<FishSpec> candidates = new ArrayList<>();
        if (system == null) return candidates;

        FishRarity maximum = getMaxTargetRarity(stage);

        for (FishSpec spec : FishSpecLoader.getAllFishSpecs()) {
            if (spec == null || spec.id == null || spec.rarity == null || !spec.hasHabitat()) continue;
            if (spec.spawnWeight <= 0f || !FishRanges.matches(spec, system, implement)) continue;
            if (!isHarpoonLessonCandidate(stage, spec)) continue;
            if (spec.rarity.rank > maximum.rank) continue;

            candidates.add(spec);
        }

        return candidates;
    }

    protected static boolean isHarpoonLessonCandidate(int stage, FishSpec spec) {
        if (stage != LIGHTS) return true;

        return spec.reachedBy.size() == 1 && spec.reachedBy.contains(CatchImplement.BREACH_LAMP);
    }

    protected static FishSpec pickFallbackSpecies(int stage, StarSystemAPI system,
                                                  CatchImplement implement) {
        List<FishSpec> candidates = getSpeciesCandidates(stage, system, implement);
        candidates.sort(Comparator.comparing(spec -> spec.id));

        return candidates.isEmpty() ? null : candidates.get(0);
    }

    protected static StarSystemAPI pickFallbackSystem(int stage, CatchImplement implement) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        StarSystemAPI current = player == null ? null : asSystem(player.getContainingLocation());

        if (stage == RODDED) {
            return isLessonSystem(current)
                    && !getSpeciesCandidates(stage, current, implement).isEmpty() ? current : null;
        }

        List<StarSystemAPI> thin = new ArrayList<>();
        List<StarSystemAPI> any = new ArrayList<>();

        for (StarSystemAPI candidate : getLessonBand(stage, implement)) {
            any.add(candidate);
            if (Aberration.baseAt(candidate.getLocation(), candidate)
                    >= TutorialConstants.SECOND_MIN_DRIFT) {
                thin.add(candidate);
            }
        }

        thin.sort(Comparator.comparing(StarSystemAPI::getId));
        any.sort(Comparator.comparing(StarSystemAPI::getId));
        return !thin.isEmpty() ? thin.get(0) : any.isEmpty() ? null : any.get(0);
    }

    public static boolean isTargetMet() {
        Target target = getTarget();
        if (target == null) return false;

        List<FishRequirement> asks = getAsks(target);
        if (asks.isEmpty()) return false;
        for (FishRequirement ask : asks) {
            if (FishCurrency.count(ask) < ask.count) return false;
        }

        return true;
    }

    public static boolean takeTarget() {
        Target target = getTarget();
        if (target == null || !isTargetMet()) return false;

        for (FishRequirement ask : getAsks(target)) {
            if (!FishCurrency.spend(ask)) return false;
        }

        clearTarget();

        // the gear handover follows in the same conversation; the flag resumes it if that conversation ends first
        if (getStage() == RODDED) {
            Global.getSector().getMemoryWithoutUpdate().set(TutorialConstants.DEEP_HANDOFF_KEY, true);
        }

        return true;
    }

    protected static List<FishRequirement> getAsks(Target target) {
        List<FishRequirement> asks = new ArrayList<>();
        if (target == null) return asks;

        if (target.anySpecies) {
            FishRequirement ask = new FishRequirement();
            ask.method = FishLogEntry.Method.DRONE;
            ask.implement = CatchImplement.POND;

            String sourceId = getTargetSourceId(target);
            if (sourceId != null) {
                ask.sourceId = sourceId;
                if (target.assignedAt > 0L) ask.minCaughtAt = target.assignedAt;
            } else {
                ask.questTargetId = TutorialConstants.TARGET_KEY;
            }

            FishRequirement ponds = new FishRequirement();
            ponds.addAlternative(ask);
            for (StarSystemAPI system : Global.getSector().getStarSystems()) {
                if (!system.getId().equals(target.systemId)) continue;

                // Ordinary catches record their pond ID, but older catches lack a system ID.
                for (SectorEntityToken pond : QuestPond.getPonds(system)) {
                    if (pond.getId() == null || pond.getId().equals(sourceId)) continue;

                    FishRequirement alternative = new FishRequirement();
                    alternative.method = FishLogEntry.Method.DRONE;
                    alternative.implement = CatchImplement.POND;
                    alternative.sourceId = pond.getId();
                    alternative.minCaughtAt = target.assignedAt;
                    ponds.addAlternative(alternative);
                }
                break;
            }

            asks.add(ponds.anyOf.size() > 1 ? ponds : ask);
            return asks;
        }

        for (String speciesId : target.speciesIds) {
            FishRequirement ask = new FishRequirement();
            ask.speciesId = speciesId;

            if (target.needsDeepGear) {
                ask.implement = CatchImplement.BREACH_LAMP;
                ask.method = FishLogEntry.Method.HARPOON;
            }
            if (speciesId.equals(target.lowCoherenceId)) ask.lowCoherence = true;

            asks.add(ask);
        }

        return asks;
    }

    protected static String getTargetSourceId(Target target) {
        if (target == null || !target.atPond || target.systemId == null) return null;
        if (target.sourceId != null) return target.sourceId;

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (!target.systemId.equals(system.getId())) continue;

            SectorEntityToken pond = QuestPond.findPondAt(system, target.x, target.y,
                    TutorialConstants.SPOT_SPREAD);
            if (pond != null) target.sourceId = pond.getId();
            return target.sourceId;
        }

        return null;
    }

    public static void giveCharts(int count, List<String> givenOut) {
        giveCharts(count, givenOut, null);
    }

    protected static void giveCharts(int count, List<String> givenOut, TextPanelAPI text) {
        giveChartsOfRarity(FishRarity.COMMON, count, givenOut, text);
    }

    protected static void giveNearbyCommonCharts(int count, List<String> givenOut,
                                                 TextPanelAPI text) {
        List<StarSystemAPI> nearby = getNearbyChartSystems();
        List<FishSpec> candidates = new ArrayList<>();

        for (FishSpec spec : FishSpecLoader.getAllFishSpecs()) {
            if (spec == null || spec.id == null || spec.rarity != FishRarity.COMMON) continue;
            if (!spec.hasHabitat() || spec.spawnWeight <= 0f) continue;
            if (FishLog.isCaught(spec.id) || FishLog.isLocationDataUnlocked(spec.id)) continue;
            if (getNearbySpawnScore(spec, nearby) <= 0f) continue;

            candidates.add(spec);
        }

        candidates.sort((left, right) -> {
            int byNearbyScore = Float.compare(
                    getNearbySpawnScore(right, nearby), getNearbySpawnScore(left, nearby));
            if (byNearbyScore != 0) return byNearbyScore;

            int byWeight = Float.compare(right.spawnWeight, left.spawnWeight);
            if (byWeight != 0) return byWeight;

            return left.id.compareTo(right.id);
        });

        for (int i = 0; i < count && i < candidates.size(); i++) {
            FishSpec spec = candidates.get(i);

            FishLog.unlockLocationData(spec.id);
            if (givenOut != null) givenOut.add(spec.id);
            if (text != null) addRangeDataGainText(spec, text);
        }
    }

    // one common that can be caught in low-coherence space, near the core if anywhere there is thin enough; null when none
    protected static String giveLowCoherenceChart(List<String> givenOut, TextPanelAPI text) {
        List<StarSystemAPI> lessons = new ArrayList<>();
        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (isLessonSystem(system) && isLowCoherence(system)) lessons.add(system);
        }

        List<StarSystemAPI> near = CoreWorlds.inBand(CoreWorlds.keepNear(lessons),
                0f, TutorialConstants.CHART_TARGET_RANGE_LY);
        FishSpec spec = pickLowCoherenceCommon(near);

        if (spec == null) {
            lessons.sort(Comparator.comparing(system -> Misc.getDistanceLY(
                    Global.getSector().getPlayerFleet().getLocationInHyperspace(), system.getLocation())));
            for (StarSystemAPI system : lessons) {
                spec = pickLowCoherenceCommon(List.of(system));
                if (spec != null) break;
            }
        }

        if (spec == null) {
            Global.getLogger(FishingIntro.class).warn(
                    "No common pattern reachable in low-coherence space; the range data lesson asks for no coherence.");
            return null;
        }

        FishLog.unlockLocationData(spec.id);
        givenOut.add(spec.id);
        if (text != null) addRangeDataGainText(spec, text);

        return spec.id;
    }

    // the base reading clears the threshold by the catch spread, so every catch there counts
    protected static boolean isLowCoherence(StarSystemAPI system) {
        return !Aberration.isColonySystem(system) && Aberration.naturalAt(system.getLocation(), system)
                >= FishRequirement.LOW_COHERENCE + FishConstants.ABERRATION_SPREAD;
    }

    protected static FishSpec pickLowCoherenceCommon(List<StarSystemAPI> systems) {
        FishRequirement low = new FishRequirement();
        low.lowCoherence = true;
        FishSpec best = null;
        float bestScore = 0f;

        for (FishSpec spec : FishSpecLoader.getAllFishSpecs()) {
            if (spec == null || spec.id == null || spec.rarity != FishRarity.COMMON) continue;
            if (!spec.hasHabitat() || spec.spawnWeight <= 0f || !low.couldBeSatisfiedBy(spec)) continue;
            if (FishLog.isCaught(spec.id) || FishLog.isLocationDataUnlocked(spec.id)) continue;

            float score = getNearbySpawnScore(spec, systems);
            if (score > bestScore || score == bestScore && score > 0f && spec.id.compareTo(best.id) < 0) {
                best = spec;
                bestScore = score;
            }
        }

        return bestScore > 0f ? best : null;
    }

    protected static List<StarSystemAPI> getNearbyChartSystems() {
        List<StarSystemAPI> candidates = new ArrayList<>();
        if (Global.getSector().getPlayerFleet() == null) return candidates;

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (isLessonSystem(system)) candidates.add(system);
        }

        return CoreWorlds.inBand(CoreWorlds.keepNear(candidates),
                0f, TutorialConstants.CHART_TARGET_RANGE_LY);
    }

    protected static float getNearbySpawnScore(FishSpec spec, List<StarSystemAPI> systems) {
        float score = 0f;

        for (StarSystemAPI system : systems) {
            if (FishRanges.matches(spec, system, CatchImplement.POND)) score += spec.spawnWeight;
            if (FishRanges.matches(spec, system, CatchImplement.BREACH_LAMP)) score += spec.spawnWeight;
        }

        return score;
    }

    public static void giveChartsOfRarity(FishRarity rarity, int count) {
        giveChartsOfRarity(rarity, count, null, null);
    }

    protected static void giveChartsOfRarity(FishRarity rarity, int count,
                                             List<String> givenOut, TextPanelAPI text) {
        WeightedRandomPicker<FishSpec> picker = new WeightedRandomPicker<>();

        for (FishSpec spec : FishSpecLoader.getAllFishSpecs()) {
            if (spec == null || spec.id == null || !spec.hasHabitat()) continue;
            if (spec.rarity != rarity) continue;
            if (FishLog.isCaught(spec.id) || FishLog.isLocationDataUnlocked(spec.id)) continue;

            picker.add(spec, 1f);
        }

        for (int i = 0; i < count && !picker.isEmpty(); i++) {
            FishSpec spec = picker.pickAndRemove();

            FishLog.unlockLocationData(spec.id);
            if (givenOut != null) givenOut.add(spec.id);
            if (text != null) addRangeDataGainText(spec, text);
        }
    }

    protected static void addRangeDataGainText(FishSpec spec, TextPanelAPI text) {
        String pattern = spec.getDisplayName();

        text.setFontSmallInsignia();
        text.addParagraph("Gained: Range data for " + pattern, Misc.getPositiveHighlightColor());
        text.highlightInLastPara(spec.rarity.color, pattern);
        text.setFontInsignia();
    }

    public static void grant(String abilityId, TextPanelAPI text) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || abilityId == null) return;

        boolean had = player.hasAbility(abilityId);

        Global.getSector().getCharacterData().addAbility(abilityId);
        Global.getSector().getCharacterData().getMemoryWithoutUpdate()
                .set("$ability:" + abilityId, true, 0);

        if (had) return;

        assignSlot(abilityId);

        if (text != null) AddRemoveCommodity.addAbilityGainText(abilityId, text);
    }

    protected static void assignSlot(String abilityId) {
        AbilitySlotsAPI slots = Global.getSector().getUIData().getAbilitySlotsAPI();
        if (slots == null) return;

        int was = slots.getCurrBarIndex();

        for (int bar = 0; bar < 5; bar++) {
            slots.setCurrBarIndex(bar);

            for (AbilitySlotAPI slot : slots.getCurrSlotsCopy()) {
                if (slot.getAbilityId() != null) continue;

                slot.setAbilityId(abilityId);
                slots.setCurrBarIndex(was);

                return;
            }
        }

        slots.setCurrBarIndex(was);
    }

    public static boolean isCarryingFisherProperty() {
        com.fs.starfarer.api.campaign.rules.MemoryAPI memory =
                Global.getSector().getMemoryWithoutUpdate();

        return memory.getBoolean(TutorialConstants.FISHER_PROPERTY_KEY);
    }

    public static void takeFisherProperty() {
        Global.getSector().getMemoryWithoutUpdate()
                .set(TutorialConstants.FISHER_PROPERTY_KEY, true);

        point();
    }

    public static void dropFisherProperty() {
        Global.getSector().getMemoryWithoutUpdate().unset(TutorialConstants.FISHER_PROPERTY_KEY);
    }

    public static SectorEntityToken getNearestBoat() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return null;

        // A visiting boat has no marker once detected, so only the local scan can find it.
        SectorEntityToken local = CoreFisherSpawner.getAnyBoat(asSystem(player.getContainingLocation()));
        if (local != null) return local;

        SectorEntityToken best = null;
        float bestDistance = Float.MAX_VALUE;

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            SectorEntityToken boat = CoreFisherSpawner.getBoat(system);
            if (boat == null) {
                boat = catchrelease.campaign.fish.fisherman.FishermanMapIcon.findStanding(system);
                if (boat != null && boat.isDiscoverable()) continue;
            }
            if (boat == null) continue;

            float distance = Misc.getDistanceLY(player.getLocationInHyperspace(),
                    system.getLocation());

            if (distance < bestDistance) {
                bestDistance = distance;
                best = boat;
            }
        }

        return best;
    }

    protected static void dropNote() {
        IntelManagerAPI manager = Global.getSector().getIntelManager();
        List<IntelInfoPlugin> notes = new ArrayList<>(manager.getIntel(IntroIntel.class));
        notes.addAll(manager.getCommQueue(IntroIntel.class));

        for (IntelInfoPlugin intel : notes) {
            manager.removeIntel(intel);
        }
    }

    public static String describeTarget() {
        Target target = getTarget();
        if (target == null) return "";

        if (target.anySpecies) return "anything you can land";

        List<String> names = new ArrayList<>();
        for (String id : target.speciesIds) {
            FishSpec spec = FishSpecLoader.getFishSpec(id);
            names.add(spec == null ? "a specimen" : spec.getDisplayName());
        }

        return String.join(" and ", names);
    }

    public static String describeLowCoherenceTarget() {
        Target target = getTarget();
        FishSpec spec = target == null || target.lowCoherenceId == null
                ? null : FishSpecLoader.getFishSpec(target.lowCoherenceId);

        return spec == null ? "" : spec.getDisplayName();
    }

    protected static boolean isPlanted(StarSystemAPI system, String speciesId) {
        for (SectorEntityToken mote : system.getEntitiesWithTag(
                catchrelease.campaign.fish.entities.FishEntityPlugin.MOTE_TAG)) {
            if (mote.isExpired()) continue;
            if (!mote.getMemoryWithoutUpdate().getBoolean(QuestPond.QUEST_MOTE_FLAG)) continue;

            if (mote.getCustomPlugin()
                    instanceof catchrelease.campaign.fish.entities.FishEntityPlugin fish
                    && speciesId.equals(fish.getFishId())) {
                return true;
            }
        }

        return false;
    }

    protected static void plant(Target target, StarSystemAPI system, String speciesId) {
        Vector2f mark = new Vector2f(target.x, target.y);

        SectorEntityToken mote = null;

        if (target.atPond) {
            for (SectorEntityToken pond : QuestPond.getPonds(system)) {
                if (Misc.getDistance(pond.getLocation(), mark) > TutorialConstants.SPOT_SPREAD) {
                    continue;
                }

                QuestPond.claim(pond, TutorialConstants.TARGET_KEY);

                mote = QuestPond.placeMote(pond, speciesId, true,
                        TutorialConstants.TARGET_KEY);
                break;
            }
        }

        if (mote == null) {
            float across = (float) Math.random() * 360f;

            Vector2f at = new Vector2f(mark);
            Vector2f offset = Misc.getUnitVectorAtDegreeAngle(across);
            at.x += offset.x * TutorialConstants.SPOT_SPREAD;
            at.y += offset.y * TutorialConstants.SPOT_SPREAD;

            Vector2f to = new Vector2f(mark);
            to.x -= offset.x * TutorialConstants.SPOT_SPREAD;
            to.y -= offset.y * TutorialConstants.SPOT_SPREAD;

            mote = system.addCustomEntity(Misc.genUID(), "Mote", "catchrelease_Mote", null,
                    new catchrelease.campaign.fish.entities.FishEntityPlugin.Params(to, speciesId));

            mote.setLocation(at.x, at.y);
        }

        if (mote == null) return;

        QuestPond.markPlanted(mote, TutorialConstants.TARGET_KEY);
    }
}
