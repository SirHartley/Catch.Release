package catchrelease.combat.lights;

import catchrelease.config.FishingSounds;
import catchrelease.config.Setting;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.ShieldAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipCommand;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.listeners.AdvanceableListener;
import org.lazywizard.lazylib.MathUtils;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;

// one per ship, kept in its custom data, since addListener does not dedupe
public class BreachDefence implements AdvanceableListener {

    public static final float DURATION = 1f;

    public static final Color CUE_COLOR = new Color(255, 120, 255, 120);
    public static final Color CUE_CORE = new Color(255, 235, 255);
    public static final int CUE_COPIES = 4;
    public static final float CUE_RANGE = 12f;
    public static final int CUE_ARCS = 2;
    public static final float CUE_ARC_WIDTH = 14f;

    private static final String KEY = "catchrelease_breachDefence";

    private final ShipAPI ship;
    private float left;

    private BreachDefence(ShipAPI ship) {
        this.ship = ship;
    }

    public static void drop(ShipAPI ship) {
        BreachDefence drop;
        if (ship.getCustomData().get(KEY) instanceof BreachDefence existing) {
            drop = existing;
        } else {
            drop = new BreachDefence(ship);
            ship.setCustomData(KEY, drop);
            ship.addListener(drop);
        }
        if (drop.left <= 0f) drop.cue();
        drop.left = DURATION;
        drop.hold();
    }

    @Override
    public void advance(float amount) {
        if (left <= 0f) return;
        left -= amount;
        hold();
    }

    private void cue() {
        FishingSounds.playSound("mote_attractor_impact_normal", 1f, 1f, ship.getLocation(), ship.getVelocity());
        if (Setting.REDUCED_EFFECTS.enabled()) return;

        CombatEngineAPI engine = Global.getCombatEngine();
        float reach = ship.getCollisionRadius() * 0.6f;
        for (int i = 0; i < CUE_ARCS; i++) {
            Vector2f from = MathUtils.getRandomPointInCircle(ship.getLocation(), reach);
            Vector2f to = MathUtils.getRandomPointInCircle(ship.getLocation(), reach);
            engine.spawnEmpArcVisual(from, ship, to, ship, CUE_ARC_WIDTH, CUE_COLOR, CUE_CORE);
        }
    }

    private void hold() {
        ship.setJitterUnder(this, CUE_COLOR, Math.max(0f, left / DURATION), CUE_COPIES, 0f, CUE_RANGE);

        ShieldAPI shield = ship.getShield();
        if (shield != null && shield.isOn()) shield.toggleOff();

        ShipSystemAPI cloak = ship.getPhaseCloak();
        if (cloak != null && cloak.isOn()) cloak.deactivate();

        ship.blockCommandForOneFrame(ShipCommand.TOGGLE_SHIELD_OR_PHASE_CLOAK);
        if (cloak != null && cloak == ship.getSystem()) ship.blockCommandForOneFrame(ShipCommand.USE_SYSTEM);
    }
}
