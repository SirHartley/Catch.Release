package catchrelease.campaign.fish.minigame;

import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.campaign.fish.minigame.LessonMinigame.Rule;
import catchrelease.campaign.fish.minigame.LessonMinigame.Step;
import catchrelease.config.Setting;
import catchrelease.helper.loading.SpriteLoader;
import catchrelease.rendering.helper.Disc;
import catchrelease.rendering.helper.RoundedBorder;
import catchrelease.ui.UiKit;
import catchrelease.ui.UiTour;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.List;

public class LessonOverlay {

    protected static final float WIDTH = FishConstants.MINIGAME_PANEL_WIDTH;
    protected static final float HEIGHT = FishConstants.MINIGAME_PANEL_HEIGHT;
    protected static final float TRACK_X = (WIDTH - FishConstants.MINIGAME_TRACK_WIDTH
            - FishConstants.MINIGAME_METER_GAP - FishConstants.MINIGAME_METER_WIDTH) / 2f;
    protected static final float TRACK_Y = (HEIGHT - FishConstants.MINIGAME_TRACK_HEIGHT) / 2f;
    protected static final float DRESS = FishConstants.MINIGAME_BORDER_INSET + FishConstants.MINIGAME_BORDER_SPACING;
    protected static final float GAP = FishConstants.MINIGAME_RESULT_GAP;
    protected static final float STEP_Y = 199f;
    protected static final float BASICS_WIDTH = 300f;
    protected static final float TEXT_X = 9f;
    protected static final float GLYPH_WIDTH = 24f;
    protected static final float ROW_GAP = 8f;
    protected static final float ROW_SPACING = 12f;
    protected static final float BOTTOM = 9f;
    protected static final float TEXT_LEFT = TEXT_X + GLYPH_WIDTH + ROW_GAP;
    protected static final float TEXT_WIDTH = BASICS_WIDTH - TEXT_LEFT - TEXT_X - 1f;
    // body text ink starts this far below its line top, glyphs start on it
    protected static final float INK = 4f;

    protected final LessonMinigame lesson;
    protected CustomPanelAPI frame;
    protected CustomPanelAPI basics;
    protected CustomPanelAPI tour;
    protected Step shown;
    protected float time;
    protected SpriteAPI mote;

    public LessonOverlay(LessonMinigame lesson) {
        this.lesson = lesson;
    }

    public void attach(CustomPanelAPI frame) {
        this.frame = frame;
        addBasics();
        refresh();
    }

    public void advance(float amount) {
        if (frame == null) return;
        if (!lesson.isRunning()) {
            dispose();
            return;
        }

        time += amount;
        refresh();
    }

    public void dispose() {
        if (frame == null) return;
        if (tour != null) frame.removeComponent(tour);
        if (basics != null) frame.removeComponent(basics);
        tour = null;
        basics = null;
        frame = null;
    }

    protected void refresh() {
        Step step = lesson.isPaused() ? lesson.getStep() : null;
        if (step == shown) return;
        shown = step;

        if (tour != null) frame.removeComponent(tour);
        tour = null;
        if (step == null) return;

        float[] at = target(step);
        tour = UiTour.add(frame, WIDTH, HEIGHT, 0f, new UiTour.Step(at[0], at[1], at[2], at[3],
                lesson.getText(step), lesson.getHighlight(step), step.number, LessonMinigame.STEPS, false,
                new UiTour.At(-GAP - UiTour.BOX_WIDTH, STEP_Y), lesson::resume),
                () -> Setting.REDUCED_EFFECTS.enabled() ? 1f : UiTour.pulse(time));
    }

    protected float[] target(Step step) {
        float trackWidth = FishConstants.MINIGAME_TRACK_WIDTH + 2f * DRESS;
        float trackHeight = FishConstants.MINIGAME_TRACK_HEIGHT + 2f * DRESS;

        return switch (step) {
            case METER -> new float[]{TRACK_X + FishConstants.MINIGAME_TRACK_WIDTH + FishConstants.MINIGAME_METER_GAP
                    - DRESS, TRACK_Y - DRESS, FishConstants.MINIGAME_METER_WIDTH + 2f * DRESS, trackHeight};
            case CHEST -> {
                float icon = FishConstants.TREASURE_ICON_SIZE;
                float y = Math.round(TRACK_Y + (1f - lesson.getChest().position) * FishConstants.MINIGAME_TRACK_HEIGHT);
                yield new float[]{TRACK_X - DRESS, y - icon, trackWidth, 2f * icon};
            }
            default -> new float[]{TRACK_X - DRESS, TRACK_Y - DRESS, trackWidth, trackHeight};
        };
    }

    protected void addBasics() {
        List<Rule> rules = lesson.getRules();
        float[] heights = new float[rules.size()];
        float top = 1f + UiKit.HEADING_HEIGHT + ROW_GAP;
        float y = top;
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            float text = measure(lesson.getText(rule), lesson.getHighlight(rule), TEXT_WIDTH);
            heights[i] = rule == Rule.ESCAPE ? text : Math.max(text, INK + glyphHeight(rule));
            y += heights[i] + (i < rules.size() - 1 ? ROW_SPACING : ROW_GAP);
        }
        float noteWidth = BASICS_WIDTH - 2f * TEXT_X - 1f;
        float height = y + ROW_GAP + measure(LessonMinigame.BASICS_NOTE, null, noteWidth) + BOTTOM;

        Color edge = UiKit.base();
        basics = UiKit.painted(frame, WIDTH + GAP, Math.round((HEIGHT - height) / 2f), BASICS_WIDTH, height,
                (pos, alpha) -> UiKit.quad(pos.getX(), pos.getY(), pos.getWidth(), pos.getHeight(), Color.BLACK,
                        alpha),
                (pos, alpha) -> UiKit.outline(pos.getX(), pos.getY(), pos.getWidth(), pos.getHeight(), edge, alpha));
        UiKit.heading(basics, 1f, 1f, BASICS_WIDTH - 2f, LessonMinigame.BASICS_TITLE, null);

        y = top;
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            UiKit.para(basics, TEXT_LEFT, y, TEXT_WIDTH, lesson.getText(rule), Misc.getTextColor(),
                    Misc.getHighlightColor(), highlights(lesson.getHighlight(rule)));
            if (rule != Rule.ESCAPE) {
                UiKit.painted(basics, TEXT_X, y + INK, GLYPH_WIDTH, glyphHeight(rule), null,
                        (pos, alpha) -> drawGlyph(rule, pos, alpha));
            }
            y += heights[i] + (i < rules.size() - 1 ? ROW_SPACING : ROW_GAP);
        }
        UiKit.rule(basics, TEXT_X, y, BASICS_WIDTH - 2f * TEXT_X);
        UiKit.para(basics, TEXT_X, y + ROW_GAP, noteWidth, LessonMinigame.BASICS_NOTE, Misc.getGrayColor(),
                Misc.getHighlightColor());
    }

    // measured on an element that is never added, so the box gets its height before its rows
    protected float measure(String text, String highlight, float width) {
        TooltipMakerAPI probe = frame.createUIElement(width + UiKit.INSET, 0f, false);
        probe.addPara(text, 0f, Misc.getTextColor(), Misc.getHighlightColor(), highlights(highlight));

        return probe.getHeightSoFar();
    }

    protected static String[] highlights(String highlight) {
        return highlight == null ? new String[0] : new String[]{highlight};
    }

    protected static float glyphHeight(Rule rule) {
        return switch (rule) {
            case BAR -> 12f;
            case CATCH -> 13f;
            case METER -> 26f;
            case CHEST -> 16f;
            case TELL -> 19f;
            case ESCAPE -> 0f;
        };
    }

    // offsets from the glyph's top left, y down
    protected void drawGlyph(Rule rule, PositionAPI pos, float alpha) {
        float x = Math.round(pos.getX());
        float top = Math.round(pos.getY() + pos.getHeight());
        Color positive = Misc.getPositiveHighlightColor();

        switch (rule) {
            case BAR -> {
                UiKit.quad(x + 1f, top - 11f, 22f, 10f, positive, 0.45f * alpha);
                RoundedBorder.draw(x, top - 12f, 24f, 12f, 3f, positive, alpha, 1f);
            }
            case CATCH -> drawLight(x + 12f, top - 7f, 22f, alpha, true);
            case METER -> {
                UiKit.quad(x + 9f, top - 24f, 6f, 22f, Misc.getDarkPlayerColor(), 0.55f * alpha);
                UiKit.quad(x + 9f, top - 24f, 6f, 13f, positive, 0.8f * alpha);
                RoundedBorder.draw(x + 7f, top - 26f, 10f, 26f, 4f, Misc.getBrightPlayerColor(), 0.9f * alpha, 1f);
            }
            case CHEST -> {
                SpriteAPI chest = SpriteLoader.loadSprite(FishConstants.TREASURE_MINIGAME_ICON);
                if (chest == null) return;
                chest.setSize(24f, 24f);
                chest.setNormalBlend();
                chest.setAlphaMult(alpha);
                chest.render(x, top - 20f);
            }
            case TELL -> {
                drawLight(x + 12f, top - 13f, 22f, alpha, true);
                drawLight(x + 12f, top - 2f, 9f, 0.8f * alpha, false);
            }
            case ESCAPE -> {
            }
        }
    }

    protected void drawLight(float x, float y, float size, float alpha, boolean core) {
        Color color = lesson.getPresentedColor() == null ? Misc.getTextColor() : lesson.getPresentedColor();
        if (mote == null) mote = Global.getSettings().getSprite("campaignEntities", "fusion_lamp_glow");

        if (mote == null) {
            Disc.draw(x, y, size * 0.5f, color, alpha, 0f, true);
        } else {
            mote.setAdditiveBlend();
            mote.setColor(color);
            mote.setSize(size, size);
            mote.setAlphaMult(alpha);
            mote.renderAtCenter(x, y);
        }
        if (core) Disc.draw(x, y, 1f, Color.WHITE, alpha, alpha, false);
    }
}
