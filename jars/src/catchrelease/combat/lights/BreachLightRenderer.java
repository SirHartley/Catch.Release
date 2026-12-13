package catchrelease.combat.lights;

import catchrelease.abilities.searchlight.rendering.SearchlightBreachRenderer;
import catchrelease.abilities.searchlight.scripts.Searchlight;
import catchrelease.helper.loading.SpriteLoader;
import catchrelease.helper.math.TrigHelper;
import catchrelease.rendering.helper.BreachDisc;
import catchrelease.rendering.helper.FanWedge;
import catchrelease.rendering.helper.ParallaxUtil;
import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEngineLayers;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.util.FlickerUtilV2;
import org.dark.shaders.distortion.DistortionShader;
import org.dark.shaders.distortion.WaveDistortion;
import org.dark.shaders.light.LightShader;
import org.dark.shaders.light.StandardLight;
import org.lazywizard.lazylib.MathUtils;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

// one per lamp: the campaign fan's fill, light and lenses and the lamp's breach, drawn under the ships
public class BreachLightRenderer extends BaseCombatLayeredRenderingPlugin {

    // the campaign beam aims 480 into a 720 cone
    public static final float AIM_SHARE = 0.67f;
    // the campaign's rest alpha is tuned for a dark map; a battle is brighter
    public static final float REST_GAIN = 2.5f;
    public static final float HULL_LIGHT = 0.45f;
    public static final float FAN_LENS_INTENSITY = 6f;

    public static final float BREACH_START_SIZE = 0.35f;
    public static final float BREACH_LENS_INTENSITY = 10f;
    public static final float RIM_AT = 0.8f;
    public static final float RIM_WIDTH = 24f;
    public static final float RIM_ALPHA = 0.3f;
    public static final float RIPPLE_TIME = 0.7f;
    public static final float RIPPLE_GROWTH = 0.6f;
    public static final float RIPPLE_ALPHA = 0.6f;

    private final CombatEngineAPI engine;
    private final BreachLightEffect lamp;
    private final ShipAPI ship;

    private final FlickerUtilV2 flicker = new FlickerUtilV2(8f);
    private final Vector2f aim = new Vector2f();
    private float timeLit;
    private float open;
    private SpriteAPI fill;
    private List<WaveDistortion> lenses;
    private StandardLight hullLight;

    private float time;
    private boolean breachWasOpen;
    private float rippleAge = RIPPLE_TIME;
    private WaveDistortion breachLens;

    private BreachLightRenderer(CombatEngineAPI engine, BreachLightEffect lamp, ShipAPI ship) {
        super(CombatEngineLayers.BELOW_SHIPS_LAYER);
        this.engine = engine;
        this.lamp = lamp;
        this.ship = ship;
    }

    static BreachLightRenderer attach(CombatEngineAPI engine, BreachLightEffect lamp, ShipAPI ship) {
        BreachLightRenderer renderer = new BreachLightRenderer(engine, lamp, ship);
        engine.addLayeredRenderingPlugin(renderer).getLocation().set(ship.getLocation());
        return renderer;
    }

    @Override
    public void advance(float amount) {
        entity.getLocation().set(lamp.getOrigin());
        time += amount;
        advanceBreach(amount);

        float light = lamp.getLevel();
        if (light <= 0f) {
            timeLit = 0f;
            open = 0f;
            removeLenses();
            removeHullLight();
            return;
        }

        timeLit += amount;
        open = Math.min(1f, open + amount / SearchlightBreachRenderer.OPEN_TIME);
        flicker.advance(amount);
        advanceLenses(light);
        advanceHullLight(light);
    }

    @Override
    public float getRenderRadius() {
        return BreachLightEffect.REACH + BreachLightEffect.BREACH_RADIUS;
    }

    @Override
    public boolean isExpired() {
        return ship.isHulk() || !engine.isEntityInPlay(ship);
    }

    @Override
    public void cleanup() {
        removeLenses();
        removeHullLight();
        removeBreachLens();
    }

    @Override
    public EnumSet<CombatEngineLayers> getActiveLayers() {
        return EnumSet.of(CombatEngineLayers.BELOW_SHIPS_LAYER);
    }

    @Override
    public void render(CombatEngineLayers layer, ViewportAPI viewport) {
        float light = lamp.getLevel() * viewport.getAlphaMult();
        float breach = lamp.getBreachOpen() * viewport.getAlphaMult();
        if (light <= 0f && breach <= 0f) return;
        if (fill == null) fill = SpriteLoader.getSprite("hs_bg");
        boolean hasFill = fill != null && fill.getWidth() > 0f && fill.getHeight() > 0f;

        Vector2f at = lamp.getBreach();
        float radius = breachRadius();
        if (breach > 0f && hasFill) {
            Vector2f uv = fillOffset(viewport, at);
            BreachDisc.drawFill(at.x, at.y, radius, fill, uv.x, uv.y, breach * SearchlightBreachRenderer.CENTER_ALPHA);
        }

        if (light > 0f) renderFan(viewport, light, hasFill);

        if (breach > 0f) {
            BreachDisc.drawRim(at.x, at.y, radius * RIM_AT, RIM_WIDTH, Searchlight.RING_COLOR, breach * RIM_ALPHA);
        }
        if (rippleAge < RIPPLE_TIME) {
            float p = rippleAge / RIPPLE_TIME;
            BreachDisc.drawRim(at.x, at.y, radius * (RIM_AT + RIPPLE_GROWTH * p), RIM_WIDTH, Searchlight.RING_COLOR,
                    RIPPLE_ALPHA * (1f - p) * viewport.getAlphaMult());
        }
    }

    private void renderFan(ViewportAPI viewport, float light, boolean hasFill) {
        Vector2f origin = lamp.getOrigin();
        float direction = lamp.getDirection();
        float length = BreachLightEffect.REACH;
        float aimDistance = length * AIM_SHARE;
        aim.set(MathUtils.getPointOnCircumference(origin, aimDistance, direction));

        if (hasFill) {
            Vector2f uv = fillOffset(viewport, aim);
            FanWedge.drawFill(origin, direction, length, aimDistance, BreachLightEffect.HALF_ANGLE,
                    Searchlight.FAN_TIP_STRENGTH, fill, uv.x, uv.y,
                    light * open * SearchlightBreachRenderer.CENTER_ALPHA);
        }

        float alpha = Math.max(FanWedge.flashAlpha(timeLit), FanWedge.restAlpha(flicker.getBrightness()) * REST_GAIN);
        FanWedge.drawLight(origin, direction, length, aimDistance, BreachLightEffect.HALF_ANGLE,
                Searchlight.FAN_TIP_STRENGTH, Searchlight.COLOR, alpha * light);
    }

    // in texture units, with the campaign breach's parallax and drift
    private Vector2f fillOffset(ViewportAPI viewport, Vector2f at) {
        float texW = fill.getWidth();
        float texH = fill.getHeight();
        Vector2f lean = ParallaxUtil.computeFillUvOffsetPx(viewport, at,
                SearchlightBreachRenderer.PARALLAX_MAX_DISPLACEMENT, texW, texW, texH);
        Vector2f wander = ParallaxUtil.computeDriftUvOffsetPx(time, SearchlightBreachRenderer.DRIFT,
                SearchlightBreachRenderer.DRIFT_PERIOD, texW, texW, texH);
        return new Vector2f((lean.x + wander.x) / texW, (lean.y + wander.y) / texH);
    }

    private float breachRadius() {
        float grown = TrigHelper.smootherStep(lamp.getBreachOpen());
        return BreachLightEffect.BREACH_RADIUS * (BREACH_START_SIZE + (1f - BREACH_START_SIZE) * grown);
    }

    private void advanceBreach(float amount) {
        boolean isOpen = lamp.isBreachOpen();
        if (isOpen && !breachWasOpen) rippleAge = 0f;
        breachWasOpen = isOpen;
        if (rippleAge < RIPPLE_TIME) rippleAge += amount;

        float breach = lamp.getBreachOpen();
        if (breach <= 0f) {
            removeBreachLens();
            return;
        }
        if (breachLens == null) {
            breachLens = new WaveDistortion(new Vector2f(lamp.getBreach()), new Vector2f());
            breachLens.setLifetime(Float.MAX_VALUE);
            DistortionShader.addDistortion(breachLens);
        }
        breachLens.setLocation(lamp.getBreach());
        breachLens.setIntensity(BREACH_LENS_INTENSITY * breach);
        breachLens.setSize(breachRadius());
    }

    private void advanceLenses(float light) {
        Vector2f origin = lamp.getOrigin();
        if (lenses == null) {
            lenses = new ArrayList<>();
            for (int i = 0; i < Searchlight.FAN_LENS_STATIONS; i++) {
                WaveDistortion station = new WaveDistortion(new Vector2f(origin), new Vector2f());
                station.setLifetime(Float.MAX_VALUE);
                station.fadeInSize(Searchlight.LENS_FADE_IN);
                DistortionShader.addDistortion(station);
                lenses.add(station);
            }
        }

        float length = BreachLightEffect.REACH;
        float spacing = length / Searchlight.FAN_LENS_STATIONS;
        float tanHalf = (float) Math.tan(Math.toRadians(BreachLightEffect.HALF_ANGLE));
        for (int i = 0; i < lenses.size(); i++) {
            WaveDistortion station = lenses.get(i);
            float along = (i + 0.5f) * spacing;
            station.setLocation(MathUtils.getPointOnCircumference(origin, along, lamp.getDirection()));
            station.setIntensity(FAN_LENS_INTENSITY * light);

            float radius = Math.max(along * tanHalf, spacing * 0.5f) * Searchlight.LENS_SIZE_MULT;
            if (!station.isFading()) station.setSize(radius);
        }
    }

    // a GraphicsLib cone light, so hulls in the beam are lit; the shader drops a light at zero intensity
    private void advanceHullLight(float light) {
        float direction = lamp.getDirection();
        float from = direction - BreachLightEffect.HALF_ANGLE;
        float to = direction + BreachLightEffect.HALF_ANGLE;
        if (hullLight == null) {
            hullLight = new StandardLight(lamp.getOrigin(), new Vector2f(), to, from, HULL_LIGHT * light,
                    BreachLightEffect.REACH);
            hullLight.setColor(Searchlight.COLOR);
            hullLight.makePermanent();
            LightShader.addLight(hullLight);
        }
        hullLight.setLocation(lamp.getOrigin());
        hullLight.setArc(from, to);
        hullLight.setIntensity(HULL_LIGHT * light);
    }

    private void removeLenses() {
        if (lenses == null) return;
        for (WaveDistortion station : lenses) DistortionShader.removeDistortion(station);
        lenses = null;
    }

    private void removeHullLight() {
        if (hullLight == null) return;
        LightShader.removeLight(hullLight);
        hullLight = null;
    }

    private void removeBreachLens() {
        if (breachLens == null) return;
        DistortionShader.removeDistortion(breachLens);
        breachLens = null;
    }
}
