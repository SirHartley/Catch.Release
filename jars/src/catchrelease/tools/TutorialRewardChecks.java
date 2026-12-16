package catchrelease.tools;

import catchrelease.campaign.fish.data.FishLog;
import catchrelease.campaign.fish.data.FishLogEntry;
import catchrelease.campaign.fish.data.FishRanges;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.fisherman.FishRumors;
import catchrelease.campaign.fish.fisherman.chain.FishermanChain;
import catchrelease.campaign.fish.fisherman.chain.ThinFabricErrand;
import catchrelease.campaign.fish.fisherman.chain.TreasureRumour;
import catchrelease.campaign.fish.jobs.FishReward;
import catchrelease.campaign.fish.jobs.FishRewardRoller;
import catchrelease.campaign.fish.jobs.QuestRewards;
import catchrelease.campaign.fish.shop.FishRequirement;
import catchrelease.campaign.fish.shop.ShopLesson;
import catchrelease.campaign.fish.shop.ShopMarks;
import catchrelease.campaign.fish.shop.ShopPricing;
import catchrelease.campaign.fish.shop.ShopSchematics;
import catchrelease.campaign.fish.tackle.Tackle;
import catchrelease.campaign.fish.tackle.TackleManager;
import catchrelease.campaign.fish.tutorial.FishingIntro;
import catchrelease.campaign.fish.tutorial.TutorialConstants;
import catchrelease.helper.loading.FishSpecLoader;
import catchrelease.memory.TransientMemory;
import catchrelease.memory.upgrades.StatIds;
import catchrelease.memory.upgrades.UpgradeManager;
import catchrelease.memory.upgrades.UpgradeStat;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CharacterDataAPI;
import com.fs.starfarer.api.campaign.GenericPluginManagerAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.econ.EconomyAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.ListenerManagerAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.campaign.PersistentUIDataAPI;
import com.fs.starfarer.api.util.MutableValue;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static catchrelease.tools.FishingParityChecks.proxy;

// What steps 1 to 5 pay (docs/TUTORIAL.md): T1's start rewards and credits are each paid once, whichever of the
// accepted reply, the hand-in and a skip comes first, the lens never gates the chain, and the tutorial skip leaves
// a campaign owning what a played one owns, with T2 next. The thin fabric errand opens with T1 and rolls its rewards once.
public final class TutorialRewardChecks {

    private static final String SYSTEM_ID = "t1-test-system";

    private final Map<String, Object> data = new HashMap<>();
    private final Map<String, Object> memory = new HashMap<>();
    private final Set<String> abilities = new HashSet<>();
    private final MutableValue credits = new MutableValue(0f);
    private final UpgradeStat rung = new UpgradeStat();
    private final TransientMemory transientMemory = new TransientMemory();
    private FishRumors.Saved rumour;
    private int checks;

    public static void main(String[] args) throws Exception {
        if (Global.getSector() != null || Global.getSettings() != null) {
            throw new IllegalStateException("Run outside Starsector");
        }

        // enableFutureSkip logs a warning without LunaLib's settings file
        Logger.getRootLogger().setLevel(Level.OFF);
        TutorialRewardChecks checks = new TutorialRewardChecks();
        try {
            checks.install();
            checks.checkNeverBought();
            checks.checkBoughtBeforeCompass();
            checks.checkOwnedBeforeT1();
            checks.checkKnownRange();
            checks.checkSkip();
            checks.checkTutorialSkip();
            checks.checkThinFabricErrand();
        } finally {
            Global.setSector(null);
            Global.setSettings(null);
        }

        System.out.println("Tutorial reward checks: " + checks.checks + " passed");
    }

    private void checkNeverBought() {
        reset();
        FishermanChain.setStage(FishermanChain.Stage.T1_OFFERED);
        require(!TreasureRumour.equip(null), "equipped before T1 started");
        require(!isPaidAtStart() && credits() == 0, "start rewards paid before T1 started");

        FishermanChain.setStage(FishermanChain.Stage.T1_ACTIVE);
        require(TreasureRumour.equip(null), "accepted reply did not equip");
        require(isPaidAtStart(), "start rewards missing after the accepted reply");
        require(credits() == 0, "credits paid before the compass");
        String charted = chartedSpecies();
        require(charted != null && price().fish.couldBeSatisfiedBy(FishSpecLoader.getFishSpec(charted)),
                "range data does not pay the lens's fish price: " + charted);

        TreasureRumour.equip(null);
        require(chartedCount() == 1 && credits() == 0, "start rewards paid twice");

        require(TreasureRumour.complete(null), "hand-in refused");
        require(credits() == price().credits, "hand-in paid " + credits() + ", not the lens price");
        require(FishermanChain.isAt(FishermanChain.Stage.T1_DONE), "T1 not done at the hand-in");
        require(!rumour().held && rumour().duration == TreasureRumour.EXTENSION_DAYS,
                "rumour extension did not start at the hand-in");
        require(!TackleManager.isOwned(Tackle.GLITTER_LENS), "lens granted");

        require(!TreasureRumour.complete(null), "second hand-in accepted");
        TreasureRumour.skip(new ArrayList<>());
        require(credits() == price().credits && chartedCount() == 1, "paid again after T1 ended");

        TackleManager.own(Tackle.GLITTER_LENS);
        require(FishermanChain.isAt(FishermanChain.Stage.T1_DONE), "buying the lens after T1 moved the chain");
    }

    private void checkBoughtBeforeCompass() {
        reset();
        FishermanChain.setStage(FishermanChain.Stage.T1_ACTIVE);
        TreasureRumour.equip(null);
        TackleManager.own(Tackle.GLITTER_LENS);
        require(FishermanChain.isAt(FishermanChain.Stage.T1_ACTIVE), "buying the lens ended T1");

        require(TreasureRumour.complete(null), "hand-in refused with the lens owned");
        require(credits() == price().credits && chartedCount() == 1, "hand-in after buying paid the wrong rewards");
        require(FishermanChain.isAt(FishermanChain.Stage.T1_DONE), "T1 not done at the hand-in");
    }

    private void checkOwnedBeforeT1() {
        reset();
        TackleManager.own(Tackle.GLITTER_LENS);
        FishermanChain.setStage(FishermanChain.Stage.T1_ACTIVE);
        require(TreasureRumour.equip(null), "accepted reply did not run with the lens owned");
        require(chartedCount() == 0 && !isMarked() && credits() == 0, "start rewards paid for an owned lens");

        TreasureRumour.complete(null);
        require(credits() == price().credits, "owned lens lost the credit reward");
    }

    private void checkKnownRange() {
        reset();
        Set<Integer> fallbacks = new HashSet<>();
        for (FishSpec spec : FishSpecLoader.getAllFishSpecs()) {
            if (!price().fish.couldBeSatisfiedBy(spec)) continue;

            FishLog.unlockLocationData(spec.id);
            fallbacks.add(FishRewardRoller.creditPayout(
                    Math.round(QuestRewards.rangeDataValue(spec) / FishRewardRoller.CREDIT_PAYOUT_MULT)));
        }
        int known = chartedCount();

        FishermanChain.setStage(FishermanChain.Stage.T1_ACTIVE);
        TreasureRumour.equip(null);
        require(chartedCount() == known, "known range charted again");
        require(fallbacks.contains(credits()), "known range paid " + credits() + ", not a fallback in " + fallbacks);
    }

    private void checkSkip() {
        reset();
        FishermanChain.setStage(FishermanChain.Stage.T1_OFFERED);
        List<FishReward.Receipt> receipts = new ArrayList<>();
        TreasureRumour.skip(receipts);
        require(isPaidAtStart() && credits() == price().credits, "skip before T1 did not pay everything");
        require(!rumour().held, "skip left the rumour held");

        reset();
        FishermanChain.setStage(FishermanChain.Stage.T1_ACTIVE);
        TreasureRumour.equip(null);
        TreasureRumour.skip(new ArrayList<>());
        require(chartedCount() == 1 && credits() == price().credits, "skip after the accepted reply paid twice");
    }

    private void checkTutorialSkip() {
        reset();
        data.put(FishRumors.ACTIVE_KEY, new ArrayList<>());
        abilities.clear();
        FishermanChain.setStage(FishermanChain.Stage.NONE);
        memory.put(TutorialConstants.STAGE_KEY, FishingIntro.UNSTARTED);

        FishingIntro.skip(null);
        require(abilities.contains(TutorialConstants.ROD)
                && abilities.containsAll(List.of(TutorialConstants.DEEP_GEAR)), "skip left out tutorial gear");
        require(ShopLesson.isRungOwned(), "skip left out the harpoon charge tier");
        require(FishingIntro.isComplete(), "skip did not graduate");

        int lessons = TutorialConstants.FREE_COMMONS;
        for (int count : TutorialConstants.GRADUATION_CHARTS) lessons += count;
        int t1Credits = credits() - price().credits;
        require(chartedCount() == lessons + 1 || chartedCount() == lessons && t1Credits > 0,
                "skip charted " + chartedCount() + " ranges for " + lessons + " lesson charts and T1's");
        require(ShopSchematics.has(Tackle.GLITTER_LENS) && isMarked() && t1Credits >= 0,
                "skip left out T1's rewards");
        require(!TackleManager.isOwned(Tackle.GLITTER_LENS), "skip granted the lens");
        require(FishermanChain.isAt(FishermanChain.Stage.T1_DONE), "T2 is not the next offer after a skip");
        require(FishRumors.getActiveRumors().isEmpty(), "skip left a T1 rumour");

        int paid = credits();
        int charted = chartedCount();
        FishingIntro.skip(null);
        require(credits() == paid && rung.level == 1, "a second skip paid T1 or the tier again");
        require(chartedCount() >= charted, "a second skip lost charts");
    }

    private boolean isPaidAtStart() {
        return ShopSchematics.has(Tackle.GLITTER_LENS) && chartedCount() == 1 && isMarked();
    }

    private boolean isMarked() {
        return ShopMarks.isMarkedTackle(Tackle.GLITTER_LENS);
    }

    private String chartedSpecies() {
        for (FishLogEntry entry : FishLog.getEntries()) {
            if (entry.locationDataUnlocked) return entry.speciesId;
        }
        return null;
    }

    private int chartedCount() {
        int count = 0;
        for (FishLogEntry entry : FishLog.getEntries()) {
            if (entry.locationDataUnlocked) count++;
        }
        return count;
    }

    private ShopPricing.Price price() {
        return ShopPricing.getPrice(Tackle.GLITTER_LENS);
    }

    private int credits() {
        return Math.round(credits.get());
    }

    private FishRumors.Saved rumour() {
        return rumour;
    }

    // a fresh campaign with the gear a player has at T1 and a held loot rumour in the target system
    private void checkThinFabricErrand() {
        reset();
        FishermanChain.setStage(FishermanChain.Stage.NONE);
        require(!ThinFabricErrand.isOpen() && !ThinFabricErrand.prepareOffer(null), "errand offered before T1");

        FishermanChain.setStage(FishermanChain.Stage.T1_OFFERED);
        require(ThinFabricErrand.prepareOffer(null), "errand not offered beside T1");
        List<FishReward> rolled = new ArrayList<>(ThinFabricErrand.get(false).rewards);
        require(!rolled.isEmpty(), "errand rolled no rewards");
        ThinFabricErrand.prepareOffer(null);
        require(rolled.equals(ThinFabricErrand.get(false).rewards), "reopening the offer rerolled its rewards");

        require(ThinFabricErrand.accept(null, null), "accept refused");
        require(ThinFabricErrand.isActive() && !ThinFabricErrand.isOffered(), "accepted errand still offered");
        require(rolled.equals(ThinFabricErrand.get(false).rewards), "accepting rerolled the rewards");
        require(!ThinFabricErrand.accept(null, null), "errand accepted twice");

        reset();
        FishermanChain.setStage(FishermanChain.Stage.T1_DONE);
        require(ThinFabricErrand.isOffered(), "errand not offered after T1 or the tutorial skip");
    }

    private void reset() {
        Object payments = data.get(ShopPricing.PAYMENTS_KEY);
        Object pins = data.get(FishRanges.PIN_KEY);
        data.clear();
        if (payments != null) data.put(ShopPricing.PAYMENTS_KEY, payments);
        data.put(FishRanges.PIN_KEY, pins);
        credits.set(0f);
        rung.level = 0;
        abilities.add(StatIds.ROD_ABILITY);
        abilities.add(StatIds.LAMPS_ABILITY);
        abilities.add(StatIds.HARPOON_ABILITY);

        FishermanChain.Saved saved = FishermanChain.get(true);
        saved.systemId = SYSTEM_ID;
        saved.systemName = "test star system";

        rumour = new FishRumors.Saved();
        rumour.systemId = SYSTEM_ID;
        rumour.kindId = FishRumors.Kind.LOOT.id;
        rumour.held = true;
        List<FishRumors.Saved> active = new ArrayList<>();
        active.add(rumour);
        data.put(FishRumors.ACTIVE_KEY, active);

        FishRequirement fish = price() == null ? null : price().fish;
        require(fish != null, "the lens has no fish price with T1's gear");
    }

    private void install() throws Exception {
        JSONArray fish = spreadsheet("data/campaign/fish.csv");
        Global.setSettings(proxy(SettingsAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getMergedSpreadsheetDataForMod" -> fish;
            case "getColor" -> Color.YELLOW;
            case "getFloat" -> 1f;
            case "getInt" -> 1;
            case "getBoolean", "isDevMode" -> false;
            case "getCurrentState" -> GameState.CAMPAIGN;
            // enableFutureSkip reads LunaLib's common file and logs a failure; there is none here
            default -> throw new UnsupportedOperationException(method.getName());
        }));

        MemoryAPI sectorMemory = proxy(MemoryAPI.class, (self, method, args) -> switch (method.getName()) {
            case "get" -> memory.get(args[0]);
            case "contains" -> memory.containsKey(args[0]);
            case "getBoolean" -> Boolean.TRUE.equals(memory.get(args[0]));
            case "getInt" -> memory.get(args[0]) instanceof Integer value ? value : 0;
            case "set" -> { memory.put((String) args[0], args[1]); yield null; }
            case "unset" -> { memory.remove(args[0]); yield null; }
            default -> throw new AssertionError(method);
        });
        CharacterDataAPI character = proxy(CharacterDataAPI.class, (self, method, args) -> switch (method.getName()) {
            case "addAbility" -> { abilities.add((String) args[0]); yield null; }
            case "getMemoryWithoutUpdate" -> sectorMemory;
            default -> throw new AssertionError(method);
        });
        PersistentUIDataAPI ui = proxy(PersistentUIDataAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getAbilitySlotsAPI" -> null;
            default -> throw new AssertionError(method);
        });
        IntelManagerAPI intel = proxy(IntelManagerAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getIntel", "getCommQueue" -> List.of();
            case "hasIntel", "hasIntelQueued" -> false;
            case "queueIntel" -> null;
            default -> throw new AssertionError(method);
        });
        CargoAPI cargo = proxy(CargoAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getCredits" -> credits;
            case "getQuantity" -> 0f;
            default -> throw new AssertionError(method);
        });
        CampaignFleetAPI fleet = proxy(CampaignFleetAPI.class, (self, method, args) -> switch (method.getName()) {
            case "hasAbility" -> abilities.contains(args[0]);
            case "getAbility" -> null;
            case "getCargo" -> cargo;
            default -> throw new AssertionError(method);
        });
        StarSystemAPI system = proxy(StarSystemAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getId", "getBaseName" -> SYSTEM_ID;
            case "hasTag" -> false;
            case "getLocation" -> new Vector2f();
            default -> throw new AssertionError(method);
        });
        MarketAPI colony = proxy(MarketAPI.class, (self, method, args) -> switch (method.getName()) {
            case "isInEconomy" -> true;
            case "isPlanetConditionMarketOnly" -> false;
            case "getSize" -> 3;
            case "getStarSystem" -> system;
            case "getLocationInHyperspace" -> new Vector2f();
            default -> throw new AssertionError(method);
        });
        EconomyAPI economy = proxy(EconomyAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getMarkets" -> List.of(colony);
            default -> throw new AssertionError(method);
        });
        GenericPluginManagerAPI plugins = proxy(GenericPluginManagerAPI.class, (self, method, args) -> switch (method.getName()) {
            case "hasPlugin" -> true;
            case "getPluginsOfClass" -> List.of(transientMemory);
            default -> throw new AssertionError(method);
        });
        ListenerManagerAPI listeners = proxy(ListenerManagerAPI.class, (self, method, args) -> switch (method.getName()) {
            case "removeListenerOfClass" -> null;
            default -> throw new AssertionError(method);
        });
        CampaignClockAPI clock = proxy(CampaignClockAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getTimestamp" -> 0L;
            case "getElapsedDaysSince" -> 0f;
            default -> throw new AssertionError(method);
        });
        List<StarSystemAPI> systems = List.of(system);
        Global.setSector(proxy(SectorAPI.class, (self, method, args) -> switch (method.getName()) {
            case "getPersistentData" -> data;
            case "getMemoryWithoutUpdate" -> sectorMemory;
            case "getGenericPlugins" -> plugins;
            case "getPlayerFleet" -> fleet;
            case "getStarSystems" -> systems;
            case "getEconomy" -> economy;
            case "getListenerManager" -> listeners;
            case "getClock" -> clock;
            case "getCharacterData" -> character;
            case "getUIData" -> ui;
            case "getIntelManager" -> intel;
            case "isExtMode" -> false;
            default -> throw new AssertionError(method);
        }));

        Map<String, Set<String>> pins = new HashMap<>();
        for (FishSpec spec : FishSpecLoader.getAllFishSpecs()) pins.put(spec.id, Set.of(SYSTEM_ID));
        data.put(FishRanges.PIN_KEY, pins);

        rung.id = ShopLesson.STAT_ID;
        rung.maxLevel = 4;
        UpgradeManager upgrades = new UpgradeManager();
        upgrades.levelMap.put(rung.id, rung);
        memory.put(UpgradeManager.MEMORY_ID, upgrades);
    }

    private static JSONArray spreadsheet(String file) throws Exception {
        List<List<FishCsv.Cell>> rows = FishCsv.parse(Files.readString(Path.of(file)));
        List<FishCsv.Cell> header = rows.get(0);
        JSONArray array = new JSONArray();
        for (List<FishCsv.Cell> row : rows.subList(1, rows.size())) {
            if (row.size() != header.size() || row.get(0).value().startsWith("#")) continue;
            JSONObject entry = new JSONObject();
            for (int i = 0; i < row.size(); i++) {
                if (!row.get(i).value().isEmpty()) entry.put(header.get(i).value(), row.get(i).value());
            }
            array.put(entry);
        }
        return array;
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
