package catchrelease.campaign.fish.legendary;

import catchrelease.campaign.fish.fisherman.chain.LegendaryHunt;
import catchrelease.campaign.fish.data.FishHabitat;
import catchrelease.campaign.fish.data.FishGrade;
import catchrelease.campaign.fish.data.FishRarity;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.data.SectorRegion;
import catchrelease.campaign.fish.fisherman.OuterReaches;
import catchrelease.campaign.fish.map.FishPresence;
import catchrelease.campaign.fish.tutorial.FishingIntro;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Every legendary is one fish, somewhere. It holds exactly one host system at a time,
 * re-occurs there until caught, moves on ninety days after a sighting, and once landed
 * it never spawns again. {@link catchrelease.campaign.fish.data.FishRanges} answers all
 * legendary range questions from here instead of the sheet's quadrants.
 */
public class LegendaryChases {

    public static final String KEY = "$catchrelease_legendary_chases";
    public static final float RELOCATION_DAYS = 90f;
    public static final int MAX_SCARS = FishGrade.EXCEPTIONAL.rank - FishGrade.TERRIBLE.rank;

    public static class Chase implements Serializable {

        public String systemId;
        public int residency;
        public long seenAt;
        public boolean caught;

        // permanent memory that the player saw through this particular disguise
        public boolean encountered;

        public boolean revealed;
        // Keep systemId excluded until another host is available.
        public boolean relocationPending;

        // Cleared when an abandoned haunt returns the fish to patrol.
        public boolean provoked;
        public boolean roaming;
        public int scars;

        // shield bookkeeping, semantics per species in LegendaryShields:
        // units = orbit motes or deflection charges, -1 until first initialised
        public boolean shieldPopped;
        public int shieldUnits = -1;
        public long shieldStampAt;

        public int longlinerBroken;
        public float longlinerRotation;

        public int addScar() {
            if (!caught) scars = Math.min(MAX_SCARS, scars + 1);
            return scars;
        }

        public void resetEncounter() {
            if (caught) return;
            provoked = false;
            roaming = false;
            scars = 0;
            shieldPopped = false;
            shieldUnits = -1;
            shieldStampAt = 0L;
            longlinerBroken = 0;
            longlinerRotation = 0f;
        }
    }

    /** Ledger row without host assignment - shield state may be read before a host exists. */
    public static Chase getState(String speciesId) {
        if (speciesId == null || Global.getSector() == null) return new Chase();

        return getLedger().computeIfAbsent(speciesId, k -> new Chase());
    }

    public static boolean matches(FishSpec spec, LocationAPI where) {
        if (where == null || !FishingIntro.isComplete()) return false;

        Chase chase = getChase(spec);
        if (chase == null || chase.caught || chase.relocationPending || chase.systemId == null) return false;

        return chase.systemId.equals(where.getId())
                && (!LegendaryShields.DAWN_SPECIES.equals(spec.id)
                || where instanceof StarSystemAPI system && FalseDawnOrbit.isEligible(system));
    }

    public static boolean isCaught(String speciesId) {
        Chase chase = speciesId == null ? null : getLedger().get(speciesId);

        return chase != null && chase.caught;
    }

    public static String getHostSystemId(FishSpec spec) {
        if (!FishingIntro.isComplete()) return null;

        Chase chase = getChase(spec);

        return chase == null || chase.caught || chase.relocationPending ? null : chase.systemId;
    }

    // Reads the ledger directly: getChase() may assign or move hosts, which range lookups must not do.
    public static int countHostedIn(String systemId) {
        if (systemId == null || !FishingIntro.isComplete()) return 0;

        int count = 0;
        for (Chase chase : getLedger().values()) {
            if (chase != null && !chase.caught && !chase.relocationPending
                    && systemId.equals(chase.systemId)) count++;
        }

        return count;
    }

    public static boolean isCurrentResidency(String speciesId, String systemId, int residency) {
        // Rumor expiry is also read during habitat selection; do not assign or move hosts here.
        Chase chase = getLedger().get(speciesId);
        return chase != null && !chase.caught && !chase.relocationPending && systemId != null
                && systemId.equals(chase.systemId) && residency == chase.residency;
    }

    public static void noteSeen(FishSpec spec) {
        Chase chase = getChase(spec);
        if (chase == null || chase.caught) return;

        chase.seenAt = Global.getSector().getClock().getTimestamp();
    }

    public static void noteRevealed(String speciesId) {
        Chase chase = speciesId == null ? null : getLedger().get(speciesId);
        if (chase == null || chase.caught) return;

        chase.revealed = true;
        chase.encountered = true;
    }

    public static boolean wasEncountered(String speciesId) {
        Chase chase = speciesId == null ? null : getLedger().get(speciesId);

        return chase != null && chase.encountered;
    }

    public static boolean isRevealed(String speciesId) {
        Chase chase = speciesId == null ? null : getLedger().get(speciesId);

        return chase != null && chase.revealed;
    }

    public static boolean isProvoked(String speciesId) {
        Chase chase = speciesId == null ? null : getLedger().get(speciesId);

        return chase != null && chase.provoked;
    }

    public static void relocateAfterFailure(FishSpec spec, String failedSystemId) {
        if (spec == null || failedSystemId == null) return;
        Chase chase = getState(spec.id);
        if (chase.caught || !failedSystemId.equals(chase.systemId) || chase.relocationPending) return;

        chase.resetEncounter();
        chase.revealed = false;
        chase.seenAt = 0L;
        chase.relocationPending = true;
        getChase(spec);
    }

    public static void onCatch(catchrelease.campaign.fish.data.FishCatch specimen) {
        if (specimen == null) return;

        FishSpec spec = specimen.getSpec();
        if (spec == null || spec.rarity != FishRarity.LEGENDARY) return;

        noteCaught(spec.id);
    }

    public static void noteCaught(String speciesId) {
        if (speciesId == null || Global.getSector() == null) return;

        Chase chase = getLedger().computeIfAbsent(speciesId, k -> new Chase());
        boolean first = !chase.caught;
        chase.caught = true;
        chase.encountered = true;
        chase.systemId = null;

        if (first) LegendaryHunt.noteCaught(speciesId);
    }

    protected static Chase getChase(FishSpec spec) {
        if (spec == null || spec.rarity != FishRarity.LEGENDARY
                || Global.getSector() == null) {
            return null;
        }

        Map<String, Chase> ledger = getLedger();
        Chase chase = ledger.get(spec.id);

        if (chase == null) {
            chase = new Chase();
            chase.systemId = pickHost(spec, null);
            ledger.put(spec.id, chase);
        } else if (!chase.caught && chase.systemId == null) {
            // a row created through getState carries no host; without this repair such
            // a species can never spawn and never haunt - silently, forever
            chase.systemId = pickHost(spec, null);
        } else if (!chase.caught && (chase.relocationPending || !isPlayerIn(chase.systemId)
                && (isDueToMove(chase) || isDoneHiding(spec, chase)
                || LegendaryShields.DAWN_SPECIES.equals(spec.id) && !FalseDawnOrbit.isEligible(chase.systemId)))) {
            String previousHost = chase.systemId;
            String nextHost = pickHost(spec, previousHost);
            // A failed hunt must not fall back to the same system when no alternative exists.
            if (chase.relocationPending && java.util.Objects.equals(previousHost, nextHost)) return chase;
            chase.systemId = nextHost;
            if (!java.util.Objects.equals(previousHost, chase.systemId)) chase.residency++;
            chase.relocationPending = false;
            chase.seenAt = 0L;
            chase.revealed = false;
            chase.resetEncounter();
        }

        return chase;
    }

    /** A blown Longliner disguise does not wait ninety days: it moves the moment the
     *  player leaves the system, and the new water gets a fresh boat. */
    protected static boolean isDoneHiding(FishSpec spec, Chase chase) {
        return chase.revealed
                && LonglinerShield.SPECIES.equals(spec.id);
    }

    protected static boolean isDueToMove(Chase chase) {
        return chase.seenAt > 0L && Global.getSector().getClock()
                .getElapsedDaysSince(chase.seenAt) >= RELOCATION_DAYS;
    }

    protected static boolean isPlayerIn(String systemId) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();

        return player != null && systemId != null
                && player.getContainingLocation() != null
                && systemId.equals(player.getContainingLocation().getId());
    }

    protected static String pickHost(FishSpec spec, String avoid) {
        if (LegendaryShields.DAWN_SPECIES.equals(spec.id)) return FalseDawnOrbit.pickHost(avoid);
        String host = pickHost(spec, avoid, false);
        if (host != null) return host;

        // only a sector with no unsettled candidate at any rung falls back to settled space
        host = pickHost(spec, avoid, true);

        return host != null ? host : avoid;
    }

    protected static String pickHost(FishSpec spec, String avoid, boolean allowPopulated) {
        boolean abyssal = spec.regions.contains(SectorRegion.ABYSSAL);

        // sheet gates first; a sector that never rolled a matching system relaxes rung by rung
        for (int relax = FishSpec.RELAX_NONE; relax <= FishSpec.RELAX_REGIONS; relax++) {
            List<String> candidates = new ArrayList<>();

            for (StarSystemAPI system : Global.getSector().getStarSystems()) {
                if (system.getId().equals(avoid)) continue;
                if (!abyssal && !FishPresence.isChartable(system)) continue;
                if (!allowPopulated && OuterReaches.isPopulated(system)) continue;
                if (spec.matches(FishHabitat.of(system), null, relax)) {
                    candidates.add(system.getId());
                }
            }

            if (!candidates.isEmpty()) {
                return candidates.get(new Random().nextInt(candidates.size()));
            }
        }

        return null;
    }

    @SuppressWarnings("unchecked")
    protected static Map<String, Chase> getLedger() {
        if (Global.getSector() == null) return new LinkedHashMap<>();

        Object stored = Global.getSector().getPersistentData().get(KEY);
        if (stored instanceof Map) return (Map<String, Chase>) stored;

        Map<String, Chase> ledger = new LinkedHashMap<>();
        Global.getSector().getPersistentData().put(KEY, ledger);

        return ledger;
    }
}
