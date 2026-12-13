package catchrelease.ui;

import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.List;

public final class UiTour {

    public static final float DIM = 0.7f;
    public static final float PAD = 4f;
    public static final float GAP = 8f;
    public static final float BOX_WIDTH = 360f;

    protected static final float PULSE_UP = 0.4f;
    protected static final float PULSE_DOWN = 0.9f;
    protected static final float GLOW_REACH = 9f;
    protected static final float GLOW_ALPHA = 0.6f;
    protected static final float GLOW_LOW = 0.35f;
    protected static final float TEXT_X = 9f;
    protected static final float TEXT_Y = 8f;
    protected static final float TEXT_GAP = 8f;
    protected static final float COUNT_WIDTH = 60f;
    protected static final float COUNT_HEIGHT = 17f;
    protected static final float BOTTOM = 9f;

    public interface State {

        // 0 to 1, the pulse of the glow around the lit rect
        float glow();
    }

    // x, y, width, height: the target from the panel's top left, lit PAD larger; without dim the step only glows and lets every click through
    public record Step(float x, float y, float width, float height, String text, String highlight, int index,
                       int count, boolean dim, Area area) {
    }

    // the column the box stays inside, under the lit rect or over it when there is no room below
    public record Area(float x, float width) {
    }

    private UiTour() {
    }

    public static float pulse(float time) {
        float t = time % (PULSE_UP + PULSE_DOWN);

        return t < PULSE_UP ? t / PULSE_UP : 1f - (t - PULSE_UP) / PULSE_DOWN;
    }

    // the last child of parent, so it draws over and takes input before everything built earlier; bleed dims past its edge
    public static void add(CustomPanelAPI parent, float width, float height, float bleed, Step step, State state) {
        float[] lit = {step.x - PAD, step.y - PAD, step.width + 2f * PAD, step.height + 2f * PAD};
        Overlay overlay = new Overlay(step, state, lit, bleed);

        CustomPanelAPI panel = parent.createCustomPanel(width, height, overlay);
        parent.addComponent(panel).inTL(0f, 0f);

        if (step.text != null) addBox(panel, width, height, lit, step);
    }

    protected static void addBox(CustomPanelAPI panel, float width, float height, float[] lit, Step step) {
        float boxWidth = step.area == null ? BOX_WIDTH : Math.min(BOX_WIDTH, step.area.width);
        float textWidth = boxWidth - 2f * (TEXT_X + 1f);

        // measured on an element that is never added, so the box gets its height before its text
        TooltipMakerAPI probe = panel.createUIElement(textWidth + UiKit.INSET, 0f, false);
        probe.addPara(step.text, 0f, Misc.getTextColor(), Misc.getHighlightColor(), step.highlight);
        float textHeight = probe.getHeightSoFar();
        float boxHeight = TEXT_Y + textHeight + TEXT_GAP + COUNT_HEIGHT + BOTTOM;

        float below = lit[1] + lit[3] + GAP;
        float above = lit[1] - GAP - boxHeight;
        float x;
        float y;
        if (step.area != null) {
            x = Math.max(step.area.x, Math.min(lit[0], step.area.x + step.area.width - boxWidth));
            y = below + boxHeight <= height ? below : above;
        } else if (lit[0] + lit[2] + GAP + boxWidth <= width) {
            x = lit[0] + lit[2] + GAP;
            y = lit[1];
        } else if (lit[0] - GAP - boxWidth >= 0f) {
            x = lit[0] - GAP - boxWidth;
            y = lit[1];
        } else if (below + boxHeight <= height) {
            x = lit[0];
            y = below;
        } else {
            x = lit[0];
            y = above;
        }
        x = Math.round(Math.max(0f, Math.min(x, width - boxWidth)));
        y = Math.round(Math.max(0f, Math.min(y, height - boxHeight)));

        Color edge = UiKit.base();
        CustomPanelAPI box = UiKit.painted(panel, x, y, boxWidth, boxHeight,
                (pos, alpha) -> UiKit.quad(pos.getX(), pos.getY(), pos.getWidth(), pos.getHeight(),
                        Color.BLACK, alpha),
                (pos, alpha) -> UiKit.outline(pos.getX(), pos.getY(), pos.getWidth(), pos.getHeight(),
                        edge, alpha));

        UiKit.para(box, TEXT_X, TEXT_Y, textWidth, step.text, Misc.getTextColor(), Misc.getHighlightColor(),
                step.highlight);
        UiKit.textIn(box, TEXT_X, boxHeight - BOTTOM - COUNT_HEIGHT, COUNT_WIDTH, COUNT_HEIGHT,
                step.index + " / " + step.count, UiKit.BODY, Misc.getGrayColor(), Alignment.LMID);
    }

    protected static class Overlay extends BaseCustomUIPanelPlugin {

        protected final Step step;
        protected final State state;
        protected final float[] lit;
        protected final float bleed;
        protected PositionAPI pos;

        protected Overlay(Step step, State state, float[] lit, float bleed) {
            this.step = step;
            this.state = state;
            this.lit = lit;
            this.bleed = bleed;
        }

        @Override
        public void positionChanged(PositionAPI position) {
            pos = position;
        }

        @Override
        public void renderBelow(float alphaMult) {
            if (pos == null) return;

            float x = pos.getX();
            float y = pos.getY();
            float w = pos.getWidth();
            float h = pos.getHeight();
            float lx = x + lit[0];
            float ly = y + h - lit[1] - lit[3];
            float lw = lit[2];
            float lh = lit[3];

            if (step.dim) {
                float left = x - bleed;
                float bottom = y - bleed;
                float right = x + w + bleed;
                float top = y + h + bleed;
                float alpha = DIM * alphaMult;

                UiKit.quad(left, ly + lh, right - left, top - ly - lh, Color.BLACK, alpha);
                UiKit.quad(left, bottom, right - left, ly - bottom, Color.BLACK, alpha);
                UiKit.quad(left, ly, lx - left, lh, Color.BLACK, alpha);
                UiKit.quad(lx + lw, ly, right - lx - lw, lh, Color.BLACK, alpha);
            }

            float glow = GLOW_LOW + (1f - GLOW_LOW) * state.glow();
            UiKit.glow(lx, ly, lw, lh, GLOW_REACH, Misc.getBasePlayerColor(), GLOW_ALPHA * glow * alphaMult);
            UiKit.outline(lx, ly, lw, lh, Misc.getBrightPlayerColor(), alphaMult);
        }

        @Override
        public void processInput(List<InputEventAPI> events) {
            if (pos == null || !step.dim) return;

            for (InputEventAPI event : events) {
                if (event.isConsumed()) continue;
                if (!event.isMouseDownEvent() && !event.isMouseUpEvent() && !event.isMouseScrollEvent()) continue;
                // the box can sit over dimmed rows, so only the lit rect lets a click through
                if (inside(event)) continue;

                event.consume();
            }
        }

        protected boolean inside(InputEventAPI event) {
            float ex = event.getX() - pos.getX();
            float ey = pos.getY() + pos.getHeight() - event.getY();

            return ex >= lit[0] && ex < lit[0] + lit[2] && ey >= lit[1] && ey < lit[1] + lit[3];
        }
    }
}
