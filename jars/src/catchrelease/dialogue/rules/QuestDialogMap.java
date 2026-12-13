package catchrelease.dialogue.rules;

import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.VisualPanelAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.lang.ref.WeakReference;
import java.util.LinkedHashSet;
import java.util.Set;

public final class QuestDialogMap {

    // the card carrying the marker; weak, so a closed dialog is not kept
    private static WeakReference<InteractionDialogAPI> markedDialog = new WeakReference<>(null);
    private static WeakReference<PersonAPI> markedPerson = new WeakReference<>(null);

    private QuestDialogMap() {
    }

    public static boolean show(InteractionDialogAPI dialog, SectorEntityToken mapLocation,
                               String title, FactionAPI uiFaction, String icon, Set<String> intelTags) {
        return show(dialog, PersonCard.getActive(dialog), mapLocation, title, uiFaction, icon, intelTags);
    }

    // card: the person shown beside the text, when that is not the target's active person
    public static boolean show(InteractionDialogAPI dialog, PersonAPI card, SectorEntityToken mapLocation,
                               String title, FactionAPI uiFaction, String icon, Set<String> intelTags) {
        if (dialog == null || dialog.getVisualPanel() == null) return false;

        hide(dialog);
        if (mapLocation == null) return true;

        Set<String> tags = intelTags == null
                ? new LinkedHashSet<>() : new LinkedHashSet<>(intelTags);
        tags.remove(Tags.INTEL_ACCEPTED);

        Color color = uiFaction == null ? Misc.getHighlightColor() : uiFaction.getBaseUIColor();
        if (mapLocation.getFaction() != null && !mapLocation.getFaction().isNeutralFaction()) {
            color = mapLocation.getFaction().getBaseUIColor();
        } else if (mapLocation instanceof PlanetAPI) {
            PlanetAPI planet = (PlanetAPI) mapLocation;
            if (planet.getStarSystem() != null && planet.getFaction().isNeutralFaction()) {
                StarSystemAPI system = planet.getStarSystem();
                if ((system.getStar() == planet || system.getCenter() == planet)
                        && planet.getMarket() != null) {
                    color = planet.getMarket().getTextColorForFactionOrPlanet();
                } else {
                    color = Misc.setAlpha(planet.getSpec().getIconColor(), 255);
                    color = Misc.setBrightness(color, 235);
                }
            }
        }

        VisualPanelAPI visual = dialog.getVisualPanel();
        if (card != null && visual.isShowingPersonInfo(card)) {
            markedDialog = new WeakReference<>(dialog);
            markedPerson = new WeakReference<>(card);
        }

        visual.showMapMarker(mapLocation, title, color, true, icon, "", tags);
        return true;
    }

    // vanilla's marker removal leaves the card's rank and post values hidden, so a marked card is built again
    public static boolean hide(InteractionDialogAPI dialog) {
        if (dialog == null || dialog.getVisualPanel() == null) return false;

        dialog.getVisualPanel().removeMapMarkerFromPersonInfo();

        PersonAPI card = markedDialog.get() == dialog ? markedPerson.get() : null;
        markedDialog = new WeakReference<>(null);
        markedPerson = new WeakReference<>(null);
        if (card != null) PersonCard.rebuild(dialog, card);

        return true;
    }
}
