package catchrelease.campaign.fish.minigame;

import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.tackle.TackleEffects;
import catchrelease.campaign.fish.treasure.MinigameTreasure;
import catchrelease.campaign.fish.treasure.TreasureRarity;
import catchrelease.config.Setting;
import com.fs.starfarer.api.campaign.LocationAPI;

import java.util.ArrayList;
import java.util.List;

public class LessonMinigame extends FishingMinigame {

    public enum Step {

        BAR(1),
        CATCH(2),
        METER(3),
        CHEST(4),
        DONE(0);

        public final int number;

        Step(int number) {
            this.number = number;
        }
    }

    public enum Rule {

        BAR,
        CATCH,
        METER,
        CHEST,
        TELL,
        ESCAPE
    }

    public static final int STEPS = 4;
    public static final float CATCH_TIME = 2f;
    public static final float METER_GAIN = 0.12f;
    public static final float METER_CAP = 0.85f;
    public static final String BASICS_TITLE = "Catching fish";
    public static final String BASICS_NOTE = "This first catch cannot get away.";

    // the meter stops here until the tour ends, so the catch never lands mid-lesson
    protected final float cap;
    protected Step step = Step.BAR;
    protected boolean paused = true;
    protected boolean lifted;
    protected float inBar;
    protected float meterGoal;
    protected boolean golden;
    protected MinigameTreasure chest;

    public LessonMinigame(FishSpec fish, TackleEffects tackle, LocationAPI location, float lampTreasureMult) {
        super(fish, tackle, location, 0, lampTreasureMult);
        cap = Math.max(METER_CAP, progress);
        cannotLose = true;
        // rolled chests wait for step 4, the first of them is the chest it shows
        if (!hasEndlessTreasure()) {
            treasuresLeft += treasures.size();
            treasures.clear();
        }
    }

    @Override
    public void advance(float amount, boolean reeling) {
        if (step == Step.DONE) {
            super.advance(amount, reeling);
            return;
        }
        if (paused || state != State.RUNNING || amount <= 0f) return;
        amount *= multiplier(Setting.GAME_SPEED);

        timeTotal += amount;
        advanceBar(amount, reeling);

        switch (step) {
            case BAR -> {
                if (reeling) lifted = true;
                else if (lifted) show(Step.CATCH);
            }
            case CATCH -> {
                advanceFish(amount);
                if (isFishInBar()) inBar += amount;
                if (inBar >= CATCH_TIME) show(Step.METER);
            }
            case METER -> {
                advanceFish(amount);
                advanceProgress(amount);
                state = State.RUNNING;
                progress = Math.min(progress, cap);
                if (progress >= meterGoal) show(Step.CHEST);
            }
            default -> {
            }
        }
    }

    @Override
    public void addGoldenChest() {
        if (step == Step.DONE) super.addGoldenChest();
        else golden = true;
    }

    protected void show(Step next) {
        step = next;
        paused = true;
        if (next == Step.METER) meterGoal = Math.min(progress + METER_GAIN, cap);
        if (next == Step.CHEST) placeChest();
    }

    protected void placeChest() {
        if (golden) {
            super.addGoldenChest();
        } else if (treasures.isEmpty()) {
            MinigameTreasure rolled = spawnTreasure();
            treasures.add(rolled != null ? rolled : new MinigameTreasure(TreasureRarity.COMMON));
        }
        chest = treasures.get(0);
    }

    public void resume() {
        if (!paused) return;
        paused = false;
        if (step == Step.CHEST) step = Step.DONE;
    }

    public boolean isPaused() {
        return paused && step != Step.DONE && isRunning();
    }

    public Step getStep() {
        return step;
    }

    public MinigameTreasure getChest() {
        return chest;
    }

    public String getText(Step step) {
        return switch (step) {
            case BAR -> usesToggleLift()
                    ? "Click the %s to lift the catching bar. Click again and the bar sinks."
                    : "Hold the %s to lift the catching bar. Release it and the bar sinks.";
            case CATCH -> "The light is your catch. Keep it %s.";
            case METER -> "The %s fills while the catch is inside the bar and drains while it is outside. "
                    + "Fill it to land the catch.";
            case CHEST -> "Hold the chest inside the bar until its %s closes. "
                    + "You keep it only if you land the catch.";
            case DONE -> null;
        };
    }

    public String getHighlight(Step step) {
        return switch (step) {
            case BAR -> "left mouse button";
            case CATCH -> "inside the bar";
            case METER -> "catch meter";
            case CHEST -> "ring";
            case DONE -> null;
        };
    }

    public List<Rule> getRules() {
        List<Rule> rules = new ArrayList<>(List.of(Rule.BAR, Rule.CATCH, Rule.METER, Rule.CHEST));
        if (enabled(Setting.SHOW_TELLS)) rules.add(Rule.TELL);
        rules.add(Rule.ESCAPE);

        return rules;
    }

    public String getText(Rule rule) {
        return switch (rule) {
            case BAR -> usesToggleLift()
                    ? "Click to lift the catching bar. Click again to let it sink."
                    : "Hold the left mouse button to lift the catching bar. Release it to let the bar sink.";
            case CATCH -> "Keep the catch inside the bar.";
            case METER -> "The catch meter fills while the catch is inside the bar and drains while it is outside. "
                    + "Full lands the catch. Empty loses it.";
            case CHEST -> "Hold a treasure chest inside the bar until its ring closes. "
                    + "You keep it only if you land the catch.";
            case TELL -> "A small light slips off the catch toward where it is about to dash.";
            case ESCAPE -> "%s lets a catch go.";
        };
    }

    public String getHighlight(Rule rule) {
        return rule == Rule.ESCAPE ? "Escape" : null;
    }
}
