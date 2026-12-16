package catchrelease.campaign.fish.colony;

import catchrelease.reflection.ReflectionUtils;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.InteractionDialogImageVisual;
import com.fs.starfarer.api.campaign.CustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.UIComponentAPI;
import com.fs.starfarer.api.ui.UIPanelAPI;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public class AquariumTankScript implements EveryFrameScript {

    protected enum Visual {
        PLANET,
        IMAGE,
        OTHER
    }

    public static final float COVERED = 0.999f;
    public static final float GAP = 8f;
    public static final float TANK_HEIGHT = 170f;

    public static final float PANEL_HEIGHT = TANK_HEIGHT + AquariumTankPanel.WALL_PAD * 2f;
    public static final float PANEL_WIDTH = 400f;

    // vanilla draws a 25 px glow around an image visual
    public static final float IMAGE_GLOW = 25f;
    // illustrated entities 2.1.a ImageDisplayPanel: the colony image panel, its button row below
    public static final String ILLUSTRATED_IMAGE_PLUGIN = "illustratedEntities.dialogue.panel.ImageVisualPlugin";

    // vanilla planet info has getPlanet, its image visual getxOffset
    protected static final Map<Class<?>, Visual> VISUALS = new HashMap<>();

    protected static float mountedWidth = 0f;
    protected Object dialog;
    protected CustomPanelAPI panel;
    protected Anchor mountedOn;
    protected boolean failed = false;

    protected record Anchor(UIComponentAPI visual, float left, float bottom, float width) {
    }

    public static float getPanelWidth() {
        return mountedWidth > 0f ? mountedWidth : PANEL_WIDTH;
    }

    public static void register() {
        Global.getSector().addTransientScript(new AquariumTankScript());
    }

    @Override
    public boolean isDone() {
        return false;
    }

    @Override
    public boolean runWhilePaused() {
        return true;
    }

    @Override
    public void advance(float amount) {
        Object current = findDialog();

        if (current != dialog) {
            drop();
            dialog = current;
        }

        if (dialog == null || failed) return;

        try {
            Anchor anchor = getConservatory(dialog) != null && coreCoverage(dialog) < COVERED
                    ? findColonyImage(dialog) : null;

            if (panel != null && !Objects.equals(anchor, mountedOn)) removePanel();
            if (anchor != null && panel == null) mount(anchor);
        } catch (Throwable t) {
            Global.getLogger(AquariumTankScript.class)
                    .warn("Aquarium bowing out of the colony menu", t);
            removePanel();
            failed = true;
        }
    }

    protected Object findDialog() {
        if (Global.getCurrentState() != GameState.CAMPAIGN) return null;

        return Global.getSector().getCampaignUI().getCurrentInteractionDialog();
    }

    protected BreachConservatory getConservatory(Object dialog) {
        if (!(dialog instanceof InteractionDialogAPI)) return null;

        SectorEntityToken target = ((InteractionDialogAPI) dialog).getInteractionTarget();
        if (target == null) return null;

        MarketAPI market = target.getMarket();
        if (market == null || !market.isPlayerOwned()) return null;

        BreachConservatory conservatory = BreachConservatory.get(market);
        if (conservatory == null || !conservatory.isAquariumEnabled()) return null;

        return conservatory;
    }

    protected float coreCoverage(Object dialog) {
        Object core = ReflectionUtils.invokeIfExists(dialog, "getCoreUI");
        if (core == null) return 0f;

        Object fader = ReflectionUtils.invokeIfExists(core, "getFader");
        if (fader == null) return 1f;

        Object brightness = ReflectionUtils.invokeIfExists(fader, "getBrightness");
        if (brightness instanceof Float) return (Float) brightness;

        Object fadedOut = ReflectionUtils.invokeIfExists(fader, "isFadedOut");

        return fadedOut instanceof Boolean && (Boolean) fadedOut ? 0f : 1f;
    }

    protected Anchor findColonyImage(Object dialog) {
        if (!(dialog instanceof UIPanelAPI)) return null;

        for (UIComponentAPI child : ((UIPanelAPI) dialog).getChildrenCopy2()) {
            if (child == panel) continue;

            PositionAPI pos = child.getPosition();
            Anchor anchor = switch (kindOf(child)) {
                case PLANET -> new Anchor(child, pos.getX(), pos.getY(), pos.getWidth());
                case IMAGE -> showsColonyImage(dialog, child)
                        ? new Anchor(child, pos.getX(), pos.getY() - IMAGE_GLOW, pos.getWidth()) : null;
                case OTHER -> findIllustratedImage(child);
            };

            if (anchor != null && isShowing(child)) return anchor;
        }

        return null;
    }

    protected boolean showsColonyImage(Object dialog, UIComponentAPI visual) {
        InteractionDialogImageVisual image =
                ((InteractionDialogAPI) dialog).getInteractionTarget().getCustomInteractionDialogImageVisual();
        if (image == null) return false;

        Object sprite = ReflectionUtils.invokeIfExists(visual, "getSprite");
        Object texture = sprite == null ? null : ReflectionUtils.invokeIfExists(sprite, "getTexture");
        Object id = texture == null ? null : ReflectionUtils.invokeIfExists(texture, "getIdInTextureStore");

        return image.getSpriteName() != null && image.getSpriteName().equals(id);
    }

    protected static Visual kindOf(UIComponentAPI component) {
        return VISUALS.computeIfAbsent(component.getClass(), type -> {
            if (!ReflectionUtils.getMethodsMatching(type, "getPlanet", null, null, null).isEmpty()) return Visual.PLANET;
            if (!ReflectionUtils.getMethodsMatching(type, "getxOffset", null, null, null).isEmpty()) return Visual.IMAGE;
            return Visual.OTHER;
        });
    }

    protected Anchor findIllustratedImage(UIComponentAPI visual) {
        if (!(visual instanceof CustomPanelAPI)) return null;

        UIComponentAPI image = null;
        float bottom = Float.MAX_VALUE;

        for (UIComponentAPI part : ((CustomPanelAPI) visual).getChildrenCopy2()) {
            CustomUIPanelPlugin plugin = part instanceof CustomPanelAPI ? ((CustomPanelAPI) part).getPlugin() : null;
            if (plugin != null && ILLUSTRATED_IMAGE_PLUGIN.equals(plugin.getClass().getName())) image = part;

            bottom = Math.min(bottom, part.getPosition().getY());
        }

        if (image == null) return null;

        PositionAPI pos = image.getPosition();
        return new Anchor(visual, pos.getX(), bottom, pos.getWidth());
    }

    protected boolean isShowing(Object component) {
        Object fader = ReflectionUtils.invokeIfExists(component, "getFader");
        if (fader == null) return false;

        Object out = ReflectionUtils.invokeIfExists(fader, "isFadedOut");
        Object going = ReflectionUtils.invokeIfExists(fader, "isFadingOut");

        if (!(out instanceof Boolean) || !(going instanceof Boolean)) return false;

        return !((Boolean) out) && !((Boolean) going);
    }

    protected void mount(Anchor anchor) {
        BreachConservatory conservatory = getConservatory(dialog);
        if (conservatory == null) return;

        PositionAPI dialogPos = ((UIComponentAPI) dialog).getPosition();

        float width = anchor.width();
        if (width < 120f) return;

        if (anchor.bottom() - GAP - PANEL_HEIGHT < dialogPos.getY()) return;

        float x = anchor.left() - dialogPos.getX();
        float yFromTop = (dialogPos.getY() + dialogPos.getHeight())
                - (anchor.bottom() - GAP);

        AquariumTankPanel plugin =
                new AquariumTankPanel(conservatory, (InteractionDialogAPI) dialog);

        // what the menu actually gave us, for the previews that cannot ask
        mountedWidth = width;

        panel = Global.getSettings().createCustom(width, PANEL_HEIGHT, plugin);

        ((UIPanelAPI) dialog).addComponent(panel)
                .setSize(width, PANEL_HEIGHT)
                .inTL(x, yFromTop);

        mountedOn = anchor;
    }

    protected void removePanel() {
        if (panel != null && dialog instanceof UIPanelAPI) {
            try {
                ((UIPanelAPI) dialog).removeComponent(panel);
            } catch (Throwable ignored) {
            }
        }

        panel = null;
        mountedOn = null;
    }

    protected void drop() {
        removePanel();
        dialog = null;
        failed = false;
    }
}
