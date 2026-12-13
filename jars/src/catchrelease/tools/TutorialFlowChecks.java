package catchrelease.tools;

import catchrelease.campaign.fish.jobs.fleet.FleetQuest;
import catchrelease.campaign.fish.jobs.fleet.FleetQuestType;
import catchrelease.campaign.fish.shop.ShopEntry;
import catchrelease.campaign.fish.shop.ShopGroup;
import catchrelease.campaign.fish.shop.ShopLesson;
import catchrelease.campaign.fish.tutorial.FishingIntro;
import catchrelease.campaign.fish.tutorial.TutorialConstants;
import catchrelease.memory.upgrades.UpgradeManager;
import catchrelease.memory.upgrades.UpgradeStat;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class TutorialFlowChecks {

    private static final int[] STAGES = {
            FishingIntro.UNSTARTED, FishingIntro.POINTED, FishingIntro.RODDED, FishingIntro.LIGHTS,
            FishingIntro.OUTFITTER, FishingIntro.CHARTS, FishingIntro.DONE
    };

    private final Map<String, Object> memory = new HashMap<>();
    private final Map<String, Object> persistent = new HashMap<>();
    private final Set<String> abilities = new HashSet<>();
    private final UpgradeStat rung = new UpgradeStat();
    private int checks;

    private TutorialFlowChecks() {
        rung.id = ShopLesson.STAT_ID;
        rung.maxLevel = 5;

        UpgradeManager upgrades = new UpgradeManager();
        upgrades.levelMap.put(rung.id, rung);
        memory.put(UpgradeManager.MEMORY_ID, upgrades);
    }

    public static void main(String[] args) {
        SectorAPI original = Global.getSector();
        TutorialFlowChecks checks = new TutorialFlowChecks();

        try {
            Global.setSector(checks.createSector());
            checks.checkStageValues();
            checks.checkGates();
            checks.checkFleetQuestGate();
            checks.checkShelves();
            checks.checkOutfitterLesson();
            checks.checkShopSteps();
            checks.checkMinigameLesson();
        } finally {
            Global.setSector(original);
        }

        System.out.println("Tutorial flow checks: " + checks.checks + " passed");
    }

    // saves that graduated before the reorder stay graduated
    private void checkStageValues() {
        require(FishingIntro.DONE == 6, "DONE changed value");
        for (int i = 1; i < STAGES.length; i++) {
            require(STAGES[i - 1] < STAGES[i], "Stages out of order at " + STAGES[i]);
        }
    }

    // the gates table of docs/TUTORIAL.md, step by step
    private void checkGates() {
        for (int stage : STAGES) {
            setStage(stage);
            boolean afterStepThree = stage >= FishingIntro.CHARTS;

            gate(stage, "fishermen point the way", FishingIntro.isPointed(), stage >= FishingIntro.POINTED);
            gate(stage, "rod lesson underway", FishingIntro.isUnderway(), stage >= FishingIntro.RODDED);
            gate(stage, "step 2", FishingIntro.isLightsLesson(), stage == FishingIntro.LIGHTS);
            gate(stage, "step 3", FishingIntro.isOutfitterLessonOpen(), stage == FishingIntro.OUTFITTER);
            gate(stage, "whole outfitter", FishingIntro.isOutfitterOpen(), afterStepThree);
            gate(stage, "jobs, fleet quests and distress calls", FishingIntro.isOpenForWork(), afterStepThree);
            gate(stage, "graduation content", FishingIntro.isComplete(), stage >= FishingIntro.DONE);
        }
    }

    private void checkFleetQuestGate() {
        for (int stage : STAGES) {
            setStage(stage);
            List<String> errors = new ArrayList<>();

            require(FleetQuest.startOn(null, FleetQuestType.CLAIM_ASSAY, errors::add) == null,
                    "Fleet quest started without a giver");
            require(errors.size() == 1, "Expected one failure at stage " + stage + ", got " + errors);

            boolean gated = errors.get(0).contains("outfitter lesson");
            gate(stage, "fleet quest start", !gated, stage >= FishingIntro.CHARTS);
        }
    }

    // shelves follow the gear the fleet owns; the tutorial no longer hides any
    private void checkShelves() {
        for (int stage : STAGES) {
            setStage(stage);

            abilities.clear();
            require(!ShopGroup.HARPOON.isUnlocked(), "Harpoon shelf open without the harpoon at stage " + stage);

            abilities.add(ShopGroup.HARPOON.needsAbility);
            require(ShopGroup.HARPOON.isUnlocked(), "Harpoon shelf hidden with the harpoon at stage " + stage);
        }

        abilities.clear();
    }

    private void checkOutfitterLesson() {
        for (int stage : STAGES) {
            setStage(stage);
            rung.level = 0;

            require(!FishingIntro.startOutfitterLesson() || stage == FishingIntro.LIGHTS,
                    "Outfitter lesson started from stage " + stage);
            require(FishingIntro.getStage() == stage, "Refused lesson start moved stage " + stage);

            require(!FishingIntro.giveCharts(null), "Step 3 ended without the rung at stage " + stage);
            require(FishingIntro.getStage() == stage, "Refused step 4 moved stage " + stage);

            if (stage == FishingIntro.OUTFITTER) continue;

            rung.level = 1;
            require(!FishingIntro.giveCharts(null), "Step 4 started outside step 3 at stage " + stage);
            require(FishingIntro.getStage() == stage, "Refused step 4 moved stage " + stage);
        }

        setStage(FishingIntro.LIGHTS);
        require(!FishingIntro.startOutfitterLesson(), "Outfitter lesson started without a step 2 catch");
        require(FishingIntro.getStage() == FishingIntro.LIGHTS, "Lesson start without a catch moved the stage");

        setStage(FishingIntro.OUTFITTER);
        require(FishingIntro.createShopLesson().isFree(), "Lesson charged with no step 2 catch aboard");
    }

    private void checkShopSteps() {
        ShopLesson lesson = new ShopLesson(null);
        String row = lesson.getKey();
        rung.level = 0;

        require(lesson.getStep(ShopEntry.Kind.TACKLE, null, null) == ShopLesson.Step.OPEN_TAB, "Tab step");
        require(lesson.getStep(ShopEntry.Kind.UPGRADE, ShopGroup.SEARCHLIGHTS, null) == ShopLesson.Step.OPEN_SHELF,
                "Shelf step");
        require(lesson.getStep(ShopEntry.Kind.UPGRADE, ShopLesson.SHELF, null) == ShopLesson.Step.PICK_ROW,
                "Row step");
        require(lesson.getStep(ShopEntry.Kind.UPGRADE, ShopLesson.SHELF, row) == ShopLesson.Step.BUY, "Buy step");
        require(!lesson.isOwned(), "Rung owned before purchase");

        rung.level = 1;
        require(lesson.isOwned() && ShopLesson.isRungOwned(), "Purchase not seen");
        require(lesson.getStep(ShopEntry.Kind.TACKLE, null, null) == ShopLesson.Step.LEAVE,
                "Leave step lost after browsing away");

        rung.level = 0;
        require(!lesson.isOwned(), "Undo left the rung owned");
        require(lesson.getStep(ShopEntry.Kind.UPGRADE, ShopLesson.SHELF, row) == ShopLesson.Step.BUY,
                "Undo did not return to the buy step");
    }

    // first catch with the rig, never after the skip, which jumps to DONE
    private void checkMinigameLesson() {
        memory.remove(TutorialConstants.MINIGAME_LESSON_KEY);
        for (int stage : STAGES) {
            setStage(stage);
            gate(stage, "Minigame lesson", FishingIntro.isMinigameLessonDue(),
                    stage >= FishingIntro.RODDED && stage < FishingIntro.DONE);
        }

        FishingIntro.finishMinigameLesson();
        for (int stage : STAGES) {
            setStage(stage);
            gate(stage, "Seen minigame lesson", FishingIntro.isMinigameLessonDue(), false);
        }
        memory.remove(TutorialConstants.MINIGAME_LESSON_KEY);
    }

    private void gate(int stage, String name, boolean actual, boolean expected) {
        require(actual == expected, name + " is " + (actual ? "open" : "closed") + " at stage " + stage);
    }

    private void setStage(int stage) {
        memory.put(TutorialConstants.STAGE_KEY, stage);
        persistent.remove(TutorialConstants.TARGET_KEY);
    }

    private SectorAPI createSector() {
        MemoryAPI sectorMemory = proxy(MemoryAPI.class, (self, method, values) -> switch (method.getName()) {
            case "getInt" -> memory.get(values[0]) instanceof Integer value ? value : 0;
            case "getBoolean" -> Boolean.TRUE.equals(memory.get(values[0]));
            case "getString" -> memory.get(values[0]) instanceof String value ? value : null;
            case "get" -> memory.get(values[0]);
            case "contains" -> memory.containsKey(values[0]);
            case "set" -> memory.put((String) values[0], values[1]);
            case "unset" -> memory.remove(values[0]);
            default -> throw new AssertionError(method);
        });
        CampaignFleetAPI player = proxy(CampaignFleetAPI.class, (self, method, values) -> {
            if (method.getName().equals("hasAbility")) return abilities.contains(values[0]);
            throw new AssertionError(method);
        });

        return proxy(SectorAPI.class, (self, method, values) -> switch (method.getName()) {
            case "getMemoryWithoutUpdate" -> sectorMemory;
            case "getPersistentData" -> persistent;
            case "getPlayerFleet" -> player;
            default -> throw new AssertionError(method);
        });
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
