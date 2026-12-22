package catchrelease.campaign.fish.treasure;

import catchrelease.ModPlugin;
import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.memory.TransientMemory;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

// port of IndEvo's ReverseEngineeringSubmarketPlugin (Engineering Hub) with its default settings
public final class BycatchHulls {

    private static final String ALLOWED_KEY = "$catchrelease_bycatchHullsAllowed";
    private static final String RESTRICTED_KEY = "$catchrelease_bycatchHullsRestricted";

    private static final String WHITELIST = "data/campaign/bycatch_hulls.csv";
    private static final String INDEVO_WHITELIST = "data/config/indEvo/reverse_engineering_whitelist.csv";
    private static final String PRISM_BOSSES = "data/config/prism/prism_boss_ships.csv";
    private static final String VAYRA_BOUNTIES = "data/config/vayraBounties/unique_bounty_data.csv";

    private BycatchHulls() {
    }

    public static boolean isInPool(ShipHullSpecAPI spec) {
        return isInPool(spec, getAllowed(), getRestricted());
    }

    public static boolean isInPool(ShipHullSpecAPI spec, Set<String> allowed, Set<String> restricted) {
        // the hub counts these as their base hull, which is in the pool itself
        if (spec.isDefaultDHull() || spec.isRestoreToBase()) return false;
        if (spec.hasTag(Tags.RESTRICTED) || spec.hasTag(Tags.NO_DROP)) return false;
        if (restricted.contains(spec.getHullId())) return false;
        if (!allowed.contains(spec.getHullId()) && !allowed.contains(spec.getBaseHullId())) return false;

        // ShipRecoverySpecial drops these; automated hulls pass once the player can recover them
        return !Misc.isUnboardable(spec);
    }

    private static Set<String> getAllowed() {
        TransientMemory memory = TransientMemory.getInstance();
        if (memory.contains(ALLOWED_KEY)) return (Set<String>) memory.getSet(ALLOWED_KEY);

        boolean indEvo = Global.getSettings().getModManager().isModEnabled(FishConstants.INDEVO_ID);
        Set<String> allowed = indEvo
                ? readColumn("id", INDEVO_WHITELIST, FishConstants.INDEVO_ID, "id")
                : readColumn("id", WHITELIST, ModPlugin.MOD_ID, "id");
        for (ShipHullSpecAPI spec : Global.getSettings().getAllShipHullSpecs()) {
            if (hasBlueprintTag(spec.getTags())) allowed.add(spec.getHullId());
        }

        memory.set(ALLOWED_KEY, allowed);
        return allowed;
    }

    public static boolean hasBlueprintTag(Collection<String> tags) {
        for (String tag : tags) {
            if (tag.contains("_bp")) return true;
        }

        return false;
    }

    private static Set<String> getRestricted() {
        TransientMemory memory = TransientMemory.getInstance();
        if (memory.contains(RESTRICTED_KEY)) return (Set<String>) memory.getSet(RESTRICTED_KEY);

        Set<String> restricted = readColumn("id", PRISM_BOSSES, ModPlugin.MOD_ID, "id");
        for (String variantId : readColumn("bounty_id", VAYRA_BOUNTIES, ModPlugin.MOD_ID, "flagshipVariantId")) {
            if (Global.getSettings().doesVariantExist(variantId)) restricted.add(Misc.getHullIdForVariantId(variantId));
        }
        for (ShipHullSpecAPI spec : Global.getSettings().getAllShipHullSpecs()) {
            if (spec.hasTag("threat") || spec.hasTag("dweller")) restricted.add(spec.getHullId());
        }

        memory.set(RESTRICTED_KEY, restricted);
        return restricted;
    }

    // the boss lists only exist while a mod ships them
    private static Set<String> readColumn(String idColumn, String path, String masterMod, String column) {
        Set<String> values = new HashSet<>();
        try {
            JSONArray rows = Global.getSettings().getMergedSpreadsheetDataForMod(idColumn, path, masterMod);
            for (int i = 0; i < rows.length(); i++) {
                String value = rows.getJSONObject(i).optString(column);
                if (!value.isBlank()) values.add(value);
            }
        } catch (IOException | JSONException | RuntimeException ex) {
            Global.getLogger(BycatchHulls.class).info("No ship list at " + path + ": " + ex.getMessage());
        }

        return values;
    }
}
