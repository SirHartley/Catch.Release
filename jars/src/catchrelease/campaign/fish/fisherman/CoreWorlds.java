package catchrelease.campaign.fish.fisherman;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.List;

public class CoreWorlds {

    public static final float NEAR_LY = 5f;

    public static boolean isNear(StarSystemAPI system) {
        List<StarSystemAPI> core = getCoreSystems();

        return system != null && (core.isEmpty() || getDistanceLY(system, core) <= NEAR_LY);
    }

    // the candidates within NEAR_LY of a core world system, or the closest one when none is
    public static List<StarSystemAPI> keepNear(List<StarSystemAPI> candidates) {
        List<StarSystemAPI> core = getCoreSystems();
        if (core.isEmpty()) return new ArrayList<>(candidates);

        List<StarSystemAPI> near = new ArrayList<>();
        StarSystemAPI closest = null;
        float best = Float.MAX_VALUE;

        for (StarSystemAPI system : candidates) {
            float distance = getDistanceLY(system, core);
            if (distance <= NEAR_LY) near.add(system);
            if (distance < best) {
                best = distance;
                closest = system;
            }
        }

        if (near.isEmpty() && closest != null) near.add(closest);
        return near;
    }

    // the systems minLY to maxLY from the player, the band pushed out until its inner edge reaches the closest one
    public static List<StarSystemAPI> inBand(List<StarSystemAPI> systems, float minLY, float maxLY) {
        Vector2f from = getPlayerLocation();
        float closest = Float.MAX_VALUE;

        for (StarSystemAPI system : systems) {
            closest = Math.min(closest, Misc.getDistanceLY(from, system.getLocation()));
        }

        float shift = Math.max(0f, closest - minLY);
        List<StarSystemAPI> band = new ArrayList<>();

        for (StarSystemAPI system : systems) {
            float distance = Misc.getDistanceLY(from, system.getLocation()) - shift;
            if (distance >= minLY && distance <= maxLY) band.add(system);
        }

        return band;
    }

    public static StarSystemAPI nearestToPlayer(List<StarSystemAPI> systems) {
        Vector2f from = getPlayerLocation();
        StarSystemAPI nearest = null;
        float best = Float.MAX_VALUE;

        for (StarSystemAPI system : systems) {
            float distance = Misc.getDistanceLY(from, system.getLocation());
            if (distance < best) {
                best = distance;
                nearest = system;
            }
        }

        return nearest;
    }

    protected static List<StarSystemAPI> getCoreSystems() {
        List<StarSystemAPI> core = new ArrayList<>();

        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (system.hasTag(Tags.THEME_CORE)) core.add(system);
        }

        return core;
    }

    protected static float getDistanceLY(StarSystemAPI system, List<StarSystemAPI> core) {
        float best = Float.MAX_VALUE;

        for (StarSystemAPI world : core) {
            best = Math.min(best, Misc.getDistanceLY(system.getLocation(), world.getLocation()));
        }

        return best;
    }

    protected static Vector2f getPlayerLocation() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();

        return player == null ? new Vector2f() : player.getLocationInHyperspace();
    }
}
