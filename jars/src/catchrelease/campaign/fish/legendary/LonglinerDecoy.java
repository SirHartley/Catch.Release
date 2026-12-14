package catchrelease.campaign.fish.legendary;

import catchrelease.achievements.Achievements;
import catchrelease.config.FishingSounds;
import catchrelease.abilities.searchlight.ability.SearchlightAbilityPlugin;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.entities.FishEntityPlugin;
import catchrelease.campaign.fish.fisherman.*;
import catchrelease.campaign.fish.ships.FishingShips;
import catchrelease.helper.loading.FishSpecLoader;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.util.Misc;
import org.lazywizard.lazylib.MathUtils;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;

public class LonglinerDecoy implements EveryFrameScript {

    public static final String DECOY_FLAG = "$catchrelease_longliner_decoy";
    public static final String BOAT_KEY = "$catchrelease_longliner_boat";
    public static final String SOUND_FOUND = "catchrelease_longliner_found";
    public static final float CHECK_SECONDS = 0.5f;

    public static final float REVEAL_RADIUS_SHARE = 0.8f;
    public static final float REVEAL_DRIFT_SECONDS = 3f;
    public static final float REVEAL_ALERT_DELAY_SECONDS = 0.3f;
    public static final float REVEAL_DRIFT_SPEED = 35f;
    public static final float RUN_TARGET_RANGE = 7000f;

    protected float checkTimer;

    protected static class RevealDrift implements EveryFrameScript {

        protected final SectorEntityToken mote;
        protected final Vector2f velocity;
        protected float elapsed;
        protected boolean alerted;
        protected boolean done;

        protected RevealDrift(SectorEntityToken mote, Vector2f velocity) {
            this.mote = mote;
            this.velocity = velocity;
        }

        @Override
        public boolean isDone() {
            return done;
        }

        @Override
        public boolean runWhilePaused() {
            return false;
        }

        @Override
        public void advance(float amount) {
            if (done) return;
            if (mote == null || mote.isExpired() || mote.getContainingLocation() == null) {
                done = true;
                return;
            }

            float before = elapsed;
            elapsed += amount;

            float drift = Math.min(elapsed, REVEAL_DRIFT_SECONDS)
                    - Math.min(before, REVEAL_DRIFT_SECONDS);
            if (drift > 0f) {
                Vector2f at = mote.getLocation();
                LegendaryStarAvoidance.move(mote,
                        FishSpecLoader.getFishSpec(LonglinerShield.SPECIES),
                        new Vector2f(at.x + velocity.x * drift, at.y + velocity.y * drift), 0f);
            }

            if (!alerted && elapsed >= REVEAL_DRIFT_SECONDS) alert();
            done = elapsed >= REVEAL_DRIFT_SECONDS + REVEAL_ALERT_DELAY_SECONDS;
        }

        protected void alert() {
            if (mote.isInCurrentLocation()) {
                FishingSounds.playSound(
                        SOUND_FOUND, 1f, 1f, mote.getLocation(), Misc.ZERO);
                LegendaryShields.say(mote, "!", catchrelease.campaign.fish.data.FishRarity.LEGENDARY.color);
            }
            alerted = true;
        }
    }

    public static void register() {
        Global.getSector().addTransientScript(new LonglinerDecoy());

        // a decoy whose booking was lost must not stand around as a second boat
        Object booked = Global.getSector().getMemoryWithoutUpdate().get(BOAT_KEY);
        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            for (CampaignFleetAPI fleet : new ArrayList<>(system.getFleets())) {
                if (isDecoyBoat(fleet) && fleet != booked) retire(fleet);
            }
        }
    }

    public static boolean isDecoyBoat(CampaignFleetAPI fleet) {
        return fleet != null && fleet.getMemoryWithoutUpdate().getBoolean(DECOY_FLAG);
    }

    /** The boat is the only way this species enters the water - never the spawner. */
    public static boolean spawnsAsBoat(FishSpec spec) {
        return spec != null && LonglinerShield.SPECIES.equals(spec.id);
    }

    @Override
    public boolean isDone() {
        return false;
    }

    @Override
    public boolean runWhilePaused() {
        return false;
    }

    @Override
    public void advance(float amount) {
        CampaignFleetAPI boat = getBoat();

        checkTimer -= amount;
        if (checkTimer <= 0f) {
            checkTimer = CHECK_SECONDS;
            reconcile(boat);
            boat = getBoat();
        }

        // the lamp test runs every frame while the boat shares the player's system
        if (boat != null && !LegendaryChases.isCaught(LonglinerShield.SPECIES)
                && !LegendaryChases.isRevealed(LonglinerShield.SPECIES) && isPlayerWith(boat)
                && SearchlightAbilityPlugin.isInsideBeam(boat.getLocation(), REVEAL_RADIUS_SHARE)) {
            reveal(boat);
        }
    }

    protected void reconcile(CampaignFleetAPI boat) {
        FishSpec spec = FishSpecLoader.getFishSpec(LonglinerShield.SPECIES);
        if (spec == null) return;

        String hostId = LegendaryChases.isCaught(spec.id)
                ? null : LegendaryChases.getHostSystemId(spec);
        boolean wanted = hostId != null
                && !LegendaryChases.isRevealed(spec.id);

        if (boat != null) {
            boolean placed = boat.getContainingLocation() != null
                    && boat.getContainingLocation().getId().equals(hostId);
            if (wanted && placed) return;

            retire(boat);
        }

        if (hostId == null) return;

        StarSystemAPI host = null;
        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (system.getId().equals(hostId)) {
                host = system;
                break;
            }
        }
        if (!wanted) {
            if (host != null && host == Global.getSector().getCurrentLocation()
                    && !LegendarySpawns.hasMote(host, spec.id)) abandon(host);
            return;
        }
        if (host != null) spawnBoat(host);
    }

    protected CampaignFleetAPI getBoat() {
        Object stored = Global.getSector().getMemoryWithoutUpdate().get(BOAT_KEY);
        if (stored instanceof CampaignFleetAPI fleet
                && isDecoyBoat(fleet)) {
            if (!fleet.isExpired() && fleet.isAlive() && fleet.getContainingLocation() != null
                    && fleet.getContainingLocation().getFleets().contains(fleet)) return fleet;
            retire(fleet);
        }

        return null;
    }

    protected boolean isPlayerWith(CampaignFleetAPI boat) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();

        return player != null && boat.getContainingLocation() != null
                && boat.getContainingLocation() == player.getContainingLocation();
    }

    protected void spawnBoat(StarSystemAPI system) {
        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(
                FishermanConstants.FACTION, FishermanConstants.FLEET_NAME, true);

        for (String variant : FishermanConstants.SHIPS) {
            fleet.getFleetData().addFleetMember(
                    Global.getFactory().createFleetMember(FleetMemberType.SHIP, variant));
        }
        FishingShips.addBoats(fleet, FishermanConstants.BOATS);

        fleet.getFleetData().sort();
        fleet.forceSync();
        fleet.setTransponderOn(true);
        // the fisherman flag buys every interaction; the decoy flag keeps the real
        // spawner's reconciliation and retirement from ever counting this boat
        fleet.getMemoryWithoutUpdate().set(FishermanConstants.FLEET_FLAG, true);
        fleet.getMemoryWithoutUpdate().set(DECOY_FLAG, true);

        FishermanIdentity.crew(fleet);

        Vector2f at = MathUtils.getPointOnCircumference(new Vector2f(),
                MathUtils.getRandomNumberInRange(3000f, 9000f),
                MathUtils.getRandomNumberInRange(0f, 360f));
        at = OuterReaches.place(system, at);

        system.addEntity(fleet);
        fleet.setLocation(at.x, at.y);

        // the core-boat behaviour wanders the outer reaches leg by leg and never leaves
        fleet.addScript(new CoreFisherBehavior(fleet));

        Global.getSector().getMemoryWithoutUpdate().set(BOAT_KEY, fleet);
    }

    protected void reveal(CampaignFleetAPI boat) {
        LocationAPI where = boat.getContainingLocation();
        if (where == null) return;
        Achievements.complete(Achievements.WRONG_BOAT);
        Vector2f loc = new Vector2f(boat.getLocation());
        Vector2f driftVelocity = getRevealDriftVelocity(boat);

        retire(boat);

        Vector2f runTo = MathUtils.getPointOnCircumference(loc, RUN_TARGET_RANGE,
                MathUtils.getRandomNumberInRange(0f, 360f));
        FishEntityPlugin.Params params = new FishEntityPlugin.Params(
                runTo, LonglinerShield.SPECIES);
        params.movementDelay = REVEAL_DRIFT_SECONDS + REVEAL_ALERT_DELAY_SECONDS;

        SectorEntityToken mote = where.addCustomEntity(
                Misc.genUID(), "Mote", "catchrelease_Mote", null,
                params);
        mote.setLocation(loc.x, loc.y);
        LegendaryStarAvoidance.confine(mote, FishSpecLoader.getFishSpec(LonglinerShield.SPECIES));
        mote.addScript(new RevealDrift(mote, driftVelocity));

        LegendaryChases.noteRevealed(LonglinerShield.SPECIES);
    }

    protected Vector2f getRevealDriftVelocity(CampaignFleetAPI boat) {
        Vector2f direction = boat.getVelocity() == null
                ? new Vector2f() : new Vector2f(boat.getVelocity());

        if (direction.lengthSquared() < 1f) {
            Vector2f destination = boat.getMoveDestination();
            if (destination != null) {
                direction.set(destination.x - boat.getLocation().x,
                        destination.y - boat.getLocation().y);
            }
        }

        if (direction.lengthSquared() < 1f) {
            FleetAssignmentDataAPI assignment = boat.getCurrentAssignment();
            SectorEntityToken target = assignment == null ? null : assignment.getTarget();
            if (target != null) {
                direction.set(target.getLocation().x - boat.getLocation().x,
                        target.getLocation().y - boat.getLocation().y);
            }
        }

        if (direction.lengthSquared() < 1f) {
            direction = MathUtils.getPointOnCircumference(
                    null, 1f, boat.getFacing());
        }

        direction.normalise();
        direction.scale(REVEAL_DRIFT_SPEED);
        return direction;
    }

    protected static void retire(CampaignFleetAPI boat) {
        LocationAPI where = boat.getContainingLocation();
        for (EveryFrameScript script : boat.getScripts()) {
            if (script instanceof FishermanBehavior behavior) behavior.unload();
        }
        FishermanShelf.releaseFor(boat);
        FishermanMapIcon.removeFor(boat);

        boat.setAI(null);
        if (!boat.isExpired()) boat.despawn();
        if (where != null) where.removeEntity(boat);
        boat.setExpired(true);

        if (Global.getSector().getMemoryWithoutUpdate().get(BOAT_KEY) == boat) {
            Global.getSector().getMemoryWithoutUpdate().unset(BOAT_KEY);
        }
    }

    public static void abandon(StarSystemAPI system) {
        if (system == null) return;
        for (SectorEntityToken mote : new ArrayList<>(system.getEntitiesWithTag(FishEntityPlugin.MOTE_TAG))) {
            if (mote.getCustomPlugin() instanceof FishEntityPlugin fish
                    && LonglinerShield.SPECIES.equals(fish.getFishId())) {
                system.removeEntity(mote);
                mote.setExpired(true);
            }
        }
        for (CampaignFleetAPI boat : new ArrayList<>(system.getFleets())) {
            if (isDecoyBoat(boat)) retire(boat);
        }
        Object booked = Global.getSector().getMemoryWithoutUpdate().get(BOAT_KEY);
        if (booked instanceof CampaignFleetAPI boat && isDecoyBoat(boat)
                && (boat.getContainingLocation() == null || boat.getContainingLocation() == system)) {
            retire(boat);
        }
        LegendaryChases.relocateAfterFailure(FishSpecLoader.getFishSpec(LonglinerShield.SPECIES), system.getId());
    }
}
