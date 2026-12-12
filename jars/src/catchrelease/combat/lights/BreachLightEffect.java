package catchrelease.combat.lights;

import catchrelease.abilities.searchlight.scripts.Searchlight;
import catchrelease.config.FishingSounds;
import catchrelease.helper.math.TrigHelper;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.EveryFrameWeaponEffectPlugin;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.util.Misc;
import org.lazywizard.lazylib.MathUtils;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.List;

public class BreachLightEffect implements EveryFrameWeaponEffectPlugin {

    public static final String WEAPON_ID = "catchrelease_breach_light";

    public static final float REACH = 900f;
    public static final float HALF_ANGLE = Searchlight.FAN_HALF_ANGLE;
    // the engine pivots a hardpoint sprite a quarter up its height, where spotlight.png has the body's centre
    public static final float LENS_OFFSET = 17.5f;

    public static final float SWEEP_SPEED = 11f;
    public static final float WOBBLE = 6f;
    public static final float WOBBLE_RATE = 0.7f;
    public static final float RETURN_RATE = 4f;

    public static final float AIM_TURN = 80f;
    public static final float AIM_EASE_TIME = 0.5f;
    // a point this far outside the arc still pulls the light to the arc's edge
    public static final float AIM_MARGIN = 20f;
    public static final float AIM_NEAR = 280f;
    public static final float AIM_FAR = 800f;
    public static final float AIM_SCAN = 0.5f;
    public static final float ON_AIM = 5f;

    public static final float BREACH_RADIUS = 160f;
    public static final float BREACH_OPEN_TIME = 1.5f;
    public static final float BREACH_CLOSE_TIME = 0.8f;
    public static final float BREACH_FOLLOW = 60f;
    public static final float BREACH_SPREAD = 0.85f;
    public static final float BREACH_SPAWN_MIN = 0.35f;
    public static final float BREACH_SPAWN_MAX = 0.55f;

    public static final float SPAWN_MIN = 0.8f;
    public static final float SPAWN_MAX = 1.2f;
    public static final float SPAWN_NEAR = 0.15f;
    public static final float SPAWN_SPREAD = 0.85f;

    private float sweep;
    private int sweepDir = Math.random() < 0.5 ? -1 : 1;
    private float wobbleTime;
    private float offset;

    private ShipAPI aimTarget;
    private float aimScan;
    private float aimOffset;
    private float aimBlend;
    private final Vector2f aimPoint = new Vector2f();

    private final Vector2f breach = new Vector2f();
    private float breachOpen;

    private float level;
    private boolean lit;
    private float spawnTimer = SPAWN_MAX;
    private final Vector2f origin = new Vector2f();
    private float direction;

    private BreachLightRenderer renderer;

    public static List<BreachLightEffect> lampsOf(ShipAPI ship) {
        List<BreachLightEffect> lamps = new ArrayList<>();
        for (WeaponAPI weapon : ship.getAllWeapons()) {
            if (WEAPON_ID.equals(weapon.getId()) && weapon.getEffectPlugin() instanceof BreachLightEffect lamp) {
                lamps.add(lamp);
            }
        }
        return lamps;
    }

    @Override
    public void advance(float amount, CombatEngineAPI engine, WeaponAPI weapon) {
        ShipAPI ship = weapon.getShip();
        if (ship == null) return;
        if (renderer == null) renderer = BreachLightRenderer.attach(engine, this, ship);

        level = BreachLightsStats.lightOf(ship);
        if (!engine.isPaused()) {
            float half = weapon.getArc() / 2f;
            boolean aimed = level > 0f && aim(amount, engine, weapon, half);
            if (level <= 0f) {
                sweep -= sweep * Math.min(1f, RETURN_RATE * amount);
            } else if (aimed) {
                // the sweep resumes from where the aim left the light
                sweep = offset;
            } else {
                advanceSweep(half, amount);
            }
            if (level > 0f) wobbleTime += amount;

            float step = amount / AIM_EASE_TIME;
            aimBlend = MathUtils.clamp(aimBlend + (aimed ? step : -step), 0f, 1f);

            float idle = sweep + WOBBLE * level * (float) Math.sin(wobbleTime * WOBBLE_RATE);
            float wanted = idle + (aimOffset - idle) * TrigHelper.smootherStep(aimBlend);
            float turn = AIM_TURN * amount;
            offset = MathUtils.clamp(offset + MathUtils.clamp(wanted - offset, -turn, turn), -half, half);
            weapon.setFacing(slotFacing(weapon) + offset);

            advanceBreach(amount, aimed);
        }

        updateCone(weapon);
        advanceSound(ship);
    }

    private void advanceSweep(float half, float amount) {
        sweep += SWEEP_SPEED * sweepDir * amount;
        if (Math.abs(sweep) < half) return;
        sweep = MathUtils.clamp(sweep, -half, half);
        sweepDir = -sweepDir;
    }

    // the player's cursor, or for the ai its target, else the enemy nearest the beam
    private boolean aim(float amount, CombatEngineAPI engine, WeaponAPI weapon, float half) {
        ShipAPI ship = weapon.getShip();
        Vector2f focus;
        if (ship == engine.getPlayerShip() && !engine.isUIAutopilotOn()) {
            aimTarget = null;
            focus = ship.getMouseTarget();
        } else {
            focus = aiFocus(amount, engine, weapon, half);
        }
        if (focus == null) return false;

        Vector2f pivot = weapon.getLocation();
        float bearing = bearingOf(weapon, focus);
        if (Math.abs(bearing) > half + AIM_MARGIN) return false;

        aimOffset = MathUtils.clamp(bearing, -half, half);
        float distance = MathUtils.clamp(Misc.getDistance(pivot, focus), AIM_NEAR, AIM_FAR);
        aimPoint.set(MathUtils.getPointOnCircumference(pivot, distance, slotFacing(weapon) + aimOffset));
        return true;
    }

    private Vector2f aiFocus(float amount, CombatEngineAPI engine, WeaponAPI weapon, float half) {
        ShipAPI target = weapon.getShip().getShipTarget();
        if (target != null && isAimable(weapon, target, half)) {
            aimTarget = target;
            return target.getLocation();
        }

        if (aimTarget != null && !isAimable(weapon, aimTarget, half)) aimTarget = null;
        aimScan -= amount;
        if (aimTarget == null && aimScan <= 0f) {
            aimScan = AIM_SCAN;
            aimTarget = nearestToBeam(engine, weapon, half);
        }
        return aimTarget == null ? null : aimTarget.getLocation();
    }

    private ShipAPI nearestToBeam(CombatEngineAPI engine, WeaponAPI weapon, float half) {
        ShipAPI best = null;
        float bestTurn = Float.MAX_VALUE;
        for (ShipAPI other : engine.getShips()) {
            if (!isAimable(weapon, other, half)) continue;

            float turn = Math.abs(bearingOf(weapon, other.getLocation()) - offset);
            if (turn >= bestTurn) continue;
            bestTurn = turn;
            best = other;
        }
        return best;
    }

    private boolean isAimable(WeaponAPI weapon, ShipAPI other, float half) {
        ShipAPI ship = weapon.getShip();
        if (!other.isAlive() || other.isHulk() || other.isFighter() || other.getOwner() == ship.getOwner()
                || other.getOwner() == 100) {
            return false;
        }
        if (Math.abs(bearingOf(weapon, other.getLocation())) > half + AIM_MARGIN) return false;
        return Misc.getDistance(weapon.getLocation(), other.getLocation()) - other.getCollisionRadius() <= REACH;
    }

    private static float slotFacing(WeaponAPI weapon) {
        return weapon.getShip().getFacing() + weapon.getSlot().getAngle();
    }

    // relative to the slot's own angle, as the sweep is
    private static float bearingOf(WeaponAPI weapon, Vector2f point) {
        return MathUtils.getShortestRotation(slotFacing(weapon), Misc.getAngleInDegrees(weapon.getLocation(), point));
    }

    // opens where the light is held, follows a slow aim point, and closes when the aim leaves it
    private void advanceBreach(float amount, boolean aimed) {
        boolean held = aimed && level > 0.95f && Math.abs(aimOffset - offset) <= ON_AIM;
        if (held && breachOpen <= 0f) breach.set(aimPoint);

        float away = Misc.getDistance(breach, aimPoint);
        if (!held || away > BREACH_RADIUS) {
            breachOpen = Math.max(0f, breachOpen - amount / BREACH_CLOSE_TIME);
            return;
        }

        if (away > 0f) {
            float share = Math.min(1f, BREACH_FOLLOW * amount / away);
            breach.set(breach.x + (aimPoint.x - breach.x) * share, breach.y + (aimPoint.y - breach.y) * share);
        }
        if (breachOpen >= 1f) return;
        breachOpen = Math.min(1f, breachOpen + amount / BREACH_OPEN_TIME);
        if (breachOpen >= 1f) spawnTimer = 0f;
    }

    private void updateCone(WeaponAPI weapon) {
        direction = weapon.getCurrAngle();
        Vector2f unit = Misc.getUnitVectorAtDegreeAngle(direction);
        Vector2f at = weapon.getLocation();
        origin.set(at.x + unit.x * LENS_OFFSET, at.y + unit.y * LENS_OFFSET);
    }

    private void advanceSound(ShipAPI ship) {
        if (level <= 0f) {
            lit = false;
            return;
        }
        if (lit) return;
        lit = true;
        FishingSounds.playSound("catchrelease_ui_searchlight_toggle", 1.1f, 1.3f, origin, ship.getVelocity());
    }

    // nothing surfaces while a held light is still opening its breach
    public boolean tickSpawn(float amount) {
        boolean open = isBreachOpen();
        if (!open && aimBlend > 0f) return false;

        spawnTimer -= amount;
        if (spawnTimer > 0f) return false;
        spawnTimer = open ? MathUtils.getRandomNumberInRange(BREACH_SPAWN_MIN, BREACH_SPAWN_MAX)
                : MathUtils.getRandomNumberInRange(SPAWN_MIN, SPAWN_MAX);
        return true;
    }

    public Vector2f randomPoint() {
        if (isBreachOpen()) return pointInBreach(breach, (float) Math.random(), (float) Math.random());
        return pointInCone(origin, direction, (float) Math.random(), (float) Math.random());
    }

    public static Vector2f pointInBreach(Vector2f center, float u, float v) {
        float distance = BREACH_RADIUS * BREACH_SPREAD * (float) Math.sqrt(u);
        return MathUtils.getPointOnCircumference(center, distance, 360f * v);
    }

    // area-uniform over the cone past SPAWN_NEAR, so the wide far end gets most of them
    public static Vector2f pointInCone(Vector2f origin, float direction, float u, float v) {
        float near = SPAWN_NEAR * SPAWN_NEAR;
        float distance = REACH * (float) Math.sqrt(near + (1f - near) * u);
        float angle = direction + (2f * v - 1f) * HALF_ANGLE * SPAWN_SPREAD;
        return MathUtils.getPointOnCircumference(origin, distance, angle);
    }

    public float getLevel() {
        return level;
    }

    public Vector2f getOrigin() {
        return origin;
    }

    public float getDirection() {
        return direction;
    }

    public boolean isBreachOpen() {
        return breachOpen >= 1f;
    }

    public float getBreachOpen() {
        return breachOpen;
    }

    public Vector2f getBreach() {
        return breach;
    }
}
