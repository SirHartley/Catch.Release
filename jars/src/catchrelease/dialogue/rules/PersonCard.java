package catchrelease.dialogue.rules;

import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.VisualPanelAPI;
import com.fs.starfarer.api.characters.PersonAPI;

public final class PersonCard {

    private PersonCard() {
    }

    public static PersonAPI getActive(InteractionDialogAPI dialog) {
        SectorEntityToken target = dialog == null ? null : dialog.getInteractionTarget();

        return target == null ? null : target.getActivePerson();
    }

    // hideVisualPanel and a map marker leave the card with a wrong size or a hidden rank, so it is built again
    public static boolean rebuild(InteractionDialogAPI dialog, PersonAPI person) {
        VisualPanelAPI visual = dialog == null ? null : dialog.getVisualPanel();
        if (visual == null || person == null || !visual.isShowingPersonInfo(person)) return false;

        // showPersonInfo reuses a card already showing the same person, so another visual goes up first
        visual.showCustomPanel(0f, 0f, new BaseCustomUIPanelPlugin());
        visual.showPersonInfo(person);

        return true;
    }
}
