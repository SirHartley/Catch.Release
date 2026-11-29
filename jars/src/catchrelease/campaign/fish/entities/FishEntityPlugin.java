package catchrelease.campaign.fish.entities;

import catchrelease.config.FishingSounds;
import catchrelease.config.Setting;
import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.campaign.fish.data.CatchImplement;
import catchrelease.campaign.fish.data.FishMotion;
import catchrelease.campaign.fish.data.FishRarity;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.fisherman.chain.FishermanChain;
import catchrelease.campaign.fish.jobs.QuestPond;
import catchrelease.campaign.fish.legendary.EpicHunt;
import catchrelease.campaign.fish.legendary.LegendaryShields;
import catchrelease.campaign.fish.legendary.FalseDawnOrbit;
import catchrelease.campaign.fish.legendary.LegendaryStarAvoidance;
import catchrelease.campaign.fish.legendary.LegendaryTrail;
import catchrelease.campaign.fish.legendary.LonglinerShield;
import catchrelease.campaign.fish.legendary.LonglinerSchoolModule;
import catchrelease.campaign.fish.legendary.QuorumShellGame;
import catchrelease.rendering.helper.Disc;
import catchrelease.campaign.ponds.terrain.MaskedFishingPondTerrainPlugin;
import catchrelease.helper.loading.FishSpecLoader;
import catchrelease.memory.upgrades.StatIds;
import catchrelease.memory.upgrades.UpgradeManager;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import com.fs.starfarer.api.util.FlickerUtilV2;
import com.fs.starfarer.api.util.Misc;
import org.lazywizard.lazylib.MathUtils;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;

public class FishEntityPlugin extends BaseCustomEntityPlugin {

    /** Stages of the Lantern Jack's feeding lunge. Driven by {@link LegendaryShields#advanceEater}. */
    public enum LungePhase {
        NONE,
        COIL,
        DASH
    }

    public static final String MOTE_TAG = "catchrelease_mote";
    private static final float GLOW_SIZE = 25f;
    private static final float MOVE_SPEED = 90f;
    private static final float MAX_SINE_VARIANCE = 90f;

    private static final float ORBIT_RADIUS = LegendaryShields.MOTE_ORBIT_RADIUS;
    private static final float ORBIT_DEG_PER_SECOND = 140f;
    private static final float SHIELD_FLASH_SECONDS = 0.6f;
    private static final float SHIELD_LENS_INTENSITY = 10f;

    private static final float STACK_RING_GAP = 7f;

    private static final float FLEE_LEG = 3000f;
    private static final float FLEE_SPRINT_PERIOD = 7f;
    private static final float FLEE_SPRINT_SECONDS = 1.8f;
    private static final float FLEE_SPRINT_MULT = 2.6f;
    private static final float FLEE_CRUISE_MULT = 1.5f;

    private static final float MORAY_RUN_PERIOD = 12f;
    private static final float MORAY_BREATHER_SECONDS = 2f;
    private static final float MORAY_BREATHER_MULT = 0.5f;
    private static final float MORAY_RUN_MULT = 1.4f;
    private static final float MORAY_SURGE_SECONDS = 4f;
    private static final float MORAY_SURGE_MULT = 1.8f;
    private static final float MORAY_MOTION_SPEED_CAP = 1.25f;

    private static final float DAWN_RUN_PERIOD = 6f;
    private static final float DAWN_SPRINT_SECONDS = 2.5f;
    private static final float DAWN_SPRINT_MULT = 2.2f;
    private static final float DAWN_CRUISE_MULT = 1.5f;
    private static final float DAWN_MOTION_SPEED_CAP = 1.2f;

    private static final float PROWL_MULT = 1.6f;
    private static final float PROWL_LEG_MIN = 1200f;
    private static final float PROWL_LEG_MAX = 2200f;
    private static final float PROWL_TURN_MIN_DEG = 25f;
    private static final float PROWL_TURN_MAX_DEG = 60f;
    private static final float PROWL_RETARGET_MIN = 2.5f;
    private static final float PROWL_RETARGET_MAX = 4.5f;
    private static final float PROWL_ARRIVE_RANGE = 250f;
    private static final float HUNT_MULT = 1.9f;
    private static final float EVADE_SECONDS = 5f;
    private static final float EVADE_MULT = 2.6f;
    private static final float EVADE_JINK_MIN = 0.35f;
    private static final float EVADE_JINK_MAX = 0.7f;
    private static final float EVADE_LEG = 700f;
    private static final float JACK_SPEED_LOSS_PER_SHELL = 0.15f;
    private static final float JACK_AGILITY_LOSS_PER_SHELL = 0.2f;

    // the feeding lunge: close, coil, then run the line through the mote
    public static final float LUNGE_RANGE = 300f;
    public static final float LUNGE_COIL_SECONDS = 0.3f;
    // a cap, not the length: the dash ends once it is LUNGE_OVERRUN past the mote
    public static final float LUNGE_DASH_SECONDS = 1.2f;
    private static final float LUNGE_COIL_MULT = 0.6f;
    private static final float LUNGE_DASH_MULT = 5f;
    public static final float LUNGE_OVERRUN = 180f;
    // half-width of the line the dash sweeps: a mote this far off it is still run through
    public static final float LUNGE_SWALLOW_WIDTH = 40f;

    // the burst left where a mote came apart
    private static final int POP_MOTES = 18;
    private static final float POP_SECONDS = 0.9f;
    private static final float POP_SPEED_MIN = 400f;
    private static final float POP_SPEED_MAX = 900f;
    private static final float POP_DRAG_TAU = 0.25f;
    private static final float POP_SPREAD_DEG = 35f;
    private static final float POP_DASH_CARRY = 0.25f;
    private static final float POP_SIZE = 22f;
    private static final float POP_CORE_SHARE = 0.35f;
    private static final float POP_FLASH_SIZE = 70f;
    private static final float POP_REACH = POP_SPEED_MAX * POP_DRAG_TAU * (1f + POP_DASH_CARRY);

    private static final float FLARE_COOLDOWN_SECONDS = 30f;
    private static final float FLARE_RING_SECONDS = 2f;
    private static final float LURE_SPEED_MULT = 1.8f;

    private static final float DARTER_PAUSE = 1.1f;
    private static final float DARTER_DASH_TIME = 0.7f;
    private static final float DARTER_DASH_MULT = 2.2f;
    private static final float DARTER_CREEP_MULT = 0.55f;

    private static final float SINKER_SPEED_MULT = 0.75f;
    private static final float SINKER_CURVE = 14f;
    private static final float SINKER_FLIP_TIME = 6f;

    private static final float FLOATER_SPEED_MULT = 1.15f;
    private static final float FLOATER_JINK = 10f;

    private static final float WEAVER_SPEED_MULT = 0.9f;
    private static final float WEAVER_SWAY = 38f;
    private static final float WEAVER_RATE = 2.3f;

    private static final float TWITCHER_SPEED_MULT = 1.05f;
    private static final float TWITCHER_STUTTER_MULT = 0.25f;
    private static final float TWITCHER_RUN_TIME = 0.7f;
    private static final float TWITCHER_STUTTER_TIME = 0.18f;
    private static final float TWITCHER_JINK = 9f;
    private static final float TWITCHER_JINK_RATE = 11f;

    // a stopped mote is a free harpoon shot, so the freeze is a hitch before the lunge, never a rest
    private static final float LUNGER_FREEZE_TIME = 0.7f;
    private static final float LUNGER_FREEZE_MAX = 0.6f;
    private static final float LUNGER_DASH_TIME = 0.5f;
    private static final float LUNGER_DASH_MULT = 2.6f;
    private static final float LUNGER_FREEZE_MULT = 0.12f;

    private static final float MIXED_REROLL = 6f;

    private static final FishRarity DIVE_FROM = FishRarity.RARE;
    private static final float DIVE_INTERVAL = 9f;
    private static final float DIVE_TIME = 1.1f;
    private static final float DIVE_FADE = 0.3f;

    public static final String HOLDS_KEY = "$catchrelease_moteHolds";
    public static final float HOLD_RANGE = 0.5f;
    public static final Color QUEST_COLOR = Misc.getHighlightColor();

    private float time = 0f;
    private float sineVariance;
    private Vector2f target;
    private Color color;
    private String fishId;
    private final FlickerUtilV2 flicker = new FlickerUtilV2(0.4f);
    private transient SpriteAPI sprite;

    private transient LegendaryTrail trail;

    private boolean held = false;
    private float stunLeft = 0f;

    private transient float velocityX;
    private transient float velocityY;
    private transient float lastX;
    private transient float lastY;
    private transient boolean movementSampled;

    private float slowLeft = 0f;
    private float slowStrength = 0f;

    private transient FishMotion activeMode;
    private transient float phaseLeft = 0f;
    private transient boolean dashing = false;
    private transient float rerollLeft = 0f;

    private transient float curveSign = 1f;
    private transient float curveFlipLeft = 0f;

    private transient boolean diving = false;
    private transient boolean diveScheduled = false;
    private transient float diveClock = 0f;
    private transient float diveHeading;
    private SectorEntityToken pond;
    private boolean phantom;

    // Legendary movement and shields
    private SectorEntityToken orbitAnchor;
    private float orbitAngle;
    private float dashLeft;
    private Vector2f dashVelocity;
    private transient float shieldFlash;

    // shell game: a decoy is steered by its real mote's controller, never by itself
    private SectorEntityToken decoyAnchor;
    private transient catchrelease.campaign.fish.legendary.MantaFormationModule mantaFormation;
    private transient LonglinerSchoolModule longlinerSchool;

    // the base shell: spent by a deflection, back when this reaches zero
    private float baseShieldRegen;

    // EpicHunt's two stages; saved so a hunt in progress survives a reload
    private boolean epicActive;
    private boolean epicShieldSpent;

    // the Lantern Jack's prowl: sweeping legs between hunts, sharp jinks when struck
    private transient float prowlLeft;
    private transient float evasiveLeft;
    private transient float jinkLeft;
    private transient float jinkSign = 1f;
    private transient boolean hunting;

    // the lunge, and the burst it leaves behind. Both read as idle after loading, which is
    // correct: the next feeding tick re-finds the prey and starts the approach again.
    // transient field initializers do not run on load, so read this through getLungePhase()
    private transient LungePhase lungePhase = LungePhase.NONE;
    private transient float lungeLeft;
    private transient float lungeHeading;
    private transient SectorEntityToken lungePrey;
    private transient Vector2f lungeExit;
    private transient boolean lungeFed;
    private transient float popLeft;
    private transient Vector2f popOrigin;
    private transient Color popColor;
    private transient float popHeading;
    private transient float[] popAngle;
    private transient float[] popSpeed;
    private transient float[] popSize;

    // the flare call: the Jack's ring vfx and, on any mote, being called in by one
    private transient float flareCooldown;
    private transient float flareRing;
    private transient SectorEntityToken lureTarget;
    private transient float lureLeft;

    // surfaced by the player's Breach Lights: seen only in the light, held by the tracking upgrade, on the buried drift
    private boolean lampSurfaced;
    private float driftHeading;
    private float driftLeft;
    private float driftTime;
    private float driftVariance;
    private transient float lampHold;

    // lamp-bound extras fade with the player's beam; the shield gets a lens on top
    private transient float lampFade;
    private transient org.dark.shaders.distortion.WaveDistortion shieldLens;

    public static class Params {

        public final Vector2f target;
        public final String fishId;
        public final SectorEntityToken pond;
        public boolean phantom;
        public SectorEntityToken orbitAnchor;
        public SectorEntityToken decoyAnchor;
        public float movementDelay;
        public boolean lampSurfaced;
        public float driftHeading;
        public float driftLeft;
        public float driftTime;
        public float driftVariance;

        public Params(Vector2f target, String fishId) {
            this(target, fishId, null);
        }

        public Params(Vector2f target, String fishId, SectorEntityToken pond) {
            this.target = target;
            this.fishId = fishId;
            this.pond = pond;
        }

        public void lampDrift(float heading, float headingLeft, float time, float sineVariance) {
            lampSurfaced = true;
            driftHeading = heading;
            driftLeft = headingLeft;
            driftTime = time;
            driftVariance = sineVariance;
        }
    }

    public boolean holdsStation() {
        return entity != null && entity.getMemoryWithoutUpdate().getBoolean(HOLDS_KEY);
    }

    public boolean isFromPond() {
        return pond != null;
    }

    public boolean isLampSurfaced() {
        return lampSurfaced;
    }

    protected float getBaseSpeed() {
        return lampSurfaced ? FishConstants.BURIED_SPEED * Setting.LAMP_FISH_SPEED.mult() : MOVE_SPEED;
    }

    public SectorEntityToken getPond() {
        return pond;
    }

    public void refreshColor() {
        this.color = resolveColor();
    }

    public static boolean hasQuestColor(SectorEntityToken mote) {
        // the chain plants only its epics, which keep the epic colour
        return QuestPond.isQuestMote(mote) && !FishermanChain.isPlanter(QuestPond.getPlanter(mote));
    }

    public Color getMoteColor() {
        return color;
    }

    public FishSpec getFishSpec() {
        return fishId == null ? null : FishSpecLoader.getFishSpec(fishId);
    }

    public String getFishId() {
        return fishId;
    }

    public boolean isHeld() {
        return held;
    }

    public void setHeld(boolean held) {
        this.held = held;
    }

    protected Color resolveColor() {
        if (hasQuestColor(entity)) return QUEST_COLOR;

        // a shell-game decoy glows in the real one's colours, never its own row's
        if (decoyAnchor != null) return FishRarity.LEGENDARY.color;

        FishSpec spec = getFishSpec();

        return spec == null ? FishRarity.COMMON.color : spec.rarity.color;
    }

    @Override
    public void init(SectorEntityToken entity, Object params) {
        super.init(entity, params);

        Params p = (Params) params;
        this.target = p.target;
        this.fishId = p.fishId;
        this.pond = p.pond;
        this.phantom = p.phantom;
        this.orbitAnchor = p.orbitAnchor;
        this.decoyAnchor = p.decoyAnchor;
        this.lampSurfaced = p.lampSurfaced;
        this.driftHeading = p.driftHeading;
        this.driftLeft = p.driftLeft;
        this.driftTime = p.driftTime;
        this.driftVariance = p.driftVariance;
        this.stunLeft = Math.max(0f, p.movementDelay);
        this.color = resolveColor();
        this.sineVariance = MathUtils.getRandomNumberInRange(
                MAX_SINE_VARIANCE * 0.3f,
                MAX_SINE_VARIANCE
        );

        sprite = Global.getSettings().getSprite("campaignEntities", "fusion_lamp_glow");

        // every spawn path lands here, so this is where a legendary counts as sighted;
        // a haunt's phantom is a lie about the fish, not the fish
        if (!phantom) catchrelease.campaign.fish.legendary.LegendaryChases.noteSeen(getFishSpec());
    }

    @Override
    public void advance(float amount) {
        if (amount <= 0f) return;

        float x = movementSampled ? lastX : entity.getLocation().x;
        float y = movementSampled ? lastY : entity.getLocation().y;
        if (!held && !phantom && decoyAnchor == null && orbitAnchor == null && longlinerSchool == null
                && LegendaryStarAvoidance.applies(getFishSpec())) {
            LegendaryStarAvoidance.confine(entity, getFishSpec(), patrolClearance());
        }
        advanceFish(amount);
        EpicHunt.advance(this);
        LegendaryShields.maintainSatellites(this, amount);
        LonglinerShield.advance(this, amount);
        if (!held && !phantom && !FalseDawnOrbit.confine(entity, fishId)) entity.setExpired(true);
        if (mantaFormation != null) mantaFormation.sync();
        advanceShieldLens();
        lastX = entity.getLocation().x;
        lastY = entity.getLocation().y;
        movementSampled = true;
        velocityX = (lastX - x) / amount;
        velocityY = (lastY - y) / amount;
        advanceTrail();
    }

    // Sample between callbacks too: shell-game decoys are moved by the real mote.
    public Vector2f getMovementVelocity() {
        return held ? new Vector2f() : new Vector2f(velocityX, velocityY);
    }

    protected void advanceFish(float amount) {
        time += amount;
        flicker.advance(amount);
        if (shieldFlash > 0f) shieldFlash -= amount;
        if (baseShieldRegen > 0f) baseShieldRegen -= amount;
        if (flareCooldown > 0f) flareCooldown -= amount * Setting.JACK_CALL_FREQUENCY.mult()
                / Setting.HUNT_RECOVERY.mult();
        if (flareRing > 0f) flareRing -= amount;
        if (lungeLeft > 0f) lungeLeft -= amount;
        if (popLeft > 0f) popLeft -= amount;

        advanceLampFade(amount);

        advanceDive(amount);

        if (held) {
            if (longlinerSchool != null) longlinerSchool.swim(amount);
            return;
        }

        if (decoyAnchor != null) {
            advanceDecoy();
            return;
        }

        if (orbitAnchor != null) {
            advanceOrbit(0f);
            return;
        }

        if (dashLeft > 0f) {
            dashLeft -= amount;
            moveTo(new Vector2f(entity.getLocation().x + dashVelocity.x * amount,
                    entity.getLocation().y + dashVelocity.y * amount));
            return;
        }

        if (stunLeft > 0f) {
            stunLeft -= amount;
            return;
        }

        if (slowLeft > 0f) slowLeft -= amount;

        if (longlinerSchool != null) {
            longlinerSchool.swim(amount);
            return;
        }
        LegendaryShields.advanceEater(this);
        if (LegendaryShields.isProwler(this)) advanceProwl(amount);
        if (LegendaryShields.isFleeing(this)) advanceFleeMode();
        if (QuorumShellGame.advance(this, amount)) return;
        if (advanceLure(amount)) return;
        if (lampSurfaced) {
            advanceLampDrift(amount);
            return;
        }
        boolean pursuing = (hunting || getLungePhase() == LungePhase.DASH) && evasiveLeft <= 0f;
        if (pursuing) keepSurfaced(1f);

        float motionMult = diving || pursuing ? 1f : advanceMode(amount);
        if (LegendaryShields.MORAY_SPECIES.equals(getFishId())) {
            motionMult = Math.min(motionMult, MORAY_MOTION_SPEED_CAP);
        } else if (LegendaryShields.DAWN_SPECIES.equals(getFishId()) && LegendaryShields.isFleeing(this)) {
            motionMult = Math.min(motionMult, DAWN_MOTION_SPEED_CAP);
        }

        // Submerged fish keep a straight course at cruise speed.
        float step = getBaseSpeed() * getSpeedMult() * getSlowMult()
                * LegendaryShields.getSpeedMult(this) * EpicHunt.getSpeedMult(this) * getLureSpeedMult()
                * motionMult * amount;
        // A submerged False Dawn follows the corona too; straight dive headings can cross the star.
        if (!phantom && FalseDawnOrbit.advance(entity, fishId, step, time)) return;
        float distance = Misc.getDistance(entity.getLocation(), target);

        if (step >= distance) {
            // an awake epic keeps swimming like a legendary until the hunt resets
            if (isRealLegendary() || EpicHunt.isActive(this)) {
                float heading = Misc.getAngleInDegrees(entity.getLocation(), target);
                target = MathUtils.getPointOnCircumference(entity.getLocation(), FLEE_LEG, heading);
                return;
            }
            if (holdsStation() && pickNewTargetInPond()) return;

            Misc.fadeAndExpire(entity);
            return;
        }

        float angle = diving ? diveHeading
                : Misc.getAngleInDegrees(entity.getLocation(), target) + (pursuing ? 0f : getWander());

        Vector2f next = MathUtils.getPointOnCircumference(
                entity.getLocation(),
                step,
                angle
        );

        moveTo(next);

        // a holding mote that has been pushed past the mask - by a pond closing around it rather than by its own course - is turned back rather than lost
        if (!isRealLegendary() && hasLeftThePond() && !(holdsStation() && pickNewTargetInPond())) {
            Misc.fadeAndExpire(entity);
        }
    }

    public boolean isRealLegendary() {
        FishSpec spec = getFishSpec();
        return spec != null && spec.rarity == FishRarity.LEGENDARY
                && !isPhantom() && getDecoyAnchor() == null && getOrbitAnchor() == null;
    }

    protected boolean pickNewTargetInPond() {
        if (pond == null) return false;

        MaskedFishingPondTerrainPlugin plugin = MaskedFishingPondTerrainPlugin.getPondPlugin(pond);
        if (plugin == null) return false;

        float reach = pond.getRadius() * Math.min(HOLD_RANGE, plugin.activity * 0.8f);

        Vector2f next = MathUtils.getPointOnCircumference(pond.getLocation(),
                MathUtils.getRandomNumberInRange(reach * 0.25f, reach),
                MathUtils.getRandomNumberInRange(0f, 360f));

        target = next;

        return true;
    }

    protected boolean hasLeftThePond() {
        if (pond == null) return false;

        MaskedFishingPondTerrainPlugin plugin = MaskedFishingPondTerrainPlugin.getPondPlugin(pond);
        if (plugin == null) return false;

        return Misc.getDistance(entity.getLocation(), pond.getLocation())
                > pond.getRadius() * plugin.activity;
    }

    // The swing runs on a clock, not per distance travelled: at a slower pace the same swing curls the path into
    // loops and a restless fish barely advances. Beam-slowed fish shrink it with their pace, as a dormant epic does
    // (EpicHunt.getWanderMult).
    protected float getWander() {
        float wanderMult = getWanderMult();
        float wander = (float) Math.sin(time * 1.5f) * sineVariance;
        float extra = (float) Math.sin(time * 2.63f + sineVariance) * sineVariance * 0.6f;
        float pace = Math.min(1f, getSlowMult());

        return ((wander + extra * (wanderMult - 1f)) * wanderMult + getModeWander())
                * getJackAgilityMult() * EpicHunt.getWanderMult(this) * pace;
    }

    // the buried drift carried on (BuriedMoteEntityPlugin.advanceFish): no modes, dives or destination to fade at
    protected void advanceLampDrift(float amount) {
        float wanderMult = getWanderMult();
        driftTime += amount;
        driftLeft -= amount;

        if (driftLeft <= 0f) {
            driftHeading = BuriedMoteEntityPlugin.turn(driftHeading, wanderMult);
            driftLeft = BuriedMoteEntityPlugin.headingTime(wanderMult);
        }

        float step = getBaseSpeed() * getSpeedMult() * getSlowMult() * amount;
        moveTo(MathUtils.getPointOnCircumference(entity.getLocation(), step,
                driftHeading + BuriedMoteEntityPlugin.weave(driftTime, driftVariance, wanderMult)));
    }

    protected float advanceMode(float amount) {
        float difficulty = getWanderMult();

        switch (getActiveMode(amount)) {
            case DARTER:
                phaseLeft -= amount;
                if (phaseLeft <= 0f) {
                    dashing = !dashing;

                    phaseLeft = dashing ? DARTER_DASH_TIME
                            : DARTER_PAUSE / difficulty
                                    * MathUtils.getRandomNumberInRange(0.7f, 1.3f);
                }

                return dashing ? DARTER_DASH_MULT + 0.4f * (difficulty - 1f) : DARTER_CREEP_MULT;

            case SINKER:
                curveFlipLeft -= amount;
                if (curveFlipLeft <= 0f) {
                    if (MathUtils.getRandomNumberInRange(0f, 1f) < 0.6f) curveSign = -curveSign;
                    curveFlipLeft = SINKER_FLIP_TIME * MathUtils.getRandomNumberInRange(0.6f, 1.4f);
                }

                return SINKER_SPEED_MULT;

            case FLOATER:
                return FLOATER_SPEED_MULT;

            case WEAVER:
                return WEAVER_SPEED_MULT;

            case TWITCHER:
                phaseLeft -= amount;
                if (phaseLeft <= 0f) {
                    dashing = !dashing;
                    phaseLeft = (dashing ? TWITCHER_RUN_TIME : TWITCHER_STUTTER_TIME)
                            * MathUtils.getRandomNumberInRange(0.7f, 1.3f);
                }

                return dashing ? TWITCHER_SPEED_MULT : TWITCHER_STUTTER_MULT;

            case LUNGER:
                phaseLeft -= amount;
                if (phaseLeft <= 0f) {
                    dashing = !dashing;
                    phaseLeft = dashing ? LUNGER_DASH_TIME
                            : Math.min(LUNGER_FREEZE_MAX, LUNGER_FREEZE_TIME / difficulty
                                    * MathUtils.getRandomNumberInRange(0.7f, 1.3f));
                }

                return dashing ? LUNGER_DASH_MULT + 0.4f * (difficulty - 1f) : LUNGER_FREEZE_MULT;

            default:
                return 1f;
        }
    }

    protected void advanceDive(float amount) {
        if (!dives()) {
            diving = false;
            diveClock = 0f;
            return;
        }

        if (held) {
            diving = false;
            diveScheduled = true;
            diveClock = getDiveInterval();
            return;
        }

        if (isDashing()) return;

        // diveClock is transient, so a fresh or reloaded mote would otherwise vanish on its first frame
        if (!diveScheduled) {
            diveScheduled = true;
            diveClock = getDiveInterval() * MathUtils.getRandomNumberInRange(0.3f, 1f);
        }

        diveClock -= amount;
        if (diveClock > 0f) return;

        diving = !diving;
        diveClock = diving ? DIVE_TIME : getDiveInterval();
        if (diving) diveHeading = Misc.getAngleInDegrees(entity.getLocation(), target);
    }

    protected boolean dives() {
        if (lampSurfaced) return false;

        FishRarity rarity = getRarity();

        return rarity != null && rarity.rank >= DIVE_FROM.rank;
    }

    protected float getDiveInterval() {
        return DIVE_INTERVAL * DIVE_FROM.wanderMult / Math.max(0.01f, getWanderMult())
                * MathUtils.getRandomNumberInRange(0.8f, 1.2f);
    }

    public float getVisibility() {
        FishEntityPlugin source = getLegendaryVisualSource();
        if (source != this) return source.getVisibility();
        if (!diving) return 1f;

        float elapsed = DIVE_TIME - diveClock;
        float nearestEdge = Math.min(elapsed, diveClock);

        return 1f - MathUtils.clamp(nearestEdge / DIVE_FADE, 0f, 1f);
    }

    public boolean isDiving() {
        return diving && getVisibility() <= 0f;
    }

    public static boolean isAvailable(SectorEntityToken mote) {
        return isAvailable(mote, false);
    }

    public static boolean isAvailable(SectorEntityToken mote, boolean reachesUnder) {
        if (mote == null || mote.isExpired()) return false;
        if (!(mote.getCustomPlugin() instanceof FishEntityPlugin fish)) return true;

        if (fish.isPhantom()) return false;
        if (fish.isHeld()) return false;
        if (fish.isMantaSwitching()) return false;
        if (!fish.isLampVisible()) return false;

        return reachesUnder || !fish.isDiving();
    }

    public boolean isPhantom() {
        return phantom;
    }

    public SectorEntityToken getMote() {
        return entity;
    }

    public SectorEntityToken getOrbitAnchor() {
        return orbitAnchor;
    }

    public boolean isDashing() {
        return dashLeft > 0f;
    }

    public void setSwimTarget(Vector2f target) {
        this.target = target;
    }

    // Keeps the heading; a fish without a held station fades where the shortened swim ends.
    public void shortenSwim(float maxDistance) {
        Vector2f at = entity.getLocation();
        if (target == null || Misc.getDistance(at, target) <= maxDistance) return;

        target = MathUtils.getPointOnCircumference(at, maxDistance, Misc.getAngleInDegrees(at, target));
    }

    protected void moveTo(Vector2f next) {
        if (mantaFormation != null && !phantom) {
            mantaFormation.move(next);
            return;
        }
        LegendaryStarAvoidance.move(entity, getFishSpec(), next, patrolClearance());
    }

    private float patrolClearance() {
        return LegendaryShields.MOTE_SHIELD_SPECIES.equals(getFishId()) ? ORBIT_RADIUS : 0f;
    }

    public void setMantaFormation(catchrelease.campaign.fish.legendary.MantaFormationModule formation) {
        mantaFormation = formation;
    }

    public void setLonglinerSchool(LonglinerSchoolModule school) {
        longlinerSchool = school;
    }

    public boolean isMantaSwitching() {
        return mantaFormation != null && mantaFormation.isSwitching();
    }

    public void shiftFormationPosition(float dx, float dy) {
        entity.setLocation(entity.getLocation().x + dx, entity.getLocation().y + dy);
        if (target != null) target.translate(dx, dy);
        // A slot change is not swimming velocity for the harpoon's lead indicator.
        lastX += dx;
        lastY += dy;
    }

    protected FishEntityPlugin getLegendaryVisualSource() {
        if ((mantaFormation != null || LonglinerShield.applies(this)) && isPhantom() && getDecoyAnchor() != null
                && getDecoyAnchor().getCustomPlugin() instanceof FishEntityPlugin fish) return fish;
        return this;
    }

    public void flashShield() {
        shieldFlash = SHIELD_FLASH_SECONDS;
    }

    public void startTravelDash(Vector2f velocity, float seconds) {
        if (!isDashing()) keepSurfaced(0f);
        dashVelocity = velocity;
        dashLeft = seconds;
    }

    public void keepSurfaced(float seconds) {
        diving = false;
        diveScheduled = true;
        diveClock = Math.max(seconds, getDiveInterval());
    }

    public void stopDash() {
        dashLeft = 0f;
        dashVelocity = null;
    }

    public void resumePatrol(Vector2f at) {
        stopDash();
        time = 0f;
        activeMode = null;
        phaseLeft = rerollLeft = curveFlipLeft = 0f;
        dashing = false;
        curveSign = jinkSign = 1f;
        baseShieldRegen = shieldFlash = 0f;
        flareCooldown = flareRing = 0f;
        stunLeft = slowLeft = slowStrength = 0f;
        evasiveLeft = jinkLeft = prowlLeft = 0f;
        hunting = false;
        clearLunge();
        popLeft = 0f;
        stopLure();
        diving = false;
        diveScheduled = false;
        diveClock = diveHeading = 0f;
        entity.setLocation(at.x, at.y);
        target = MathUtils.getPointOnCircumference(at, FLEE_LEG,
                MathUtils.getRandomNumberInRange(0f, 360f));
        lastX = at.x;
        lastY = at.y;
        velocityX = velocityY = 0f;
        movementSampled = true;
        if (trail != null) trail.sample(entity, false, FishRarity.LEGENDARY);
    }

    public boolean isDecoy() {
        return decoyAnchor != null;
    }

    public SectorEntityToken getDecoyAnchor() {
        return decoyAnchor;
    }

    public boolean isEpicActive() {
        return epicActive;
    }

    public boolean isEpicShieldSpent() {
        return epicShieldSpent;
    }

    public void setEpicStage(boolean active, boolean shieldSpent) {
        epicActive = active;
        epicShieldSpent = shieldSpent;
    }

    /** The base shell: up when the countdown has run out, spent for ten seconds by a
     *  deflection - so a throw lands only as a quick follow-up to another. */
    public boolean isBaseShieldUp() {
        return baseShieldRegen <= 0f;
    }

    public void restoreBaseShield() {
        baseShieldRegen = 0f;
        flashShield();
    }

    public boolean tryBaseShieldDeflect() {
        if (!isBaseShieldUp()) return false;

        baseShieldRegen = LegendaryShields.BASE_SHIELD_REGEN_SECONDS;
        flashShield();

        return true;
    }

    /** Flight comes in pulses: a sprint that opens water, a cruise the fleet can close. */
    public float getFleeSpeedMult() {
        return time % FLEE_SPRINT_PERIOD < FLEE_SPRINT_SECONDS
                ? FLEE_SPRINT_MULT : FLEE_CRUISE_MULT;
    }

    public float getWildRunSpeedMult() {
        float cycle = time % MORAY_RUN_PERIOD;
        if (cycle < MORAY_BREATHER_SECONDS) return MORAY_BREATHER_MULT;
        if (cycle > MORAY_RUN_PERIOD - MORAY_SURGE_SECONDS) return MORAY_SURGE_MULT;

        return MORAY_RUN_MULT;
    }

    public float getDawnRunSpeedMult() {
        return time % DAWN_RUN_PERIOD < DAWN_SPRINT_SECONDS
                ? DAWN_SPRINT_MULT : DAWN_CRUISE_MULT;
    }

    public float getJackSpeedMult() {
        float pace = switch (getLungePhase()) {
            case COIL -> LUNGE_COIL_MULT;
            case DASH -> LUNGE_DASH_MULT;
            case NONE -> evasiveLeft > 0f ? EVADE_MULT : hunting ? HUNT_MULT : PROWL_MULT;
        };
        return pace * (1f - JACK_SPEED_LOSS_PER_SHELL * LegendaryShields.getStackedRings(this));
    }

    public LungePhase getLungePhase() {
        return lungePhase == null ? LungePhase.NONE : lungePhase;
    }

    /**
     * Holds up short of the mote for {@link #LUNGE_COIL_SECONDS}. The heading is not fixed yet:
     * the line is taken when the dash starts, so a mote that drifts during the coil is still
     * on it.
     */
    public void startLungeCoil() {
        lungePhase = LungePhase.COIL;
        lungeLeft = LUNGE_COIL_SECONDS;
    }

    /** Runs the frozen line through the mote and out to a fixed point past it. */
    public void startLungeDash(float headingDeg, SectorEntityToken prey) {
        lungePhase = LungePhase.DASH;
        lungeLeft = LUNGE_DASH_SECONDS;
        lungeHeading = headingDeg;
        lungePrey = prey;
        lungeFed = false;
        lungeExit = MathUtils.getPointOnCircumference(prey.getLocation(), LUNGE_OVERRUN, headingDeg);
        keepSurfaced(LUNGE_DASH_SECONDS);
    }

    public SectorEntityToken getLungePrey() {
        return lungePrey;
    }

    public boolean isLungeFed() {
        return lungeFed;
    }

    public void markLungeFed() {
        lungeFed = true;
    }

    /** Signed distance along the dash line from {@code point} to the Jack; positive once past it. */
    public float getLungeProgressPast(Vector2f point) {
        Vector2f dir = Misc.getUnitVectorAtDegreeAngle(lungeHeading);
        return (entity.getLocation().x - point.x) * dir.x + (entity.getLocation().y - point.y) * dir.y;
    }

    public boolean isLungePastExit() {
        return lungeExit != null && getLungeProgressPast(lungeExit) >= 0f;
    }

    public float getLungeHeading() {
        return lungeHeading;
    }

    public boolean isLungeElapsed() {
        return lungeLeft <= 0f;
    }

    public void clearLunge() {
        lungePhase = LungePhase.NONE;
        lungeLeft = 0f;
        lungePrey = null;
        lungeExit = null;
        lungeFed = false;
    }

    /** Steering point well beyond the exit, so arrival handling never brakes the dash. */
    public Vector2f getLungeOverrun() {
        Vector2f from = lungeExit == null ? entity.getLocation() : lungeExit;
        return MathUtils.getPointOnCircumference(from, LUNGE_RANGE, lungeHeading);
    }

    /**
     * Seeds the burst a swallowed mote leaves, and sounds it.
     * <p>
     * Held on the Jack rather than on the mote because the mote is expired on the same frame;
     * an effect owned by it would never draw. The sub-motes are visual only - a real entity here
     * would be edible and harpoonable.
     */
    public void popMote(Vector2f at, float headingDeg, Color moteColor) {
        popLeft = POP_SECONDS;
        popOrigin = new Vector2f(at);
        popHeading = headingDeg;
        popColor = moteColor == null ? color : moteColor;

        popAngle = new float[POP_MOTES];
        popSpeed = new float[POP_MOTES];
        popSize = new float[POP_MOTES];
        for (int i = 0; i < POP_MOTES; i++) {
            // half to each side of the dash, scattered around the perpendicular rather than
            // laid along it: a popped bubble's skin, not two lines
            float side = i % 2 == 0 ? 90f : -90f;
            popAngle[i] = headingDeg + side
                    + MathUtils.getRandomNumberInRange(-POP_SPREAD_DEG, POP_SPREAD_DEG);
            popSpeed[i] = MathUtils.getRandomNumberInRange(POP_SPEED_MIN, POP_SPEED_MAX);
            popSize[i] = POP_SIZE * MathUtils.getRandomNumberInRange(0.6f, 1.4f);
        }

        if (entity.isInCurrentLocation()) {
            FishingSounds.playSound(LegendaryShields.SOUND_MOTE_POP, 1f, 1f, at, Misc.ZERO);
        }
    }

    private float getJackAgilityMult() {
        return LegendaryShields.isProwler(this)
                ? 1f - JACK_AGILITY_LOSS_PER_SHELL * LegendaryShields.getStackedRings(this) : 1f;
    }

    public void setHunting(boolean hunting) {
        if (this.hunting && !hunting) prowlLeft = 0f;
        this.hunting = hunting;
    }

    public boolean isEvading() {
        return evasiveLeft > 0f;
    }

    public void startEvasive() {
        evasiveLeft = Math.max(evasiveLeft, EVADE_SECONDS);
        jinkLeft = 0f;
    }

    /** Low on shells, the Jack rings the water: one call, then a long reload. */
    public void tryLureFlare() {
        if (flareCooldown > 0f || LegendaryShields.getStackedRings(this) >= LegendaryShields.getJackLimit()) return;

        flareCooldown = FLARE_COOLDOWN_SECONDS;
        flareRing = FLARE_RING_SECONDS;
        LegendaryShields.lureFlare(this);
    }

    public void startLure(SectorEntityToken at, float seconds) {
        lureTarget = at;
        lureLeft = seconds;
        keepSurfaced(seconds);
    }

    public float getLureSpeedMult() {
        return lureLeft > 0f ? LURE_SPEED_MULT : 1f;
    }

    protected boolean advanceLure(float amount) {
        if (lureLeft <= 0f) return false;

        lureLeft -= amount;
        if (lureLeft <= 0f || lureTarget == null || lureTarget.isExpired()
                || lureTarget.getContainingLocation() != entity.getContainingLocation()) {
            stopLure();
            return false;
        }

        // Leave the ordinary destination intact so release resumes its original course.
        Vector2f at = lureTarget.getLocation();
        float distance = Misc.getDistance(entity.getLocation(), at);
        if (distance <= LegendaryShields.LURE_RELEASE_RANGE) {
            stopLure();
            return false;
        }
        float remaining = distance - LegendaryShields.LURE_RELEASE_RANGE;
        float step = Math.min(remaining,
                getBaseSpeed() * getSpeedMult() * getSlowMult() * LURE_SPEED_MULT * amount);
        if (step > 0f) {
            moveTo(MathUtils.getPointOnCircumference(entity.getLocation(), step,
                    Misc.getAngleInDegrees(entity.getLocation(), at)));
        }
        if (step >= remaining) stopLure();
        return true;
    }

    private void stopLure() {
        lureLeft = 0f;
        lureTarget = null;
        diveScheduled = false;
    }

    public void releaseLureFrom(SectorEntityToken source) {
        if (lureTarget == source) stopLure();
    }

    /** Sweeping patrol legs while idle; hard alternating jinks while a throw is likely
     *  to follow. The hunt (the eater's swim target) takes the wheel by itself. */
    protected void advanceProwl(float amount) {
        float agility = getJackAgilityMult();
        if (evasiveLeft > 0f) {
            evasiveLeft -= amount;
            jinkLeft -= amount * agility;
            if (jinkLeft > 0f) return;

            jinkLeft = MathUtils.getRandomNumberInRange(EVADE_JINK_MIN, EVADE_JINK_MAX);
            // flip written out so the transient's post-load zero heals itself
            jinkSign = jinkSign >= 0f ? -1f : 1f;

            CampaignFleetAPI player = Global.getSector().getPlayerFleet();
            float away = player != null
                    && player.getContainingLocation() == entity.getContainingLocation()
                    ? Misc.getAngleInDegrees(player.getLocation(), entity.getLocation())
                    : MathUtils.getRandomNumberInRange(0f, 360f);
            setSwimTarget(MathUtils.getPointOnCircumference(entity.getLocation(),
                    EVADE_LEG,
                    away + jinkSign * MathUtils.getRandomNumberInRange(50f, 110f) * agility));
            return;
        }

        if (hunting) return;

        prowlLeft -= amount * agility;
        if (prowlLeft > 0f && Misc.getDistance(entity.getLocation(), target)
                > PROWL_ARRIVE_RANGE) {
            return;
        }

        prowlLeft = MathUtils.getRandomNumberInRange(
                PROWL_RETARGET_MIN, PROWL_RETARGET_MAX);
        float heading = Misc.getAngleInDegrees(entity.getLocation(), target)
                + (MathUtils.getRandomNumberInRange(0f, 1f) < 0.5f ? -1f : 1f)
                * MathUtils.getRandomNumberInRange(PROWL_TURN_MIN_DEG, PROWL_TURN_MAX_DEG) * agility;
        setSwimTarget(MathUtils.getPointOnCircumference(entity.getLocation(),
                MathUtils.getRandomNumberInRange(PROWL_LEG_MIN, PROWL_LEG_MAX), heading));
    }

    protected void advanceFleeMode() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null
                || player.getContainingLocation() != entity.getContainingLocation()) {
            return;
        }
        if (Misc.getDistance(player.getLocation(), entity.getLocation())
                > LegendaryShields.getFleePressureRange(this)) {
            return;
        }

        // a weaving line away from the fleet, retargeted continuously while pressed
        float away = Misc.getAngleInDegrees(player.getLocation(), entity.getLocation())
                + (float) Math.sin(time * 1.1f) * LegendaryShields.getFleeWeaveDeg(this);
        setSwimTarget(MathUtils.getPointOnCircumference(
                entity.getLocation(), FLEE_LEG, away));
    }

    /** Lamp-only catches and legendary constructs exist only in the lamp light. */
    protected boolean isLampBound() {
        FishSpec spec = getFishSpec();

        return phantom || decoyAnchor != null || orbitAnchor != null || lampSurfaced
                || (spec != null && spec.reachedBy.size() == 1
                && spec.reachedBy.contains(CatchImplement.BREACH_LAMP));
    }

    protected boolean isLampVisible() {
        return !isLampBound() || lampFade > 0.05f;
    }

    protected void advanceLampFade(float amount) {
        // the raw beam falloff is squared; widened so most of the beam reads as lit
        float target = Math.min(1f, catchrelease.abilities.searchlight.ability
                .SearchlightAbilityPlugin.getBeamStrengthAt(entity.getLocation()) * 3f);

        // decays like a buried pattern's lamp mark (SearchlightImpressionRenderer.advanceMarks), so the tracking
        // upgrade keeps a surfaced lamp fish, or a harpoon-woken epic, in view and within reach for as long as it
        // would a buried one
        if (lampSurfaced || EpicHunt.applies(this)) {
            float trackTime = UpgradeManager.getValue(StatIds.SEARCHLIGHT_TRACK_TIME, 0f);
            lampHold = trackTime > 0f ? Math.max(target, lampHold - amount / trackTime) : target;
            target = lampHold;
        }

        lampFade += (target - lampFade) * Math.min(1f, amount * 4f);
    }

    protected void advanceShieldLens() {
        boolean wanted = !LonglinerShield.applies(this) && lampFade > 0.05f && getVisibility() > 0.05f
                && LegendaryShields.isShielded(getLegendaryVisualSource())
                && catchrelease.rendering.distortion.CampaignDistortionRenderer.isSupported();

        if (!wanted) {
            if (shieldLens != null) {
                catchrelease.rendering.distortion.CampaignDistortionRenderer
                        .removeDistortion(shieldLens);
                shieldLens = null;
            }
            return;
        }

        if (shieldLens == null) {
            shieldLens = new org.dark.shaders.distortion.WaveDistortion(
                    entity.getLocation(), new Vector2f());
            // WaveDistortion's size is a radius, not the sprite diameter.
            shieldLens.setSize(LegendaryShields.SHIELD_RADIUS);
            catchrelease.rendering.distortion.CampaignDistortionRenderer
                    .addDistortion(shieldLens);
        }

        shieldLens.setLocation(entity.getLocation());
        shieldLens.setIntensity(SHIELD_LENS_INTENSITY * lampFade * getVisibility());
        // refreshed every frame: a mote that stops advancing takes its lens with it
        shieldLens.setLifetime(2f);
    }

    protected void advanceDecoy() {
        if (decoyAnchor == null || decoyAnchor.isExpired()
                || decoyAnchor.getContainingLocation() != entity.getContainingLocation()) {
            decoyAnchor = null;
            Misc.fadeAndExpire(entity, 0.6f);
        }
    }

    public float getOrbitAngle() {
        return orbitAngle;
    }

    public void setOrbitAngle(float angle) {
        orbitAngle = (angle % 360f + 360f) % 360f;
        advanceOrbit(0f);
    }

    // Only the anchor advances orbit angles; satellite callbacks just sync position.
    public void advanceOrbit(float amount) {
        if (orbitAnchor == null || orbitAnchor.isExpired()
                || orbitAnchor.getContainingLocation() != entity.getContainingLocation()) {
            orbitAnchor = null;
            Misc.fadeAndExpire(entity, 1f);
            return;
        }

        orbitAngle = (orbitAngle + ORBIT_DEG_PER_SECOND * amount) % 360f;
        if (held) return;
        Vector2f at = MathUtils.getPointOnCircumference(
                orbitAnchor.getLocation(), ORBIT_RADIUS, orbitAngle);
        entity.setLocation(at.x, at.y);
    }

    protected float getModeWander() {
        float difficulty = getWanderMult();

        FishMotion mode = activeMode == null ? getMotion() : activeMode;
        if (mode == null) return 0f;

        switch (mode) {
            case DARTER:
                return dashing ? (float) Math.sin(time * 7.1f + sineVariance) * 5f * difficulty : 0f;

            case SINKER:
                return curveSign * SINKER_CURVE * difficulty;

            case FLOATER:
                return (float) Math.sin(time * 4.7f + sineVariance) * FLOATER_JINK * difficulty;

            case WEAVER:
                // one wide regular serpentine, deliberately slower and broader than any of the
                // random wander terms it rides on
                return (float) Math.sin(time * WEAVER_RATE + sineVariance) * WEAVER_SWAY;

            case TWITCHER:
                return (float) Math.sin(time * TWITCHER_JINK_RATE + sineVariance)
                        * TWITCHER_JINK * difficulty;

            case LUNGER:
                return 0f;

            default:
                return 0f;
        }
    }

    protected FishMotion getActiveMode(float amount) {
        FishMotion motion = getMotion();

        if (motion != FishMotion.MIXED) {
            activeMode = motion;
            return activeMode == null ? FishMotion.SMOOTH : activeMode;
        }

        rerollLeft -= amount;
        if (activeMode == null || activeMode == FishMotion.MIXED || rerollLeft <= 0f) {
            FishMotion[] pool = {FishMotion.SMOOTH, FishMotion.DARTER, FishMotion.SINKER,
                    FishMotion.FLOATER, FishMotion.WEAVER, FishMotion.TWITCHER, FishMotion.LUNGER};
            activeMode = pool[(int) MathUtils.getRandomNumberInRange(0f, pool.length - 0.01f)];

            rerollLeft = MIXED_REROLL / getWanderMult()
                    * MathUtils.getRandomNumberInRange(0.7f, 1.3f);
            phaseLeft = 0f;
            dashing = false;
        }

        return activeMode;
    }

    protected FishMotion getMotion() {
        FishSpec spec = getFishSpec();

        return spec == null || spec.motion == null ? FishMotion.SMOOTH : spec.motion;
    }

    public void applyBlast(float stunSeconds, float slowStrength, float slowSeconds) {
        if (phantom || isMantaSwitching()) return;

        if (stunSeconds > 0f) stunLeft = Math.max(stunLeft, stunSeconds);

        if (slowStrength > 0f && slowSeconds > 0f) {
            this.slowStrength = Math.max(this.slowStrength, slowStrength);
            this.slowLeft = Math.max(this.slowLeft, slowSeconds);
        }
    }

    protected float getSlowMult() {
        if (slowLeft <= 0f) return 1f;

        return Math.max(0.1f, 1f - slowStrength);
    }

    protected FishRarity getRarity() {
        FishSpec spec = getFishSpec();

        return spec == null ? FishRarity.COMMON : spec.rarity;
    }

    protected float getSpeedMult() {
        FishSpec spec = getFishSpec();

        return spec == null ? FishRarity.COMMON.speedMult : spec.getCampaignSpeedMult();
    }

    protected float getWanderMult() {
        FishSpec spec = getFishSpec();

        return spec == null ? FishRarity.COMMON.wanderMult : spec.getCampaignWanderMult();
    }

    protected float getMoteAlpha() {
        float alpha = entity.getSensorFaderBrightness()
                * entity.getSensorContactFaderBrightness() * getVisibility();
        // lamp-only patterns and their legendary constructs disappear with the beam
        if (isLampBound()) alpha *= lampFade;
        return alpha;
    }

    protected void advanceTrail() {
        // decoys pass as the real legendary they imitate
        FishRarity style = isDecoy() ? FishRarity.LEGENDARY : getRarity();
        if (!LegendaryTrail.hasTrail(style)) return;
        if (trail == null || trail.isExpired()) trail = new LegendaryTrail();
        // a dive is a gap in the strip, not a hidden stretch the lamps can reveal
        trail.sample(entity, !held && getVisibility() > 0f, style);
    }

    public void externalRender(ViewportAPI viewport){
        if (sprite == null) sprite = Global.getSettings().getSprite("campaignEntities", "fusion_lamp_glow");

        float alpha = viewport.getAlphaMult() * getMoteAlpha();
        if (alpha <= 0f) return;

        float spriteAlpha = alpha * (1f - 0.5f * flicker.getBrightness());
        Vector2f loc = entity.getLocation();

        sprite.setColor(color);
        sprite.setAdditiveBlend();

        if (isMantaSwitching()) {
            sprite.setSize(GLOW_SIZE * 1.6f, GLOW_SIZE * 1.6f);
            sprite.setAlphaMult(spriteAlpha * 0.75f);
            mantaFormation.renderSwitchJitter(sprite, loc);
        }

        float size = GLOW_SIZE;
        for (int i = 0; i < 6; i++) {
            sprite.setSize(size, size);
            sprite.setAlphaMult(spriteAlpha * (i == 0 ? 1f : 0.67f));
            sprite.renderAtCenter(loc.x, loc.y);
            size *= 0.3f;
        }
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (!isFromPond()) externalRender(viewport);

        renderShield(viewport);
        renderPop(viewport);
    }

    /**
     * The mote coming apart: its own glow sprite in its own colour, thrown out to both sides of
     * the line the dash took and dragged to a halt.
     * <p>
     * Positions are derived from one clock rather than integrated, so there is no per-frame state
     * to drift or leak, and a pause simply holds the burst where it is. Exponential drag gives
     * {@code v * tau * (1 - e^-t/tau)} of travel.
     */
    protected void renderPop(ViewportAPI viewport) {
        if (popLeft <= 0f || popOrigin == null || popAngle == null) return;

        // lit where it happened, not where the Jack has gone since
        float alpha = viewport.getAlphaMult() * Math.min(1f,
                catchrelease.abilities.searchlight.ability.SearchlightAbilityPlugin.getBeamStrengthAt(popOrigin) * 3f);
        if (alpha <= 0f) return;

        if (sprite == null) sprite = Global.getSettings().getSprite("campaignEntities", "fusion_lamp_glow");

        float t = POP_SECONDS - popLeft;
        float p = t / POP_SECONDS;
        float fade = (1f - p) * alpha;
        float travel = POP_DRAG_TAU * (1f - (float) Math.exp(-t / POP_DRAG_TAU));

        // the skin of the bubble is gone first; the flash marks where it was
        Disc.draw(popOrigin.x, popOrigin.y, POP_FLASH_SIZE * (0.4f + p),
                popColor, fade * 0.5f, 0f, true);

        sprite.setColor(popColor);
        sprite.setAdditiveBlend();

        Vector2f carry = Misc.getUnitVectorAtDegreeAngle(popHeading);
        for (int i = 0; i < popAngle.length; i++) {
            float reach = popSpeed[i] * travel;
            Vector2f at = MathUtils.getPointOnCircumference(popOrigin, reach, popAngle[i]);
            // the mote was pushed through, so the pieces keep a little of the dash
            at.x += carry.x * reach * POP_DASH_CARRY;
            at.y += carry.y * reach * POP_DASH_CARRY;

            float size = popSize[i] * (1f - p);
            if (size <= 0f) continue;

            sprite.setSize(size, size);
            sprite.setAlphaMult(fade);
            sprite.renderAtCenter(at.x, at.y);
            sprite.setSize(size * POP_CORE_SHARE, size * POP_CORE_SHARE);
            sprite.renderAtCenter(at.x, at.y);
        }
    }

    // the burst stays where the mote was while the Jack runs on; keep drawing it from there
    @Override
    public float getRenderRange() {
        float range = super.getRenderRange();
        if (popLeft <= 0f || popOrigin == null) return range;

        return Math.max(range, Misc.getDistance(entity.getLocation(), popOrigin) + POP_REACH + POP_FLASH_SIZE);
    }

    protected float getShieldAlpha(ViewportAPI viewport) {
        // a dived fish is out of reach, so its shield fades with the body
        return viewport.getAlphaMult() * lampFade * getVisibility();
    }

    protected void renderShield(ViewportAPI viewport) {
        float alpha = getShieldAlpha(viewport);
        if (alpha <= 0f) return;
        if (LonglinerShield.applies(this)) {
            LonglinerShield.render(this, alpha);
            renderShieldFlash(alpha, entity.getLocation(),
                    LegendaryShields.getShieldColor(this), LonglinerShield.RADIUS);
            return;
        }

        Vector2f loc = entity.getLocation();
        Color shieldColor = LegendaryShields.getShieldColor(this);

        // the tether that says the shield is the escort's doing, not the fish's own
        if (alpha > 0f && orbitAnchor != null && !orbitAnchor.isExpired()) {
            float pulse = 0.25f + 0.15f * (float) Math.sin(time * 6f);
            Disc.draw(loc.x, loc.y, 10f, shieldColor, pulse * alpha, 0f, true);

            Vector2f anchorLoc = orbitAnchor.getLocation();
            Vector2f mid = new Vector2f((loc.x + anchorLoc.x) * 0.5f,
                    (loc.y + anchorLoc.y) * 0.5f);
            Disc.draw(mid.x, mid.y, ORBIT_RADIUS * 0.45f, shieldColor,
                    0.08f * alpha, 0f, true);
        }

        if (alpha > 0f && LegendaryShields.isShielded(getLegendaryVisualSource())) {
            // a soap bubble, not a plate: an all-but-empty middle, a film that thickens
            // toward the rim, a twin rim breathing slightly - the lens does the rest
            float pulse = 0.96f + 0.04f * (float) Math.sin(time * 2.1f);
            float breathe = 0.85f + 0.15f * (float) Math.sin(time * 3f);
            Disc.draw(loc.x, loc.y, LegendaryShields.SHIELD_RADIUS * pulse, shieldColor,
                    0.012f * alpha, 0.09f * alpha * breathe, true);
            Disc.drawOutline(loc.x, loc.y, LegendaryShields.SHIELD_RADIUS * pulse, shieldColor,
                    0.4f * alpha * breathe, 1.5f);
            Disc.drawOutline(loc.x, loc.y, LegendaryShields.SHIELD_RADIUS * pulse * 0.9f,
                    shieldColor,
                    0.12f * alpha, 1f);

            // One extra ring per stored charge.
            int rings = LegendaryShields.getStackedRings(this);
            for (int i = 1; i <= rings; i++) {
                Disc.drawOutline(loc.x, loc.y,
                        LegendaryShields.SHIELD_RADIUS * pulse + STACK_RING_GAP * i,
                        shieldColor, 0.3f * alpha, 1.2f);
            }
        }

        renderShieldFlash(alpha, loc, shieldColor, LegendaryShields.SHIELD_RADIUS);

        // the flare call: a shockwave ring run out to the full pull radius, so the
        // reach of the summons is drawn rather than told
        if (alpha > 0f && flareRing > 0f) {
            float p = 1f - flareRing / FLARE_RING_SECONDS;
            float radius = LegendaryShields.FLARE_PULL_RANGE * p;
            float fade = (1f - p) * alpha;
            Disc.drawOutline(loc.x, loc.y, radius, shieldColor, fade * 0.7f, 3f);
            Disc.drawOutline(loc.x, loc.y, radius * 0.9f, shieldColor, fade * 0.3f, 1.5f);
            Disc.draw(loc.x, loc.y, LegendaryShields.SHIELD_RADIUS * (1f + 2f * p),
                    shieldColor, fade * 0.45f, 0f, true);
        }
    }

    protected void renderShieldFlash(float alpha, Vector2f loc, Color color, float radius) {
        if (alpha <= 0f || shieldFlash <= 0f) return;
        float f = shieldFlash / SHIELD_FLASH_SECONDS;
        float ring = radius * (1f + 1.2f * (1f - f));
        Disc.drawOutline(loc.x, loc.y, ring, color, f * alpha, 3f);
    }
}
