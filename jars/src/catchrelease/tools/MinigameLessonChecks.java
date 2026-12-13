package catchrelease.tools;

import catchrelease.campaign.fish.data.FishMotion;
import catchrelease.campaign.fish.data.FishRarity;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.minigame.LessonMinigame;
import catchrelease.campaign.fish.minigame.LessonMinigame.Step;
import catchrelease.campaign.fish.tackle.TackleEffects;
import catchrelease.campaign.fish.treasure.MinigameTreasure;
import com.fs.starfarer.api.campaign.StarSystemAPI;

public final class MinigameLessonChecks {

    private static final float FRAME = 1f / 60f;

    private static int checks;

    private static final class Lesson extends LessonMinigame {

        boolean covered;

        Lesson(FishSpec fish, StarSystemAPI system) {
            super(fish, TackleEffects.NONE, system, 1f);
        }

        @Override
        public boolean covers(float position) {
            return covered;
        }
    }

    public static void main(String[] args) {
        try (var env = new FishingParityChecks.Environment()) {
            for (int seed = 0; seed < 32; seed++) tour(new Lesson(spec("lesson_fish"), env.system));
            golden(new Lesson(spec("lesson_fish"), env.system));
            endless(new Lesson(spec("lantern_jack"), env.system));
        }
        System.out.println("Minigame lesson: " + checks + " checks passed");
    }

    private static void tour(Lesson lesson) {
        float start = lesson.getProgress();
        require(lesson.isCannotLose(), "Lesson catch can be lost");
        require(lesson.getStep() == Step.BAR && lesson.isPaused(), "Lesson does not open paused on the bar");
        require(lesson.getTreasures().isEmpty(), "Chest on the track before step 4");

        float bar = lesson.getBarPosition();
        run(lesson, 2f, true);
        require(lesson.getBarPosition() == bar && lesson.getTimeTotal() == 0f, "Bar moved while paused");

        float fish = lesson.getFishPosition();
        lesson.resume();
        run(lesson, 0.5f, true);
        require(lesson.getStep() == Step.BAR && !lesson.isPaused(), "Step 1 ended before release");
        require(lesson.getBarPosition() > bar, "Bar did not lift in step 1");
        require(lesson.getFishPosition() == fish && lesson.getProgress() == start, "Catch or meter moved in step 1");
        run(lesson, FRAME, false);
        require(lesson.getStep() == Step.CATCH && lesson.isPaused(), "Release did not open step 2");

        fish = lesson.getFishPosition();
        run(lesson, 1f, false);
        require(lesson.getFishPosition() == fish, "Catch moved while paused");
        lesson.resume();
        run(lesson, 5f, false);
        require(lesson.getStep() == Step.CATCH, "Step 2 ended without the catch in the bar");
        lesson.covered = true;
        run(lesson, 1f, false);
        lesson.covered = false;
        run(lesson, 1f, false);
        lesson.covered = true;
        run(lesson, LessonMinigame.CATCH_TIME - 1f + 2f * FRAME, false);
        require(lesson.getStep() == Step.METER && lesson.isPaused(), "Two seconds in the bar did not open step 3");
        require(lesson.getProgress() == start, "Meter moved before step 3");

        lesson.resume();
        lesson.covered = false;
        run(lesson, 60f, false);
        require(lesson.isRunning() && lesson.getStep() == Step.METER, "Empty meter ended the lesson catch");
        lesson.covered = true;
        run(lesson, 60f, false);
        require(lesson.getStep() == Step.CHEST && lesson.isPaused(), "Meter gain did not open step 4");
        require(lesson.getProgress() <= Math.max(LessonMinigame.METER_CAP, start), "Meter passed the lesson cap");
        MinigameTreasure chest = lesson.getChest();
        require(chest != null && lesson.getTreasures().contains(chest), "Step 4 put no chest on the track");

        lesson.resume();
        require(lesson.getStep() == Step.DONE && !lesson.isPaused(), "Continue on step 4 did not end the tour");
        run(lesson, 120f, false);
        require(lesson.isCaught(), "Catch did not land after the tour");
        require(lesson.getTakenTreasures().contains(chest), "Held chest not taken");
    }

    private static void golden(Lesson lesson) {
        lesson.addGoldenChest();
        require(lesson.getTreasures().isEmpty(), "Quest chest on the track before step 4");
        lesson.resume();
        run(lesson, 0.2f, true);
        run(lesson, FRAME, false);
        lesson.resume();
        lesson.covered = true;
        run(lesson, LessonMinigame.CATCH_TIME + FRAME, false);
        lesson.resume();
        run(lesson, 60f, false);
        require(lesson.getStep() == Step.CHEST && lesson.getChest().golden, "Step 4 did not show the quest chest");
    }

    private static void endless(Lesson lesson) {
        require(lesson.getTreasures().size() == 2, "Endless treasure held back");
        lesson.resume();
        run(lesson, 0.2f, true);
        run(lesson, FRAME, false);
        lesson.resume();
        lesson.covered = true;
        run(lesson, LessonMinigame.CATCH_TIME + FRAME, false);
        lesson.resume();
        run(lesson, 60f, false);
        require(lesson.getStep() == Step.CHEST && lesson.getTreasures().contains(lesson.getChest()),
                "Step 4 did not light a track chest");
    }

    private static void run(Lesson lesson, float seconds, boolean reeling) {
        for (float t = 0f; t < seconds; t += FRAME) lesson.advance(FRAME, reeling);
    }

    private static FishSpec spec(String id) {
        FishSpec fish = new FishSpec();
        fish.id = id;
        fish.rarity = FishRarity.COMMON;
        fish.motion = FishMotion.SMOOTH;
        fish.difficulty = 20f;
        fish.motionSpeed = fish.restlessness = fish.progressRateMult = fish.escapeRateMult = 1f;
        return fish;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
