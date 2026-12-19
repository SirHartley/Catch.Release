package catchrelease.helper;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

public final class CampaignHelper {

    private CampaignHelper() {
    }

    public static boolean isPlayerHere(SectorEntityToken entity) {
        if (entity == null || entity.getContainingLocation() == null) return false;

        CampaignFleetAPI player = Global.getSector() == null
                ? null : Global.getSector().getPlayerFleet();

        return player != null
                && player.getContainingLocation() == entity.getContainingLocation();
    }

    // a new member's stats count no crew until its fleet syncs, so max cr reads 20% before that
    public static void setMaxCR(FleetMemberAPI member) {
        FleetDataAPI data = member.getFleetData();
        if (data != null) data.syncIfNeeded();

        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
    }
}
