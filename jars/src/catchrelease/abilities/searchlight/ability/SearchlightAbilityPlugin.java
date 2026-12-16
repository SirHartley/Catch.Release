package catchrelease.abilities.searchlight.ability;

import catchrelease.abilities.FishingRigs;
import catchrelease.config.Setting;
import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.campaign.fish.entities.FishEntityPlugin;
import catchrelease.campaign.fish.fisherman.chain.CaptainsFleet;
import catchrelease.campaign.ponds.constants.PondConstants;
import catchrelease.campaign.ponds.terrain.MaskedFishingPondTerrainPlugin;
import catchrelease.helper.math.CircularArc;
import catchrelease.memory.upgrades.StatIds;
import catchrelease.memory.upgrades.UpgradeManager;
import catchrelease.abilities.searchlight.rendering.SearchlightImpressionRenderer;
import catchrelease.abilities.searchlight.scripts.Searchlight;
import catchrelease.abilities.searchlight.scripts.NeedleSensor;
import catchrelease.abilities.searchlight.scripts.NeutrinoLens;
import catchrelease.campaign.fish.tackle.Tackle;
import catchrelease.campaign.fish.tackle.TackleEffects;
import catchrelease.campaign.fish.tackle.TackleManager;
import lunalib.lunaUtil.campaign.LunaCampaignRenderer;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.abilities.BaseToggleAbility;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.util.vector.Vector2f;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class SearchlightAbilityPlugin extends BaseToggleAbility {

    public static final String ABILITY_ID = "catchrelease_searchlights";

    public static float DETECTABILITY_PERCENT = 100f;
    public static float SPOOL_UP_TIME = 1.5f;
    public static float SEARCHLIGHT_ACTIVATION_PAUSE = 1f;
    public static final float SLOW_LINGER = 0.5f;

    private float timePassed = 0f;
    private int lightsToActivate = 0;
    private boolean spoolDone = false;
    private List<Searchlight> activeSearchlights = new ArrayList<>();
    private List<CircularArc> searchlightArcs = new ArrayList<>();

    private transient SearchlightImpressionRenderer impressionRenderer;
    private transient LocationAPI activationLocation;
    private transient NeedleSensor needleSensor;
    private transient NeutrinoLens neutrinoLens;
    private transient CaptainsFleet.LampTimer captainLamps;

    private transient LocationAPI proximityLocation;
    private transient long pondStateVersion;
    private transient boolean nearActivePond;

    @Override
    protected Object readResolve() {
        super.readResolve();

        impressionRenderer = null;
        activationLocation = null;
        needleSensor = null;
        captainLamps = null;
        proximityLocation = null;

        return this;
    }

    public static boolean isLit(SectorEntityToken mote) {
        SearchlightImpressionRenderer renderer = getImpressions();

        return renderer != null && mote != null && renderer.getMarkStrength(mote) > 0f;
    }

    public static boolean isDetected(SectorEntityToken mote) {
        SearchlightImpressionRenderer renderer = getImpressions();

        return renderer != null && mote != null && renderer.getDentStrength(mote) > 0f;
    }

    public static float getRevealStrength(SectorEntityToken mote) {
        SearchlightImpressionRenderer renderer = getImpressions();
        return renderer == null ? 0f : renderer.getRevealStrength(mote);
    }

    /** Strongest player beam at a raw position - a pure geometry test, any target. */
    public static float getBeamStrengthAt(Vector2f at) {
        CampaignFleetAPI fleet = Global.getSector() == null
                ? null : Global.getSector().getPlayerFleet();
        if (fleet == null || at == null) return 0f;

        AbilityPlugin ability = fleet.getAbility(ABILITY_ID);
        if (!(ability instanceof SearchlightAbilityPlugin lamps)) return 0f;

        float best = 0f;
        for (Searchlight light : lamps.activeSearchlights) {
            best = Math.max(best, light.getLitStrength(at));
        }

        return best;
    }

    public static boolean isInsideBeam(Vector2f at, float radiusShare) {
        CampaignFleetAPI fleet = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
        if (fleet == null || at == null
                || !(fleet.getAbility(ABILITY_ID) instanceof SearchlightAbilityPlugin lamps)
                || !lamps.isRuntimeCurrent()) return false;

        for (Searchlight light : lamps.activeSearchlights) {
            if (light.isRuntimeCurrent() && light.contains(at, radiusShare)) return true;
        }
        return false;
    }

    protected static SearchlightImpressionRenderer getImpressions() {
        CampaignFleetAPI fleet = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
        if (fleet == null) return null;

        AbilityPlugin ability = fleet.getAbility(ABILITY_ID);
        if (!(ability instanceof SearchlightAbilityPlugin)) return null;

        return ((SearchlightAbilityPlugin) ability).impressionRenderer;
    }

    public static float getBeamVisibilityAt(Vector2f at) {
        return snapshotBeams().getVisibilityAt(at);
    }

    // Take once per render pass and query per point; the lookups behind it are constant within a frame.
    public static BeamSnapshot snapshotBeams() {
        CampaignFleetAPI fleet = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
        if (fleet == null || !(fleet.getAbility(ABILITY_ID) instanceof SearchlightAbilityPlugin lamps)
                || !lamps.isRuntimeCurrent()) return BeamSnapshot.EMPTY;

        List<Searchlight.Beam> beams = new ArrayList<>();
        List<Float> alphas = new ArrayList<>();
        for (Searchlight light : lamps.activeSearchlights) {
            if (!light.isRuntimeCurrent()) continue;

            float visible = catchrelease.campaign.fish.legendary.LegendaryHaunt.getMantaLampAlpha(light.getRenderLoc());
            if (visible <= 0f) continue;

            beams.add(light.snapshot());
            alphas.add(visible);
        }

        return beams.isEmpty() ? BeamSnapshot.EMPTY : new BeamSnapshot(beams, alphas);
    }

    public static final class BeamSnapshot {

        public static final BeamSnapshot EMPTY = new BeamSnapshot(List.of(), List.of());

        protected final Searchlight.Beam[] beams;
        protected final float[] alphas;

        protected BeamSnapshot(List<Searchlight.Beam> beams, List<Float> alphas) {
            this.beams = beams.toArray(new Searchlight.Beam[0]);
            this.alphas = new float[alphas.size()];
            for (int i = 0; i < this.alphas.length; i++) this.alphas[i] = alphas.get(i);
        }

        public boolean isEmpty() {
            return beams.length == 0;
        }

        public boolean mayLight(float x, float y, float radius) {
            for (int i = 0; i < beams.length; i++) {
                if (alphas[i] > 0f && beams[i].mayLight(x, y, radius)) return true;
            }
            return false;
        }

        public float getVisibilityAt(Vector2f at) {
            if (at == null) return 0f;

            float best = 0f;
            for (int i = 0; i < beams.length; i++) {
                float reveal = Math.min(1f, beams[i].getLitStrength(at) * 3f);
                best = Math.max(best, reveal * alphas[i]);
            }
            return best;
        }
    }

    @Override
    protected void activateImpl() {
        if (needleSensor != null) needleSensor.clear();
        teardownRuntime(false);

        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || fleet.getContainingLocation() == null) return;

        activationLocation = fleet.getContainingLocation();
        timePassed = 0f;
        lightsToActivate = getSearchlightNum();
        spoolDone = false;

        ensureImpressionRenderer();

        float size = Searchlight.getArea();
        float radius = size * 2f;

        // even share of the full circle per light, in world degrees (arcs don't track fleet heading)
        float areaPerLight = 360f / lightsToActivate;

        for (int i = 0; i < lightsToActivate; i++) {
            float minAngle = areaPerLight * i;

            searchlightArcs.add(new CircularArc(fleet.getLocation(), radius,
                    minAngle, minAngle + areaPerLight));
        }
    }

    @Override
    public void advance(float amount) {
        refreshPondProximity(getFleet());
        super.advance(amount);
        if (needleSensor == null && getFleet() == Global.getSector().getPlayerFleet()
                && TackleManager.effects(Tackle.Fit.SEARCHLIGHT).has(Tackle.NEEDLE_SENSOR)) {
            needleSensor = new NeedleSensor(this);
        }
        if (needleSensor != null) needleSensor.advance(amount);
        if ((neutrinoLens == null || neutrinoLens.isExpired())
                && getFleet() == Global.getSector().getPlayerFleet() && NeutrinoLens.isFitted()) {
            neutrinoLens = new NeutrinoLens();
            LunaCampaignRenderer.addTransientRenderer(neutrinoLens);
        }
        if (getFleet() == Global.getSector().getPlayerFleet()) {
            if (captainLamps == null) captainLamps = new CaptainsFleet.LampTimer();
            captainLamps.advance(this, amount);
        }
    }

    @Override
    protected void applyEffect(float amount, float level) {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null) {
            if (level <= 0f) teardownRuntime(false);
            return;
        }

        if (level <= 0f || !isActive()) {
            unapplyFleetEffect(fleet);
            return;
        }

        if (activationLocation == null) activationLocation = fleet.getContainingLocation();
        bindActiveLights(fleet);
        ensureImpressionRenderer();

        if (!isRuntimeCurrent()) {
            deactivate();
            return;
        }

        timePassed += amount;

        if (!spoolDone && timePassed > SPOOL_UP_TIME * Setting.LAMP_ACTIVATION.mult()){
            timePassed = 0;
            spoolDone = true;
        }

        if (spoolDone && lightsToActivate > 0 && timePassed > SEARCHLIGHT_ACTIVATION_PAUSE * Setting.LAMP_ACTIVATION.mult()){
            if (addSearchlight()) {
                lightsToActivate--;
            } else {
                // Stop this launch sequence if its remaining arcs are unavailable.
                lightsToActivate = 0;
            }
            timePassed = 0f;
        }

        applyBeamSlow(fleet);

        fleet.getStats().getDetectedRangeMod().modifyPercent(getModId(), DETECTABILITY_PERCENT * level, "Breach Lights");
    }

    protected void ensureImpressionRenderer() {
        if (activationLocation == null) return;

        if (impressionRenderer == null || impressionRenderer.isExpired()) {
            impressionRenderer = new SearchlightImpressionRenderer(activeSearchlights,
                    this, activationLocation);
        }

        if (!LunaCampaignRenderer.hasRenderer(impressionRenderer)) {
            LunaCampaignRenderer.addTransientRenderer(impressionRenderer);
        }
    }

    protected void bindActiveLights(CampaignFleetAPI fleet) {
        activeSearchlights.removeIf(light -> light == null || light.isDone());
        for (Searchlight light : activeSearchlights) {
            light.bindOwner(this, fleet, activationLocation);
        }
    }

    protected void applyBeamSlow(CampaignFleetAPI fleet) {
        float slow = UpgradeManager.getValue(StatIds.SEARCHLIGHT_SLOW, 0f);
        if (slow <= 0f || activeSearchlights.isEmpty()) return;
        if (fleet.getContainingLocation() == null) return;

        for (SectorEntityToken mote : fleet.getContainingLocation()
                .getEntitiesWithTag(FishEntityPlugin.MOTE_TAG)) {
            if (mote.isExpired()) continue;
            if (!(mote.getCustomPlugin() instanceof FishEntityPlugin fish)) continue;

            boolean lit = false;
            for (Searchlight light : activeSearchlights) {
                if (light.isDone()) continue;

                if (light.getLitStrength(mote.getLocation()) > 0f) {
                    lit = true;
                    break;
                }
            }

            if (lit) fish.applyBlast(0f, slow, SLOW_LINGER);
        }
    }

    private boolean addSearchlight(){
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || activationLocation == null || searchlightArcs.isEmpty()) return false;

        Searchlight searchlight = new Searchlight();
        CircularArc arc = searchlightArcs.remove(0);

        activeSearchlights.add(searchlight);
        searchlight.init(arc, this, fleet, activationLocation);
        fleet.addScript(searchlight);

        return true;
    }

    public static boolean canRunHere(CampaignFleetAPI fleet) {
        if (fleet == null || fleet.getContainingLocation() == null) return false;
        if (fleet.getContainingLocation().isHyperspace()) return false;

        if (fleet.getAbility(ABILITY_ID) instanceof SearchlightAbilityPlugin lamps
                && lamps.getFleet() == fleet) {
            if (lamps.proximityLocation != fleet.getContainingLocation()
                    || lamps.pondStateVersion != MaskedFishingPondTerrainPlugin.getStateVersion()) {
                lamps.refreshPondProximity(fleet);
            }
            return !lamps.nearActivePond;
        }

        return !isNearActivePond(fleet);
    }

    private void refreshPondProximity(CampaignFleetAPI fleet) {
        proximityLocation = fleet == null ? null : fleet.getContainingLocation();
        nearActivePond = proximityLocation != null && !proximityLocation.isHyperspace()
                && isNearActivePond(fleet);
        pondStateVersion = MaskedFishingPondTerrainPlugin.getStateVersion();
    }

    public static boolean isNearActivePond(CampaignFleetAPI fleet) {
        if (fleet == null || fleet.getContainingLocation() == null) return false;

        for (CampaignTerrainAPI pond : fleet.getContainingLocation().getTerrainCopy()) {
            if (!pond.hasTag(MaskedFishingPondTerrainPlugin.TERRAIN_ID)
                    || !(pond.getPlugin() instanceof MaskedFishingPondTerrainPlugin plugin)
                    || !plugin.isActive()) continue;

            if (Misc.getDistance(pond, fleet)
                    < pond.getRadius() * PondConstants.POND_INTERACT_RANGE_MULT) {
                return true;
            }
        }

        return false;
    }

    public static boolean isBreaching() {
        CampaignFleetAPI fleet = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
        if (fleet == null) return false;

        AbilityPlugin ability = fleet.getAbility(ABILITY_ID);

        return ability instanceof SearchlightAbilityPlugin && ((SearchlightAbilityPlugin) ability).isActive();
    }

    private void expireLights(boolean withFade){
        for (Searchlight searchlight : activeSearchlights) {
            if (searchlight != null) searchlight.expire(withFade);
        }
    }

    public boolean hasLitBeam() {
        if (!isRuntimeCurrent()) return false;

        for (Searchlight light : activeSearchlights) {
            if (light != null && light.isRuntimeCurrent()) return true;
        }
        return false;
    }

    public Searchlight getFirstLitBeam() {
        if (!isRuntimeCurrent()) return null;

        for (Searchlight light : activeSearchlights) {
            if (light != null && light.isRuntimeCurrent()) return light;
        }
        return null;
    }

    public boolean owns(Searchlight light) {
        return light != null && activeSearchlights != null && activeSearchlights.contains(light);
    }

    public void recoverRuntimeLocation(LocationAPI location) {
        if (activationLocation == null) activationLocation = location;
    }

    public boolean isRuntimeCurrent() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || activationLocation == null || Global.getSector() == null) return false;

        return isActive()
                && fleet.getAbility(ABILITY_ID) == this
                && fleet.getContainingLocation() == activationLocation
                && Global.getSector().getCurrentLocation() == activationLocation
                && canRunHere(fleet);
    }

    public int getSearchlightNum(){
        return Math.max(1, Math.round(UpgradeManager.getValue(StatIds.SEARCHLIGHT_COUNT, 2f)));
    }

    @Override
    protected void deactivateImpl() {
        // Fade only if the activation is still in the place that owns its coordinates. A location handoff must retire the global renderers immediately.
        CampaignFleetAPI fleet = getFleet();
        boolean withFade = fleet != null && activationLocation != null
                && fleet.getContainingLocation() == activationLocation
                && !fleet.getContainingLocation().isHyperspace();

        teardownRuntime(withFade);
        unapplyFleetEffect(fleet);
    }

    @Override
    protected void cleanupImpl() {
        if (needleSensor != null) needleSensor.clear();
        CampaignFleetAPI fleet = getFleet();
        teardownRuntime(false);
        unapplyFleetEffect(fleet);
    }

    protected void teardownRuntime(boolean withFade) {

        timePassed = 0f;
        lightsToActivate = 0;
        spoolDone = false;

        expireLights(withFade);
        activeSearchlights.clear();
        searchlightArcs.clear();

        if (impressionRenderer != null) {
            impressionRenderer.fadeAndExpire(withFade ? 1f : 0f);
            impressionRenderer = null;
        }

        activationLocation = null;
    }

    protected void unapplyFleetEffect(CampaignFleetAPI fleet) {
        if (fleet == null) return;

        fleet.getStats().getDetectedRangeMod().unmodify(getModId());
    }

    @Override
    public boolean showProgressIndicator() {
        return super.showProgressIndicator();
    }

    @Override
    public boolean showActiveIndicator() {
        return isActive();
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        Color gray = Misc.getGrayColor();
        Color highlight = Misc.getHighlightColor();

        String status = " (off)";
        if (turnedOn) {
            status = " (on)";
        }

        if (!Global.CODEX_TOOLTIP_MODE) {
            LabelAPI title = tooltip.addTitle("Breach Lights" + status);
            title.highlightLast(status);
            title.setHighlightColor(gray);
        } else {
            tooltip.addSpacer(-10f);
        }

        float pad = 10f;

        tooltip.addPara("Sweeps temporary openings through the fabric, exposing fish for the harpoon.", pad);

        addUpgradesToTooltip(tooltip, pad);

        tooltip.addPara("Increases the range at which your fleet is detected by %s.", pad, highlight,
                Misc.getRoundedValue(DETECTABILITY_PERCENT) + "%");

        if (!canRunHere(getFleet())) tooltip.addPara("Cannot be used near an open rupture or in hyperspace.", Misc.getNegativeHighlightColor(), pad);
        else tooltip.addPara("Cannot be used near an open rupture or in hyperspace.", gray, pad);

        addIncompatibleToTooltip(tooltip, expanded);
    }

    protected void addUpgradesToTooltip(TooltipMakerAPI tooltip, float pad) {
        Color highlight = Misc.getHighlightColor();

        TackleEffects fitted = TackleManager.effects(Tackle.Fit.SEARCHLIGHT);
        float area = Searchlight.getArea();
        float speed = UpgradeManager.getValue(StatIds.SEARCHLIGHT_SPEED, 30f);
        if (fitted.fanBeam) speed *= Searchlight.FAN_SWEEP_MULT;

        if (fitted.fanBeam) {
            tooltip.addPara("Lamps: %s    Fan angle: %s", pad, highlight,
                    "" + getSearchlightNum(), Misc.getRoundedValueOneAfterDecimalIfNotWhole(
                            2f * Searchlight.FAN_HALF_ANGLE * area / Searchlight.AREA_FALLBACK) + " degrees");
        } else {
            tooltip.addPara("Lamps: %s    Beam radius: %s", pad, highlight,
                    "" + getSearchlightNum(), Misc.getRoundedValue(area) + " units");
        }
        tooltip.addPara("Sweep speed: %s", 3f, highlight,
                Misc.getRoundedValueOneAfterDecimalIfNotWhole(speed) + " units/s");

        float detect = UpgradeManager.getValue(StatIds.SEARCHLIGHT_DETECT_RADIUS,
                FishConstants.IMPRESSION_DETECT_FALLBACK);
        if (detect > 0f) {
            tooltip.addPara("Detects hidden fish within %s of each lamp's aim point.", 3f, highlight,
                    Misc.getRoundedValue(detect) + " units");
        }

        float track = UpgradeManager.getValue(StatIds.SEARCHLIGHT_TRACK_TIME, 0f);
        if (track > 0f) {
            tooltip.addPara("Fish remain visible for up to %s after illumination.",
                    3f, highlight, Misc.getRoundedValueOneAfterDecimalIfNotWhole(track) + " seconds");
        }

        float rarityWeight = TackleManager.effects(Tackle.Fit.DRONE).rarityBias
                + UpgradeManager.getValue(StatIds.SEARCHLIGHT_RARE_CHANCE, 0f);
        if (rarityWeight != 1f) {
            tooltip.addPara("Equipment rarity weighting: %s per tier above common.", 3f, highlight,
                    String.format(java.util.Locale.ROOT, "x%.2f", rarityWeight));
        }

        float slow = UpgradeManager.getValue(StatIds.SEARCHLIGHT_SLOW, 0f);
        if (slow > 0f) {
            tooltip.addPara("Slows surfaced fish in the beam by %s.", 3f, highlight,
                    Math.round(slow * 100f) + "%");
        }

        if (!fitted.isEmpty()) tooltip.addPara("Fitted: %s", pad, highlight, fitted.getNames());
        FishingRigs.addInactiveModules(tooltip, Tackle.Fit.SEARCHLIGHT, 3f);
        if (fitted.lockTime > 0f) {
            tooltip.addPara("Tracks each contact for %s; %s between locks.", 3f, highlight,
                    Misc.getRoundedValueOneAfterDecimalIfNotWhole(fitted.lockTime) + " seconds",
                    Misc.getRoundedValueOneAfterDecimalIfNotWhole(Searchlight.LOCK_COOLDOWN) + " seconds");
        }
        if (fitted.fanBeam) {
            tooltip.addPara("Fan beams weaken toward their edges and tips.", 3f);
        }
        if (fitted.has(Tackle.NEEDLE_SENSOR)) {
            tooltip.addPara("Passive sensor: occasional ripples while lamps are off.", 3f);
        }
        if (fitted.lampTreasureChanceMult != 1f) {
            tooltip.addPara("Bycatch chance on lamp catches: %s.", 3f, highlight,
                    "x" + Misc.getRoundedValueOneAfterDecimalIfNotWhole(fitted.lampTreasureChanceMult));
        }
        if (fitted.has(Tackle.NEUTRINO_LENS)) {
            tooltip.addPara("With the Neutrino Detector on: coloured spikes for rare, epic and legendary patterns.", 3f);
        }
    }

    public boolean isUsable() {
        if (!super.isUsable()) return false;
        if (getFleet() == null) return false;

        CampaignFleetAPI fleet = getFleet();

        if (!fleet.isAIMode() && !canRunHere(fleet)) return false;

        return true;
    }

    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void fleetLeftBattle(BattleAPI battle, boolean engagedInHostilities) {
    }

    @Override
    public void fleetJoinedBattle(BattleAPI battle) {
        if (!battle.isPlayerInvolved()) {
            deactivate();
        }
    }
}
