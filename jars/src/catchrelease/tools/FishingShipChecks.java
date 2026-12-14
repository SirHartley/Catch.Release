package catchrelease.tools;

import catchrelease.campaign.fish.ships.FishingShips;
import catchrelease.campaign.fish.tackle.Tackle;
import catchrelease.campaign.fish.tackle.TackleManager;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static catchrelease.tools.FishingParityChecks.proxy;

// Fishing ship reconcile rules (FISHERMAN_CHAIN.md, ship-bound equipment) and the rig incompatibility matrix.
public final class FishingShipChecks {

    private static final Set<Set<Tackle>> EXCLUDED_PAIRS = Set.of(
            Set.of(Tackle.SPOOL_GOVERNOR, Tackle.INERTIAL_DAMPER),
            Set.of(Tackle.SALVAGE_TRAWL, Tackle.LIFTING_RIG),
            Set.of(Tackle.HOLDFAST_CLAMP, Tackle.BARBED_HEAD));

    private static int checks;

    private FishingShipChecks() {
    }

    public static void main(String[] args) {
        Fleet fleet = new Fleet();

        reconcileRules(fleet);
        readiness(fleet);
        losses(fleet);
        matrix(fleet);

        System.out.println("Fishing ship checks passed: " + checks);
    }

    private static void reconcileRules(Fleet f) {
        f.reset();
        for (Tackle.Fit rig : rigs()) require(!FishingShips.hasSecondSlot(rig), "no second slot without a ship");
        require(!TackleManager.fit(Tackle.Fit.HARPOON, 1, Tackle.FATHOM_HEAD), "second slot refuses a module");

        FleetMemberAPI first = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        require(FishingShips.hasSecondSlot(Tackle.Fit.HARPOON), "harpoon ship opens the harpoon slot");
        require(!FishingShips.hasSecondSlot(Tackle.Fit.DRONE)
                && !FishingShips.hasSecondSlot(Tackle.Fit.SEARCHLIGHT), "only its own rig");
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 1) == Tackle.RETRIEVAL_HEAD, "joins with its module");
        require(FishingShips.isShipModuleAvailable(Tackle.RETRIEVAL_HEAD), "module available with the ship");
        require(!TackleManager.isOwned(Tackle.RETRIEVAL_HEAD), "ship module is never owned");

        require(TackleManager.fit(Tackle.Fit.HARPOON, 1, Tackle.FATHOM_HEAD), "second slot swaps freely");
        require(TackleManager.fit(Tackle.Fit.HARPOON, 0, Tackle.RETRIEVAL_HEAD), "ship module fits the first slot");

        FleetMemberAPI second = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 1) == Tackle.FATHOM_HEAD, "a second ship changes nothing");
        f.remove(first);
        FishingShips.reconcile();
        require(FishingShips.hasSecondSlot(Tackle.Fit.HARPOON), "slot stays while one ship remains");

        f.remove(second);
        FishingShips.reconcile();
        require(!FishingShips.hasSecondSlot(Tackle.Fit.HARPOON), "last ship leaving closes the slot");
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 1) == Tackle.NONE, "second slot emptied on leave");
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 0) == Tackle.NONE, "ship module unfitted from slot 1");
        require(TackleManager.effects(Tackle.Fit.HARPOON).isEmpty(), "no effects left from the ship");

        f.add("catchrelease_harpoon_ship_default_D", true);
        FishingShips.reconcile();
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 1) == Tackle.RETRIEVAL_HEAD,
                "a D-modded ship rejoins with its module, not what was fitted before");

        f.reset();
        TackleManager.own(Tackle.RETRIEVAL_HEAD);
        TackleManager.fit(Tackle.Fit.HARPOON, 0, Tackle.RETRIEVAL_HEAD);
        FleetMemberAPI owned = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 1) == Tackle.NONE, "no duplicate of an owned copy");
        f.remove(owned);
        FishingShips.reconcile();
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 0) == Tackle.RETRIEVAL_HEAD, "owned copy stays fitted");

        f.reset();
        f.add("catchrelease_rod_ship", false);
        FishingShips.reconcile();
        require(FishingShips.hasSecondSlot(Tackle.Fit.DRONE)
                && TackleManager.getSlot(Tackle.Fit.DRONE, 1) == Tackle.LIFTING_RIG,
                "drone carrier brings its Lifting Rig");

        f.add("catchrelease_lamp_ship", false);
        f.add("nebula", false);
        FishingShips.reconcile();
        require(TackleManager.getSlot(Tackle.Fit.SEARCHLIGHT, 1) == Tackle.FANNED_ARRAY, "lamp ship brings its fan");
        require(FishingShips.forHull(f.spec("nebula", false)) == null, "an ordinary Nebula is no fishing ship");

        for (FishingShips.Ship ship : FishingShips.Ship.values()) {
            require(ship.module == null || !ship.module.stocked, "ship modules are not sold: " + ship);
        }

        // The Lifting Rig shares the bycatch group with the Salvage Trawl: with the Trawl fitted, the second slot
        // starts empty, and the Rig fits once the Trawl is out.
        f.reset();
        TackleManager.own(Tackle.SALVAGE_TRAWL);
        TackleManager.fit(Tackle.Fit.DRONE, 0, Tackle.SALVAGE_TRAWL);
        f.add("catchrelease_rod_ship", false);
        FishingShips.reconcile();
        require(TackleManager.getSlot(Tackle.Fit.DRONE, 1) == Tackle.NONE, "Lifting Rig not fitted beside the Trawl");
        require(!TackleManager.fit(Tackle.Fit.DRONE, 1, Tackle.LIFTING_RIG), "Lifting Rig refused beside the Trawl");
        TackleManager.fit(Tackle.Fit.DRONE, 0, Tackle.NONE);
        require(TackleManager.fit(Tackle.Fit.DRONE, 1, Tackle.LIFTING_RIG), "Lifting Rig fits once the Trawl is out");
    }

    // A ship that is mothballed, short of crew or under MIN_CR keeps its slot and modules fitted, but they do nothing.
    private static void readiness(Fleet f) {
        f.reset();
        FleetMemberAPI tug = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        require(TackleManager.effects(Tackle.Fit.HARPOON).has(Tackle.RETRIEVAL_HEAD), "ready ship lends its module");

        f.state(tug, false, 0.7f);
        FishingShips.reconcile();
        require(FishingShips.hasSecondSlot(Tackle.Fit.HARPOON), "mothballed ship keeps its slot");
        require(TackleManager.getSlot(Tackle.Fit.HARPOON, 1) == Tackle.RETRIEVAL_HEAD, "mothballing unfits nothing");
        require(TackleManager.isIdle(Tackle.Fit.HARPOON, 1), "mothballed ship's slot is idle");
        require(TackleManager.effects(Tackle.Fit.HARPOON).isEmpty(), "idle slot has no effect");
        require(TackleManager.getIdle(Tackle.Fit.HARPOON).equals(List.of(Tackle.RETRIEVAL_HEAD)), "idle list");

        f.state(tug, true, FishingShips.MIN_CR - 0.01f);
        require(TackleManager.isIdle(Tackle.Fit.HARPOON, 1), "low CR idles the slot");
        f.state(tug, true, FishingShips.MIN_CR);
        require(!TackleManager.isIdle(Tackle.Fit.HARPOON, 1), "CR at the floor is ready");

        TackleManager.fit(Tackle.Fit.HARPOON, 1, Tackle.FATHOM_HEAD);
        TackleManager.fit(Tackle.Fit.HARPOON, 0, Tackle.RETRIEVAL_HEAD);
        f.state(tug, false, 0.7f);
        require(TackleManager.isIdle(Tackle.Fit.HARPOON, 0), "ship module idles in the first slot");
        require(TackleManager.isIdle(Tackle.Fit.HARPOON, 1), "owned module in the ship's slot idles too");
        require(TackleManager.effects(Tackle.Fit.HARPOON).isEmpty(), "both slots idle");

        FleetMemberAPI spare = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        require(!TackleManager.isIdle(Tackle.Fit.HARPOON, 1), "one ready copy is enough");
        f.remove(spare);
        FishingShips.reconcile();

        TackleManager.own(Tackle.RETRIEVAL_HEAD);
        require(!TackleManager.isIdle(Tackle.Fit.HARPOON, 0), "an owned copy never idles");
        require(TackleManager.effects(Tackle.Fit.HARPOON).has(Tackle.RETRIEVAL_HEAD)
                && !TackleManager.effects(Tackle.Fit.HARPOON).has(Tackle.FATHOM_HEAD), "only the ship's slot idles");

        f.remove(tug);
        FishingShips.reconcile();
        require(!TackleManager.isIdle(Tackle.Fit.HARPOON, 1), "no idle slot without the ship");
    }

    // a ship that leaves other than to a market or storage is lost until one rejoins; one copy left is no loss
    private static void losses(Fleet f) {
        f.reset();
        FleetMemberAPI tug = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        require(!FishingShips.isLost(FishingShips.Ship.HARPOON), "a ship aboard is not lost");

        f.remove(tug);
        FishingShips.reconcile(EnumSet.of(FishingShips.Ship.HARPOON));
        require(!FishingShips.isLost(FishingShips.Ship.HARPOON), "sold or stored is not lost");
        require(FishingShips.getLostMember(FishingShips.Ship.HARPOON) == null, "a sold ship is not kept");

        f.add("catchrelease_harpoon_ship", false);
        FleetMemberAPI spare = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        f.remove(spare);
        FishingShips.reconcile();
        require(!FishingShips.isLost(FishingShips.Ship.HARPOON), "one copy left is no loss");

        f.reset();
        tug = f.add("catchrelease_harpoon_ship", false);
        FleetMemberAPI tender = f.add("catchrelease_rod_ship", false);
        FishingShips.reconcile();
        f.remove(tug);
        f.remove(tender);
        FishingShips.reconcile(EnumSet.of(FishingShips.Ship.ROD));
        require(FishingShips.isLost(FishingShips.Ship.HARPOON), "a ship gone without a sale is lost");
        require(!FishingShips.isLost(FishingShips.Ship.ROD), "only the parted ship is excused");
        require(!FishingShips.isLost(FishingShips.Ship.LAMP), "a ship never owned is not lost");
        require(FishingShips.getLostMember(FishingShips.Ship.HARPOON) == tug, "the lost ship is kept as it left");
        require(FishingShips.getLostMember(FishingShips.Ship.ROD) == null, "a parted ship is not kept");

        f.add("catchrelease_harpoon_ship_default_D", true);
        FishingShips.reconcile();
        require(!FishingShips.isLost(FishingShips.Ship.HARPOON), "rejoining clears the loss");
        require(FishingShips.getLostMember(FishingShips.Ship.HARPOON) == null, "no lost ship once one rejoins");

        f.reset();
        FleetMemberAPI kept = f.add("catchrelease_harpoon_ship", false);
        FleetMemberAPI other = f.add("catchrelease_harpoon_ship", false);
        FishingShips.reconcile();
        f.remove(kept);
        FishingShips.reconcile();
        f.remove(other);
        FishingShips.reconcile();
        require(FishingShips.getLostMember(FishingShips.Ship.HARPOON) == other, "the last copy aboard is the lost one");
    }

    // Every pair of modules on every rig: only the same module or a shared exclusion group is refused.
    private static void matrix(Fleet f) {
        f.reset();
        for (String hull : List.of("catchrelease_harpoon_ship", "catchrelease_lamp_ship", "catchrelease_rod_ship")) {
            f.add(hull, false);
        }
        FishingShips.reconcile();

        int refused = 0;
        for (Tackle.Fit rig : rigs()) {
            for (Tackle a : Tackle.values()) {
                if (a == Tackle.NONE || !a.fits(rig)) continue;
                for (Tackle b : Tackle.values()) {
                    if (b == Tackle.NONE || !b.fits(rig)) continue;

                    TackleManager.fit(rig, 1, Tackle.NONE);
                    require(TackleManager.fit(rig, 0, a), "first slot takes " + a);

                    boolean expected = a != b && !EXCLUDED_PAIRS.contains(Set.of(a, b));
                    require(TackleManager.canFit(rig, 1, b) == expected, rig + ": " + a + " + " + b);
                    if (!expected && a != b) refused++;
                }
            }
            TackleManager.fit(rig, 0, Tackle.NONE);
            TackleManager.fit(rig, 1, Tackle.NONE);
        }

        // each listed pair is refused both ways, on the ROD only
        require(refused == EXCLUDED_PAIRS.size() * 2, "exactly the listed pairs are refused");
    }

    private static List<Tackle.Fit> rigs() {
        List<Tackle.Fit> rigs = new ArrayList<>();
        for (Tackle.Fit rig : Tackle.Fit.values()) {
            if (rig.isRig()) rigs.add(rig);
        }

        return rigs;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private static final class Fleet {

        private final Map<String, Object> data = new HashMap<>();
        private final List<FleetMemberAPI> members = new ArrayList<>();
        private final Map<FleetMemberAPI, float[]> states = new HashMap<>();

        private Fleet() {
            FleetDataAPI fleetData = proxy(FleetDataAPI.class, (self, method, args) -> switch (method.getName()) {
                case "getMembersListCopy" -> new ArrayList<>(members);
                case "getNumMembers" -> members.size();
                default -> throw new AssertionError(method);
            });
            CampaignFleetAPI fleet = proxy(CampaignFleetAPI.class, (self, method, args) -> switch (method.getName()) {
                case "getFleetData" -> fleetData;
                default -> throw new AssertionError(method);
            });
            SectorAPI sector = proxy(SectorAPI.class, (self, method, args) -> switch (method.getName()) {
                case "getPersistentData" -> data;
                case "getPlayerFleet" -> fleet;
                default -> throw new AssertionError(method);
            });
            Global.setSector(sector);
        }

        private void reset() {
            data.clear();
            members.clear();
            states.clear();
        }

        // state: deployable (1 or 0), CR
        private FleetMemberAPI add(String hullId, boolean dHull) {
            ShipHullSpecAPI spec = spec(hullId, dHull);
            float[] state = {1f, 0.7f};
            RepairTrackerAPI repair = proxy(RepairTrackerAPI.class, (self, method, args) -> switch (method.getName()) {
                case "getCR" -> state[1];
                default -> throw new AssertionError(method);
            });
            FleetMemberAPI member = proxy(FleetMemberAPI.class, (self, method, args) -> switch (method.getName()) {
                case "getHullSpec" -> spec;
                case "getId" -> "member" + System.identityHashCode(self);
                case "canBeDeployedForCombat" -> state[0] > 0f;
                case "getRepairTracker" -> repair;
                case "equals" -> self == args[0];
                case "hashCode" -> System.identityHashCode(self);
                default -> throw new AssertionError(method);
            });
            members.add(member);
            states.put(member, state);

            return member;
        }

        private void state(FleetMemberAPI member, boolean deployable, float cr) {
            float[] state = states.get(member);
            state[0] = deployable ? 1f : 0f;
            state[1] = cr;
        }

        private void remove(FleetMemberAPI member) {
            members.remove(member);
        }

        private ShipHullSpecAPI spec(String hullId, boolean dHull) {
            String parent = dHull ? hullId.replace("_default_D", "") : null;

            return proxy(ShipHullSpecAPI.class, (self, method, args) -> switch (method.getName()) {
                case "getHullId" -> hullId;
                case "isDefaultDHull" -> dHull;
                case "getDParentHullId" -> parent;
                default -> throw new AssertionError(method);
            });
        }
    }
}
