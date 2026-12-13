package catchrelease.dialogue.rules;

import catchrelease.abilities.searchlight.ability.SearchlightAbilityPlugin;
import catchrelease.achievements.Achievements;
import catchrelease.campaign.crime.HarpoonHitman;
import catchrelease.campaign.crime.LampOffence;
import catchrelease.campaign.crime.LampPatrolResponse;
import catchrelease.campaign.fish.FishingTaboo;
import catchrelease.campaign.fish.colony.AquariumTankPanel;
import catchrelease.campaign.fish.colony.AquariumTankScript;
import catchrelease.campaign.fish.colony.Backdrop;
import catchrelease.campaign.fish.crab.CrabBackdrops;
import catchrelease.campaign.fish.crab.CrabWares;
import catchrelease.campaign.fish.crab.CrablobabBarPresence;
import catchrelease.campaign.fish.crab.CrablobabIdentity;
import catchrelease.campaign.fish.data.FishRarity;
import catchrelease.campaign.fish.fisherman.FishRumors;
import catchrelease.campaign.fish.fisherman.FishermanBycatch;
import catchrelease.campaign.fish.fisherman.FishermanConstants;
import catchrelease.campaign.fish.fisherman.FishermanIdentity;
import catchrelease.campaign.fish.fisherman.FishermanQuest;
import catchrelease.campaign.fish.fisherman.FishermanShelf;
import catchrelease.campaign.fish.fisherman.FishermanSurveyDialog;
import catchrelease.campaign.fish.fisherman.ShipReplacement;
import catchrelease.campaign.fish.fisherman.chain.CaptainsFleet;
import catchrelease.campaign.fish.fisherman.chain.FishermanChain;
import catchrelease.campaign.fish.fisherman.chain.LegendaryHunt;
import catchrelease.campaign.fish.fisherman.chain.SensorBuild;
import catchrelease.campaign.fish.fisherman.chain.ReliquaryTrade;
import catchrelease.campaign.fish.fisherman.chain.WoundedEpic;
import catchrelease.campaign.fish.fisherman.chain.TreasureRumour;
import catchrelease.campaign.fish.fisherman.chain.ThinFabricErrand;
import catchrelease.campaign.fish.jobs.FishJob;
import catchrelease.campaign.fish.jobs.camp.CampedSpotJob;
import catchrelease.campaign.fish.legendary.KantaTribute;
import catchrelease.campaign.fish.legendary.LegendaryChases;
import catchrelease.campaign.fish.legendary.LegendaryShields;
import catchrelease.campaign.fish.legendary.LonglinerShield;
import catchrelease.campaign.fish.minigame.CatchCelebration;
import catchrelease.campaign.fish.shop.FishRequirement;
import catchrelease.campaign.fish.shop.FishCurrency;
import catchrelease.campaign.fish.shop.FishShopDialog;
import catchrelease.campaign.fish.shop.ShopLesson;
import catchrelease.campaign.fish.tutorial.Castaway;
import catchrelease.campaign.fish.tutorial.FishingIntro;
import catchrelease.campaign.fish.tutorial.RatingBarEvent;
import catchrelease.campaign.fish.tutorial.TutorialConstants;
import catchrelease.campaign.fish.tutorial.TutorialWreck;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.campaign.rules.RuleAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Strings;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class CatchReleaseCMD extends BaseCommandPlugin {

    public static final String DRIFT = "$catchreleaseDrift";
    public static final String STAGE = "$catchreleaseStage";

    public static final String TARGET = "$catchreleaseTarget";
    public static final String TARGET_WHERE = "$catchreleaseTargetWhere";
    public static final String TARGET_MET = "$catchreleaseTargetMet";
    public static final String TARGET_POND = "$catchreleaseTargetPond";
    public static final String TARGET_DEEP = "$catchreleaseTargetDeep";
    public static final String TARGET_HERE = "$catchreleaseTargetHere";
    public static final String TARGET_SET = "$catchreleaseTargetSet";
    public static final String TARGET_PLACED = "$catchreleaseTargetPlaced";

    public static final String CARRYING = "$catchreleaseCarrying";
    public static final String DEEP_HANDOFF = "$catchreleaseDeepHandoff";
    public static final String CONTINUITY_QUESTION_AVAILABLE =
            "$catchreleaseContinuityQuestionAvailable";
    public static final String OUTFITTER = "$catchreleaseOutfitter";
    public static final String LESSON_RUNG_OWNED = "$catchreleaseLessonRungOwned";
    public static final String CAN_SKIP = "$catchreleaseCanSkip";
    public static final String RATING_PLANET_NAME = "$ratingPlanetName";
    public static final String RATING_PLANET_KNOWN = "$catchreleaseRatingPlanetKnown";

    public static final String WORK = "$catchreleaseWork";
    public static final String WORK_AVAILABLE = "$catchreleaseWorkAvailable";
    public static final String WORK_MET = "$catchreleaseWorkMet";
    public static final String WORK_FISH = "$catchreleaseWorkFish";
    public static final String WORK_WHERE = "$catchreleaseWorkWhere";
    public static final String WORK_PAY = "$catchreleaseWorkPay";
    public static final String WORK_POND = "$catchreleaseWorkPond";
    public static final String WORK_INSTRUCTIONS = "$catchreleaseWorkInstructions";
    public static final String WORK_ROLLED = "$catchreleaseWorkRolled";

    public static final String SHELF = "$catchreleaseShelf";
    public static final String HAS_FISH = "$catchreleaseHoldHasFish";

    public static final String SELL_COMMON = "$catchreleaseSellCommon";
    public static final String SELL_UNCOMMON = "$catchreleaseSellUncommon";
    public static final String SELL_RARE = "$catchreleaseSellRare";
    public static final String SELL_EPIC = "$catchreleaseSellEpic";

    public static final String RUMOR = "$catchreleaseRumor";
    public static final String RUMOR_KIND = "$catchreleaseRumorKind";
    public static final String RUMOR_LEGENDARY = "$catchreleaseRumorLegendary";
    public static final String RUMOR_LEGENDARY_COLOR = "$catchreleaseRumorLegendaryColor";
    public static final String RUMOR_SYSTEM = "$catchreleaseRumorSystem";
    public static final String RUMOR_STRANGER = "$catchreleaseRumorStranger";
    public static final String RUMOR_RARITY = "$catchreleaseRumorRarity";
    public static final String RUMOR_LOOT = "$catchreleaseRumorLoot";
    public static final String RUMOR_OUTSIDER = "$catchreleaseRumorOutsider";
    public static final String BAR_REPORT = "$catchreleaseBarReport";
    public static final String BAR_REPORT_READY = "$catchreleaseBarReportReady";
    public static final String BYCATCH_PENDING = "$catchreleaseBycatchPending";

    public static final String SELL_COMMON_COLOR = "$catchreleaseSellCommonColor";
    public static final String SELL_UNCOMMON_COLOR = "$catchreleaseSellUncommonColor";
    public static final String SELL_RARE_COLOR = "$catchreleaseSellRareColor";
    public static final String SELL_EPIC_COLOR = "$catchreleaseSellEpicColor";

    protected static final String FISHER_QUESTIONS = "CatchReleaseFisherQuestions";
    protected static final String FISHER_ASK_PAGE = "$catchreleaseFisherAskPage";
    protected static final String FISHER_ASK_SHOWN = "$catchreleaseFisherAskShown";
    protected static final String FISHER_ASK_HAS_PREVIOUS = "$catchreleaseFisherAskHasPrevious";
    protected static final String FISHER_ASK_HAS_NEXT = "$catchreleaseFisherAskHasNext";
    protected static final int FISHER_ASK_PAGE_SIZE = 6;
    // questions sort before this option order; Previous, Next and Back sit at or after it
    protected static final float FISHER_ASK_NAV_ORDER = 90f;

    // true while prepareFisherQuestions lists every visible question, so the page condition lets all through
    protected static boolean listingFisherQuestions;

    public static final String CRAB_ANY = "$catchreleaseCrabAny";
    public static final String CRAB_EXPLOSIVE_TARGET = "$catchreleaseCrabExplosiveTarget";
    public static final String CRAB_CRAB_NAME = "$catchreleaseCrabBassName";
    public static final String CRAB_CRAB_PRICE = "$catchreleaseCrabBassPrice";
    public static final String CRAB_CRAB_CRAB_PRICE = "$catchreleaseCrabBassCrabPrice";
    public static final String CRAB_CRAB_AFFORD = "$catchreleaseCrabBassAfford";
    public static final String CRAB_BACKDROP = "$catchreleaseCrabBackdrop";
    public static final String CRAB_BACKDROP_NAME = "$catchreleaseCrabBackdropName";
    public static final String CRAB_BACKDROP_PRICE = "$catchreleaseCrabBackdropPrice";
    public static final String CRAB_BACKDROP_CRABS = "$catchreleaseCrabBackdropCrabs";
    public static final String CRAB_BACKDROP_AFFORD = "$catchreleaseCrabBackdropAfford";
    public static final String FISH_WELCOME = "$catchreleaseFishWelcome";

    public static final String LAMP_CONV = "$catchrelease_lampConv";
    public static final String LAMP_RUNG = "$catchrelease_lampRung";
    public static final String LAMP_FINE = "$catchrelease_lampFine";
    public static final String LAMP_FINE_TEXT = "$catchrelease_lampFineDGS";
    public static final String LAMP_WHERE = "$catchrelease_lampWhere";
    public static final String LAMP_HAUL = "$catchrelease_lampHaul";
    public static final String LAMP_ALREADY_DARK = "$catchrelease_lampAlreadyDark";

    // vanilla's default, which the custom panels clear
    public static final String PROMPT = "You decide to...";

    protected transient InteractionDialogPlugin behind;
    protected transient boolean panelOpen;

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        if (params.isEmpty()) return false;

        String verb = params.get(0).getString(memoryMap);
        if (verb == null) return false;

        String arg = params.size() > 1 ? params.get(1).getString(memoryMap) : null;

        switch (verb) {
            case "tokens":
                writeTokens(dialog, memoryMap);
                return true;

            case "leaveEncounter":
                return leaveEncounter(dialog);
            case "bribeHitman":
                return bribeHitman(dialog);

            case "openShop":
                return openPanel(dialog, new FishShopDialog(this::resume));
            case "openCharts":
                return openPanel(dialog, new FishermanSurveyDialog(this::resume));
            case "openBuyer":
                return FishBuyer.show(dialog);

            case "sellUpTo":
                return FishBuyer.sellUpTo(dialog, arg);
            case "sellTooltip":
                return sellTooltip(dialog, arg, params.size() > 2 ? params.get(2).getString(memoryMap) : null);
            case "fisherQuestions":
                return prepareFisherQuestions(dialog, memoryMap);
            case "fisherAskOnPage":
                return isFisherQuestionOnPage(ruleId, memoryMap);
            case "highlightJobText":
                return highlightJobText(ruleId, dialog, params, memoryMap);
            case "highlightWorkText":
                return highlightWorkText(ruleId, dialog, params, memoryMap);
            case "highlightIntroText":
                return highlightIntroText(ruleId, dialog, params, memoryMap);
            case "highlightFishText":
                return highlightQuestText(ruleId, dialog, params, memoryMap,
                        Collections.emptyList());
            case "hideMap":
                return QuestDialogMap.hide(dialog);
            case "showIntroMap":
                return showIntroMap(dialog, params.size() > 1
                        ? params.get(1).getStringWithTokenReplacement(ruleId, dialog, memoryMap)
                        : null);
            case "showWorkMap":
                return showWorkMap(dialog, params.size() > 1
                        ? params.get(1).getStringWithTokenReplacement(ruleId, dialog, memoryMap)
                        : null);
            case "showChainMap":
                return showChainMap(dialog, arg, params.size() > 2
                        ? params.get(2).getStringWithTokenReplacement(ruleId, dialog, memoryMap)
                        : null);

            case "point":
                FishingIntro.point();
                return true;
            case "rememberRatingPlanet":
                return rememberRatingPlanet(dialog);
            case "showIntroIntel":
                return FishingIntro.showCurrentIntel(text(dialog));
            case "giveRod":
                FishingIntro.giveRod(text(dialog), dialog.getInteractionTarget());
                return true;
            case "giveDeepGear":
                FishingIntro.giveDeepGear(text(dialog));
                return true;
            case "startOutfitterLesson":
                return FishingIntro.startOutfitterLesson();
            case "openShopLesson":
                return openPanel(dialog, new FishShopDialog(this::resume, FishingIntro.createShopLesson()));
            case "giveCharts":
                return FishingIntro.giveCharts(text(dialog));
            case "finishIntro":
                FishingIntro.finish(text(dialog));
                return true;
            case "takeTarget":
                return FishingIntro.takeTarget();
            case "skipIntro":
                FishingIntro.skip(text(dialog));
                return true;

            case "t1Prepare":
                return TreasureRumour.prepareOffer();
            case "t1Pitched":
                TreasureRumour.markPitched();
                return true;
            case "t1Accept":
                return TreasureRumour.start(text(dialog));
            case "t1LostCheck":
                return TreasureRumour.checkLost() != null;
            case "t1Complete":
                return TreasureRumour.complete(text(dialog));
            case "t1Equip":
                return TreasureRumour.equip(text(dialog));

            case "thinPrepare":
                return ThinFabricErrand.prepareOffer(dialog.getInteractionTarget());
            case "thinAccept":
                return ThinFabricErrand.accept(dialog.getInteractionTarget(), text(dialog));
            case "thinRewardDetails":
                ThinFabricErrand.showRewardDetails(text(dialog));
                return true;
            case "thinHandIn":
                return ThinFabricErrand.showTurnInPicker(dialog, memoryMap);

            case "chainTokens":
                FishermanChain.writeTokens(memoryMap.get(MemKeys.LOCAL));
                return true;
            case "t2Prepare":
                return CaptainsFleet.prepareOffer();
            case "t2Accept":
                return CaptainsFleet.start(text(dialog));
            case "t2Search":
                CaptainsFleet.beginSearch();
                return true;
            case "t2Complete":
                return CaptainsFleet.complete(text(dialog));
            case "t2Buy":
                return CaptainsFleet.buyShip(text(dialog));
            case "t2Debrief":
                return SensorBuild.give(text(dialog));
            case "t3Prepare":
                return WoundedEpic.prepareOffer();
            case "t3Accept":
                return WoundedEpic.start(text(dialog));
            case "t3TradePrepare":
                return ReliquaryTrade.prepare();
            case "t3Complete":
                return WoundedEpic.complete(text(dialog));
            case "t3TradeHere":
                return ReliquaryTrade.isHere(getMarket(dialog));
            case "t3Met":
                ReliquaryTrade.met();
                return true;
            case "t3Haggle":
                ReliquaryTrade.haggle();
                return true;
            case "t3Trade":
                return ReliquaryTrade.trade(text(dialog));
            case "t3Done":
                ReliquaryTrade.finish(text(dialog));
                return true;
            case "legendaryReport":
                return LegendaryHunt.report(text(dialog));
            case "replaceShip":
                return ShipReplacement.buy(arg, text(dialog));

            case "rescueCastaway":
                return rescueCastaway(dialog);
            case "castawayEligible":
                return dialog != null && dialog.getInteractionTarget()
                        instanceof com.fs.starfarer.api.campaign.PlanetAPI planet
                        && Castaway.isEligible(planet);
            case "startCastaway":
                return dialog != null && dialog.getInteractionTarget()
                        instanceof com.fs.starfarer.api.campaign.PlanetAPI planet
                        && Castaway.start(planet);

            case "carryFisherProperty":
                FishingIntro.takeFisherProperty();
                if (dialog != null) TutorialWreck.retire(dialog.getInteractionTarget());
                return true;
            case "dropFisherProperty":
                FishingIntro.dropFisherProperty();
                return true;

            case "rollWork":
                return rollWork(memoryMap);
            case "takeWork":
                return takeWork(dialog);
            case "turnInWork":
                return FishermanQuest.showTurnInPicker(dialog, memoryMap);

            case "rumor":
                return FishingIntro.isComplete()
                        && FishRumors.isAvailable() && FishRumors.create() != null;
            case "showRumorIntel":
                return FishRumors.showCurrentIntel(text(dialog));
            case "hasRatingReport":
                return RatingBarEvent.getReport() != null;
            case "hearRatingReport":
                FishRumors.Saved report = RatingBarEvent.hearReport();
                MemoryAPI reportMemory = memoryMap.get(MemKeys.LOCAL);
                reportMemory.set(BAR_REPORT_READY, report != null, 0);
                reportMemory.set(BAR_REPORT, report, 0);
                setRumorTokens(reportMemory, report);
                return report != null;
            case "showRatingReportIntel":
                return FishRumors.showIntel((FishRumors.Saved) memoryMap.get(MemKeys.LOCAL)
                        .get(BAR_REPORT), text(dialog));
            case "showRatingReportMap":
                return showRatingReportMap(dialog, memoryMap);

            case "ackBycatch":
                FishermanBycatch.markExplained();
                return true;
            case "bycatchExplained":
                return FishermanBycatch.isExplained();
            case "longlinerEncountered":
                return LegendaryChases.wasEncountered(LonglinerShield.SPECIES);
            case "longlinerCaught":
                return LegendaryChases.isCaught(LonglinerShield.SPECIES);

            case "lampStop":
                return openLampStop(dialog);
            case "lampsOff":
                return putLampsOut();
            case "lampRefused":
                return chargeLampStanding(dialog, true);
            case "lampForgive":
                return forgiveLampStop(dialog);
            case "seizeFish":
                return seizeFish(dialog);

            case "kantaHasLegendary":
                return KantaTribute.has(arg);
            case "kantaGiftTokens":
                return KantaTribute.prepare(arg, memoryMap.get(MemKeys.LOCAL));
            case "kantaGiveLegendary":
                return KantaTribute.give(arg, getMarket(dialog), text(dialog));

            case "crabBarAvailable":
                return CrablobabBarPresence.isAvailable(dialog);
            case "showCrabPortrait":
                return CrablobabIdentity.show(dialog);
            case "crabBuy":
                return buyCrabWare(arg);
            case "crabPlay":
                return playCrabWare(arg);
            case "crabBuyBass":
                return CrabWares.buyFallbackBass();
            case "crabExplosivePending":
                return CrabWares.hasUnmentionedExplosiveUse();
            case "crabTooltip":
                return addCrabTooltip(dialog, arg, params.size() > 2 ? params.get(2).getString(memoryMap) : null);
            case "crabAcknowledgeExplosive":
                CrabWares.acknowledgeExplosiveUse();
                return true;
            case "crabBuyBackdrop":
                return CrabBackdrops.buy(getMarket(dialog));
            case "crabShowBackdrop":
                return showBackdrop(dialog);

            default:
                return false;
        }
    }

    protected boolean showIntroMap(InteractionDialogAPI dialog, String title) {
        FishingIntro.IntroIntel intel = new FishingIntro.IntroIntel();

        return QuestDialogMap.show(dialog, intel.getMapLocation(null),
                title == null ? "Target" : title,
                intel.getFishermanFaction(), intel.getIcon(), intel.getIntelTags(null));
    }

    protected boolean showWorkMap(InteractionDialogAPI dialog, String title) {
        FishermanQuest.Saved work = FishermanQuest.getActive();
        if (work == null) work = FishermanQuest.getOffer();
        if (work == null) return QuestDialogMap.hide(dialog);

        FishermanQuest.QuestIntel intel = new FishermanQuest.QuestIntel(work);
        return QuestDialogMap.show(dialog, intel.getMapLocation(null),
                title == null ? "Target" : title,
                intel.getFishermanFaction(), intel.getIcon(), intel.getIntelTags(null));
    }

    // A chain offer's target, before its intel exists: "t1", "t2", "t3" or "t3trade" names the quest.
    protected boolean showChainMap(InteractionDialogAPI dialog, String quest, String title) {
        BaseIntelPlugin intel;
        SectorEntityToken location;
        switch (quest == null ? "" : quest) {
            case "t1" -> {
                intel = new TreasureRumour.CompassIntel();
                location = TreasureRumour.getOfferMapLocation();
            }
            case "t2" -> {
                intel = new CaptainsFleet.CaptainIntel();
                location = CaptainsFleet.getOfferMapLocation();
            }
            case "t3" -> {
                intel = new WoundedEpic.WoundedIntel();
                location = WoundedEpic.getOfferMapLocation();
            }
            case "t3trade" -> {
                intel = new ReliquaryTrade.TradeIntel();
                location = ReliquaryTrade.getMarketEntity();
            }
            default -> {
                return QuestDialogMap.hide(dialog);
            }
        }

        return QuestDialogMap.show(dialog, location, title == null ? "Target" : title,
                Global.getSector().getFaction(FishermanConstants.FACTION), intel.getIcon(), intel.getIntelTags(null));
    }

    protected boolean showBackdrop(InteractionDialogAPI dialog) {
        if (dialog == null) return false;

        Backdrop scene = CrabBackdrops.getOffer(getMarket(dialog));
        if (scene == null) return false;

        AquariumTankPanel pane = new AquariumTankPanel(null, dialog);
        pane.setPreview(scene);

        dialog.getVisualPanel().showCustomPanel(AquariumTankScript.getPanelWidth(),
                AquariumTankScript.PANEL_HEIGHT, pane);

        return true;
    }

    protected boolean buyCrabWare(String wareName) {
        if (wareName == null) return false;

        try {
            return CrabWares.valueOf(wareName.trim().toUpperCase()).buy();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    protected boolean playCrabWare(String wareName) {
        if (wareName == null) return false;

        try {
            String sound = CrabWares.valueOf(wareName.trim().toUpperCase()).getCatchSound();
            if (sound == null) return false;

            CatchCelebration.playHook(sound);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    protected boolean addCrabTooltip(InteractionDialogAPI dialog, String optionId, String stock) {
        if (dialog == null || dialog.getOptionPanel() == null || optionId == null || stock == null) return false;

        if ("BACKDROP".equalsIgnoreCase(stock)) {
            Backdrop scene = CrabBackdrops.getOffer(getMarket(dialog));
            if (scene == null) return false;

            addCrabCostTooltip(dialog.getOptionPanel(), optionId,
                    "Aquarium backdrop: " + scene.getDisplayName() + ".",
                    CrabBackdrops.getCredits(scene), CrabBackdrops.getCrabs(scene));
            return true;
        }

        if ("BASS".equalsIgnoreCase(stock)) {
            addCrabCostTooltip(dialog.getOptionPanel(), optionId,
                    CrabWares.getFallbackBassDescription(), CrabWares.FALLBACK_CRAB_CREDITS,
                    CrabWares.FALLBACK_CRAB_CRABS);
            return true;
        }

        try {
            CrabWares ware = CrabWares.valueOf(stock.trim().toUpperCase());
            addCrabCostTooltip(dialog.getOptionPanel(), optionId, ware.description,
                    ware.credits, ware.crabs);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    protected void addCrabCostTooltip(OptionPanelAPI panel, Object optionId, String description,
                                      int credits, int crabs) {
        final String creditText = Misc.getDGSCredits(credits);
        final String crabText = crabs == 1 ? "1 crab" : crabs + " crabs";

        panel.addOptionTooltipAppender(optionId, new OptionPanelAPI.OptionTooltipCreator() {
            @Override
            public void createTooltip(TooltipMakerAPI tooltip, boolean hadOtherText) {
                tooltip.addPara(description, hadOtherText ? 10f : 0f);
                tooltip.addPara("Cost: %s and %s.", 10f, Misc.getTextColor(),
                        Misc.getHighlightColor(), creditText, crabText);
            }
        });
    }

    protected boolean sellTooltip(InteractionDialogAPI dialog, String optionId, String rarity) {
        if (dialog == null || optionId == null || rarity == null) return false;

        try {
            FishBuyer.addDescriptionTooltip(dialog, optionId, FishRarity.valueOf(rarity.trim().toUpperCase()));
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // Rows own the questions; this works out which of the visible ones fall on the current page.
    protected boolean prepareFisherQuestions(InteractionDialogAPI dialog, Map<String, MemoryAPI> memoryMap) {
        MemoryAPI local = memoryMap == null ? null : memoryMap.get(MemKeys.LOCAL);
        if (dialog == null || local == null) return false;

        List<RuleAPI> matched;
        listingFisherQuestions = true;
        try {
            matched = Global.getSector().getRules().getAllMatching(null, FISHER_QUESTIONS, dialog, memoryMap);
        } finally {
            listingFisherQuestions = false;
        }

        List<RuleAPI> questions = new ArrayList<>();
        for (RuleAPI rule : matched) {
            if (!rule.getOptions().isEmpty() && rule.getOptions().get(0).order < FISHER_ASK_NAV_ORDER) {
                questions.add(rule);
            }
        }
        // stable, as FireAll sorts the options it shows
        questions.sort(Comparator.comparingDouble(rule -> rule.getOptions().get(0).order));

        int lastPage = Math.max(0, (questions.size() - 1) / FISHER_ASK_PAGE_SIZE);
        int page = Math.max(0, Math.min(lastPage, local.getInt(FISHER_ASK_PAGE)));
        int first = page * FISHER_ASK_PAGE_SIZE;

        StringBuilder shown = new StringBuilder(",");
        for (int i = first; i < Math.min(questions.size(), first + FISHER_ASK_PAGE_SIZE); i++) {
            shown.append(questions.get(i).getId()).append(',');
        }

        local.set(FISHER_ASK_PAGE, page, 0);
        local.set(FISHER_ASK_SHOWN, shown.toString(), 0);
        local.set(FISHER_ASK_HAS_PREVIOUS, page > 0, 0);
        local.set(FISHER_ASK_HAS_NEXT, page < lastPage, 0);
        return true;
    }

    // a condition: the engine passes the id of the row being matched
    protected boolean isFisherQuestionOnPage(String ruleId, Map<String, MemoryAPI> memoryMap) {
        if (listingFisherQuestions) return true;

        MemoryAPI local = memoryMap == null ? null : memoryMap.get(MemKeys.LOCAL);
        String shown = local == null ? null : local.getString(FISHER_ASK_SHOWN);
        return shown != null && ruleId != null && shown.contains("," + ruleId + ",");
    }

    protected boolean highlightJobText(String ruleId, InteractionDialogAPI dialog,
                                       List<Token> params, Map<String, MemoryAPI> memoryMap) {
        if (memoryMap == null) return false;

        FishJob job = null;
        for (MemoryAPI memory : memoryMap.values()) {
            if (memory == null) continue;
            Object value = memory.get(FishJob.REF_KEY);
            if (!(value instanceof FishJob)) value = memory.get(CampedSpotJob.REF_KEY);
            if (value instanceof FishJob) {
                job = (FishJob) value;
                break;
            }
        }

        return job != null && highlightQuestText(ruleId, dialog, params, memoryMap,
                job.getAsks());
    }

    protected boolean highlightWorkText(String ruleId, InteractionDialogAPI dialog,
                                        List<Token> params, Map<String, MemoryAPI> memoryMap) {
        FishermanQuest.Saved work = FishermanQuest.getActive();
        if (work == null) work = FishermanQuest.getOffer();
        if (work == null || work.speciesId == null) return false;

        FishRequirement ask = new FishRequirement();
        ask.speciesId = work.speciesId;
        List<FishRequirement> asks = new ArrayList<>();
        asks.add(ask);

        return highlightQuestText(ruleId, dialog, params, memoryMap, asks);
    }

    protected boolean highlightIntroText(String ruleId, InteractionDialogAPI dialog,
                                         List<Token> params, Map<String, MemoryAPI> memoryMap) {
        FishingIntro.Target target = FishingIntro.getTarget();
        if (target == null) return false;

        List<FishRequirement> asks = new ArrayList<>();
        if (!target.anySpecies) {
            for (String speciesId : target.speciesIds) {
                FishRequirement ask = new FishRequirement();
                ask.speciesId = speciesId;
                asks.add(ask);
            }
        }

        return highlightQuestText(ruleId, dialog, params, memoryMap, asks);
    }

    protected boolean highlightQuestText(String ruleId, InteractionDialogAPI dialog,
                                         List<Token> params, Map<String, MemoryAPI> memoryMap,
                                         List<FishRequirement> asks) {
        com.fs.starfarer.api.campaign.TextPanelAPI panel = text(dialog);
        if (panel == null) return false;

        List<String> values = new ArrayList<>();
        for (int i = 1; i < params.size(); i++) {
            String value = params.get(i).getStringWithTokenReplacement(ruleId, dialog, memoryMap);
            if (value != null && !value.isEmpty()) values.add(value);
        }

        List<FishRequirement.RarityHighlight> rarity =
                new ArrayList<>(FishRequirement.getRarityHighlights(asks));
        for (FishRequirement.RarityHighlight entry :
                FishRequirement.getFishNameHighlights(values.toArray(new String[0]))) {
            boolean duplicate = false;
            for (FishRequirement.RarityHighlight existing : rarity) {
                if (existing.text.equals(entry.text)) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) rarity.add(entry);
        }

        com.fs.starfarer.api.util.Highlights highlights =
                QuestTextHighlights.create(values, rarity, Misc.getHighlightColor());
        if (highlights.getText().length > 0) panel.setHighlightsInLastPara(highlights);
        return true;
    }

    protected com.fs.starfarer.api.campaign.TextPanelAPI text(InteractionDialogAPI dialog) {
        return dialog == null ? null : dialog.getTextPanel();
    }

    protected boolean openLampStop(InteractionDialogAPI dialog) {
        CampaignFleetAPI patrol = getOtherFleet(dialog);
        if (patrol == null) return false;

        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        MemoryAPI mem = patrol.getMemoryWithoutUpdate();

        String factionId = mem.getString(LampPatrolResponse.FACTION_KEY);
        if (factionId == null && patrol.getFaction() != null) factionId = patrol.getFaction().getId();

        // read before record(), which is what moves this faction's ladder in this system on
        int rung = LampOffence.getRung(player, factionId);
        LampOffence.record(player, factionId);

        mem.set(LAMP_CONV, true, 0);
        mem.set(LAMP_RUNG, rung, 1f);
        mem.set(LAMP_FINE, LampOffence.FINE, 1f);
        mem.set(LAMP_FINE_TEXT, Misc.getWithDGS(LampOffence.FINE), 1f);
        mem.set(LAMP_WHERE, LampOffence.getClosestInhabitedName(player), 1f);
        mem.set(LAMP_HAUL, FishBuyer.hasAnything(), 1f);

        if (factionId != null) {
            LampOffence.applyRepLoss(factionId, LampOffence.REP_LOSS, text(dialog));
        }

        mem.set(LAMP_ALREADY_DARK, !SearchlightAbilityPlugin.isBreaching(), 0);
        return true;
    }

    protected boolean putLampsOut() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return false;

        AbilityPlugin lamps = player.getAbility(SearchlightAbilityPlugin.ABILITY_ID);
        if (lamps == null || !lamps.isActiveOrInProgress()) return false;

        lamps.deactivate();

        return true;
    }

    protected boolean chargeLampStanding(InteractionDialogAPI dialog, boolean refused) {
        CampaignFleetAPI patrol = getOtherFleet(dialog);
        if (patrol == null || patrol.getFaction() == null) return false;

        LampOffence.applyRepLoss(patrol.getFaction().getId(),
                refused ? LampOffence.REP_REFUSE : LampOffence.REP_LOSS, text(dialog));

        return true;
    }

    protected boolean forgiveLampStop(InteractionDialogAPI dialog) {
        CampaignFleetAPI patrol = getOtherFleet(dialog);
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (patrol == null || player == null || patrol.getFaction() == null) return false;

        LampOffence.forgive(player, patrol.getFaction().getId());
        return true;
    }

    protected boolean seizeFish(InteractionDialogAPI dialog) {
        int taken = FishCurrency.seizeAll();
        if (taken <= 0) return false;
        Achievements.complete(Achievements.CONFISCATED);

        com.fs.starfarer.api.campaign.TextPanelAPI panel = text(dialog);
        if (panel == null) return true;

        panel.setFontSmallInsignia();
        panel.addPara("Lost " + taken + Strings.X + " specimen" + (taken == 1 ? "" : "s"),
                Misc.getNegativeHighlightColor());
        panel.highlightLastInLastPara(taken + Strings.X, Misc.getHighlightColor());
        panel.setFontInsignia();

        return true;
    }

    protected MarketAPI getMarket(InteractionDialogAPI dialog) {
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();

        return target == null ? null : target.getMarket();
    }

    protected CampaignFleetAPI getOtherFleet(InteractionDialogAPI dialog) {
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();

        return target instanceof CampaignFleetAPI ? (CampaignFleetAPI) target : null;
    }

    protected void writeTokens(InteractionDialogAPI dialog, Map<String, MemoryAPI> memoryMap) {
        MemoryAPI local = memoryMap.get("local");
        if (local == null) return;

        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();

        FishermanIdentity.preparePortrait(getOtherFleet(dialog));

        local.set(DRIFT, FishermanIdentity.getDialogueBand(FishermanIdentity.getDrift(
                target == null ? null : target.getContainingLocation())), 0);

        int stage = FishingIntro.getStage();
        boolean targetMet = FishingIntro.isTargetMet();
        boolean deepHandoff = FishingIntro.isDeepHandoffPending();

        local.set(STAGE, stage, 0);
        local.set(CARRYING, FishingIntro.isCarryingFisherProperty(), 0);
        local.set(DEEP_HANDOFF, deepHandoff, 0);
        local.set(OUTFITTER, FishingIntro.isOutfitterOpen(), 0);
        local.set(LESSON_RUNG_OWNED, ShopLesson.isRungOwned(), 0);
        local.set(CAN_SKIP, FishingIntro.canSkip(), 0);

        String ratingPlanetName = Global.getSector().getMemoryWithoutUpdate()
                .getString(TutorialConstants.RATING_PLANET_NAME_KEY);
        local.set(RATING_PLANET_NAME, ratingPlanetName == null ? "" : ratingPlanetName, 0);
        local.set(RATING_PLANET_KNOWN,
                ratingPlanetName != null && !ratingPlanetName.isBlank(), 0);

        FishingIntro.Target rung = FishingIntro.getTarget();

        local.set(TARGET, FishingIntro.describeTarget(), 0);
        local.set(TARGET_MET, targetMet, 0);
        local.set(TARGET_WHERE, rung == null || rung.systemName == null ? "" : rung.systemName, 0);
        local.set(TARGET_POND, rung != null && rung.atPond, 0);
        local.set(TARGET_DEEP, rung != null && rung.needsDeepGear, 0);
        local.set(TARGET_SET, rung != null, 0);
        local.set(TARGET_PLACED, rung != null && rung.systemName != null, 0);
        boolean targetHere = rung != null && rung.systemId != null && target != null
                && target.getContainingLocation() != null
                && rung.systemId.equals(target.getContainingLocation().getId());

        local.set(TARGET_HERE, targetHere, 0);
        local.set(CONTINUITY_QUESTION_AVAILABLE,
                FishingIntro.isLightsLesson()
                        && !targetMet
                        && targetHere
                        && !deepHandoff
                        && !Global.getSector().getMemoryWithoutUpdate()
                        .getBoolean("$catchrelease_fisherAsked_fourJumps"), 0);

        local.set(SHELF, !FishermanShelf.getOffers(target).isEmpty(), 0);
        local.set(HAS_FISH, FishBuyer.hasAnything(), 0);
        local.set(SELL_COMMON, FishBuyer.countUpTo(FishRarity.COMMON) > 0, 0);
        local.set(SELL_UNCOMMON, FishBuyer.countUpTo(FishRarity.UNCOMMON) > 0, 0);
        local.set(SELL_RARE, FishBuyer.countUpTo(FishRarity.RARE) > 0, 0);
        local.set(SELL_EPIC, FishBuyer.countUpTo(FishRarity.EPIC) > 0, 0);
        local.set(SELL_COMMON_COLOR, rgba(FishRarity.COMMON.color), 0);
        local.set(SELL_UNCOMMON_COLOR, rgba(FishRarity.UNCOMMON.color), 0);
        local.set(SELL_RARE_COLOR, rgba(FishRarity.RARE.color), 0);
        local.set(SELL_EPIC_COLOR, rgba(FishRarity.EPIC.color), 0);
        local.set(RUMOR, FishingIntro.isComplete()
                && FishRumors.isAvailable(), 0);

        setRumorTokens(local, FishRumors.getActive());
        local.set(BYCATCH_PENDING, FishermanBycatch.isPending(), 0);
        FishermanChain.writeTokens(local);
        ThinFabricErrand.writeTokens(local);
        ShipReplacement.writeTokens(local);

        Backdrop scene = CrabBackdrops.getOffer(getMarket(dialog));

        local.set(CRAB_ANY, CrabWares.isAnythingLeft() || scene != null, 0);
        local.set(CRAB_EXPLOSIVE_TARGET, CrabWares.getLastExplosiveTarget(), 0);
        local.set(CRAB_CRAB_NAME, CrabWares.getFallbackBassName(), 0);
        local.set(CRAB_CRAB_PRICE, Misc.getDGSCredits(CrabWares.FALLBACK_CRAB_CREDITS), 0);
        local.set(CRAB_CRAB_CRAB_PRICE,
                CrabWares.FALLBACK_CRAB_CRABS == 1
                        ? "1 crab" : CrabWares.FALLBACK_CRAB_CRABS + " crabs", 0);
        local.set(CRAB_CRAB_AFFORD, CrabWares.canAffordFallbackBass(), 0);
        local.set(FISH_WELCOME, !FishingTaboo.isTaboo(getMarket(dialog)), 0);

        local.set(CRAB_BACKDROP, scene != null, 0);
        local.set(CRAB_BACKDROP_NAME, scene == null ? "" : scene.getDisplayName(), 0);
        local.set(CRAB_BACKDROP_PRICE,
                Misc.getDGSCredits(CrabBackdrops.getCredits(scene)), 0);
        local.set(CRAB_BACKDROP_CRABS, CrabBackdrops.getCrabs(scene), 0);
        local.set(CRAB_BACKDROP_AFFORD, CrabBackdrops.canAfford(scene), 0);

        for (CrabWares ware : CrabWares.values()) {
            String key = "$catchreleaseCrab" + Misc.ucFirst(ware.name().toLowerCase());

            local.set(key + "Owned", ware.isOwned(), 0);
            local.set(key + "Offered", ware.isOffered(), 0);
            local.set(key + "Afford", ware.canAfford(), 0);
            local.set(key + "Price", Misc.getDGSCredits(ware.credits), 0);
            local.set(key + "Crabs", ware.crabs, 0);
        }

        FishermanQuest.Saved work = FishermanQuest.getActive();

        local.set(WORK, work != null, 0);
        local.set(WORK_AVAILABLE, work == null && FishermanQuest.isAvailable(), 0);
        local.set(WORK_MET, work != null && FishermanQuest.isSatisfied(), 0);

        if (work != null) {
            setWorkTokens(work, local, memoryMap);
        }
    }

    // the form SetOptionColor and the other colour arguments parse from a memory String
    protected static String rgba(Color color) {
        return color.getRed() + "," + color.getGreen() + "," + color.getBlue() + "," + color.getAlpha();
    }

    protected boolean leaveEncounter(InteractionDialogAPI dialog) {
        if (dialog == null) return false;

        if (dialog.getPlugin() instanceof
                com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl fid) {
            fid.cleanUpBattle();
        }

        dialog.dismiss();

        return true;
    }

    protected boolean bribeHitman(InteractionDialogAPI dialog) {
        if (dialog == null || !(dialog.getInteractionTarget() instanceof CampaignFleetAPI fleet)) {
            return false;
        }

        return HarpoonHitman.acceptBribe(fleet);
    }

    protected boolean rescueCastaway(InteractionDialogAPI dialog) {
        if (dialog == null) return false;

        Castaway.rescue(dialog.getInteractionTarget());

        return true;
    }

    protected void setRumorTokens(MemoryAPI local, FishRumors.Saved rumor) {
        local.set(RUMOR_KIND, FishRumors.getKindId(rumor), 0);
        local.set(RUMOR_LEGENDARY, rumor == null || rumor.legendaryId == null ? "" : rumor.legendaryId, 0);
        local.set(RUMOR_LEGENDARY_COLOR, FishRarity.LEGENDARY.color, 0);
        local.set(RUMOR_SYSTEM, rumor == null ? "" : rumor.systemName, 0);
        local.set(RUMOR_STRANGER, FishRumors.getStrangerDisplayName(rumor), 0);
        local.set(RUMOR_RARITY, FishRumors.hasEffect(rumor, FishRumors.TYPE_RARITY), 0);
        local.set(RUMOR_LOOT, FishRumors.hasEffect(rumor, FishRumors.TYPE_LOOT), 0);
        local.set(RUMOR_OUTSIDER, FishRumors.hasEffect(rumor, FishRumors.TYPE_STRANGER), 0);
    }

    protected boolean showRatingReportMap(InteractionDialogAPI dialog, Map<String, MemoryAPI> memoryMap) {
        FishRumors.Saved report = (FishRumors.Saved) memoryMap.get(MemKeys.LOCAL).get(BAR_REPORT);
        if (FishRumors.isExpired(report)) return QuestDialogMap.hide(dialog);

        FishRumors.RumorIntel intel = new FishRumors.RumorIntel(report);
        return QuestDialogMap.show(dialog, intel.getMapLocation(null), intel.getName(),
                intel.getFactionForUIColors(), intel.getIcon(), intel.getIntelTags(null));
    }

    protected boolean rememberRatingPlanet(InteractionDialogAPI dialog) {
        MarketAPI market = getMarket(dialog);
        if (market == null || market.getName() == null) return false;

        Global.getSector().getMemoryWithoutUpdate()
                .set(TutorialConstants.RATING_PLANET_NAME_KEY, market.getName());

        return true;
    }

    protected boolean openPanel(InteractionDialogAPI dialog, Object panel) {
        if (dialog == null) return false;

        behind = dialog.getPlugin();

        if (panel instanceof FishShopDialog shop) {
            panelOpen = true;
            dialog.setPlugin(shop);
            shop.init(dialog);

            return true;
        }

        if (panel instanceof FishermanSurveyDialog counter) {
            panelOpen = true;
            dialog.setPlugin(counter);
            counter.init(dialog);

            return true;
        }

        return false;
    }

    protected void resume(InteractionDialogAPI dialog) {
        if (dialog == null || !panelOpen) return;

        panelOpen = false;

        dialog.setBackgroundDimAmount(
                catchrelease.campaign.fish.fisherman.FishermanConstants.DIALOG_DIM);

        dialog.showTextPanel();
        if (!PersonCard.rebuild(dialog, PersonCard.getActive(dialog))) dialog.showVisualPanel();
        dialog.setPromptText(PROMPT);

        if (behind != null) dialog.setPlugin(behind);

        dialog.getOptionPanel().clearOptions();

        com.fs.starfarer.api.impl.campaign.rulecmd.FireBest.fire(null, dialog,
                behind == null ? null : behind.getMemoryMap(), "CatchReleaseFisherResume");
    }

    protected boolean rollWork(Map<String, MemoryAPI> memoryMap) {
        MemoryAPI local = memoryMap == null ? null : memoryMap.get("local");
        if (local != null) local.set(WORK_ROLLED, false, 0);

        FishermanQuest.Saved offer = FishermanQuest.getOrRollOffer();
        if (offer == null) return false;

        if (local == null) return true;

        setWorkTokens(offer, local, memoryMap);
        local.set(WORK_ROLLED, true, 0);

        return true;
    }

    protected void setWorkTokens(FishermanQuest.Saved work, MemoryAPI local,
                                 Map<String, MemoryAPI> memoryMap) {
        local.set(WORK_FISH, FishermanQuest.describe(work), 0);
        local.set(WORK_WHERE, work.systemName, 0);
        local.set(WORK_PAY, Misc.getDGSCredits(work.credits), 0);
        local.set(WORK_POND, work.atPond, 0);

        RuleAPI instructions = Global.getSector().getRules().getBestMatching(null,
                work.atPond ? "CatchReleaseWorkPondInstructions"
                        : "CatchReleaseWorkLampInstructions", null, memoryMap);
        local.set(WORK_INSTRUCTIONS, instructions == null ? "" : instructions.pickText(), 0);
    }

    protected boolean takeWork(InteractionDialogAPI dialog) {
        FishermanQuest.Saved offer = FishermanQuest.getOffer();
        if (offer == null) return false;

        FishermanQuest.accept(offer, text(dialog));

        return true;
    }

    public static FishRarity parseRarity(String name) {
        if (name == null) return null;

        try {
            return FishRarity.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
