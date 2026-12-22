package catchrelease.campaign.fish.treasure;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.listeners.ListenerUtil;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.SalvageSpecialInteraction.SalvageSpecialDialogPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.BaseSalvageSpecial;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.input.Keyboard;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// vanilla's derelict recovery in the catch's own dialog. ShipRecoverySpecial closes the dialog under any other plugin type
public class BycatchRecovery extends SalvageSpecialDialogPlugin {

    protected static final float VANILLA_BACKGROUND_DIM = 0.66f;

    protected final InteractionDialogAPI dialog;

    protected static class Special extends ShipRecoverySpecial {

        // vanilla's wreck text; the parent picks it by entity type, and the entity here is a rupture or a fish
        @Override
        protected void addInitialText() {
            if (members.size() == 1) {
                text.addPara("Salvage crews boarding the wreck discover that many essential systems are undamaged "
                        + "and the ship could be restored to basic functionality.");
                if (Misc.getCurrSpecialMods(members.get(0).getVariant()) > 0) {
                    text.addPara("The crew chief also reports that the hull has undergone %s, which appear to have "
                            + "survived its present state.", Misc.getStoryOptionColor(), "special modifications");
                }
                text.addPara("If not recovered, the ship will be scuttled, and any fitted weapons and fighter LPCs "
                        + "will be retrieved.");
                return;
            }

            text.addPara("Salvage crews boarding the wrecks discover that many essential systems are undamaged "
                    + "and the ships could be restored to basic functionality.");
            text.addPara("Any ships that aren't recovered will be scuttled, and any fitted weapons and fighter LPCs "
                    + "will be retrieved.");
        }

        @Override
        public void optionSelected(String optionText, Object optionData) {
            super.optionSelected(optionText, optionData);
            if (!RECOVERY_FINISHED.equals(optionData)) return;

            ListenerUtil.reportShipsRecovered(recovered, dialog);
            // ships left behind go on to the salvage screen
            if (!members.isEmpty()) return;

            for (FleetMemberAPI member : recovered) {
                text.addPara("The " + member.getShipName() + " is now part of your fleet.");
            }
            options.clearOptions();
            options.addOption("Leave", ABORT_CONTINUE);
            options.setShortcut(ABORT_CONTINUE, Keyboard.KEY_ESCAPE, false, false, false, true);
            setDone(false);
        }
    }

    protected BycatchRecovery(InteractionDialogAPI dialog, ShipRecoverySpecial.ShipRecoverySpecialData data,
                              Map<String, MemoryAPI> memoryMap) {
        super(dialog.getPlugin(), new Special(), data, memoryMap);
        this.dialog = dialog;
    }

    // the catch window must be dismissed first, the dialog shows one picker at a time
    public static void start(InteractionDialogAPI dialog, List<ShipRecoverySpecial.PerShipData> ships) {
        ShipRecoverySpecial.ShipRecoverySpecialData data = new ShipRecoverySpecial.ShipRecoverySpecialData(null);
        for (ShipRecoverySpecial.PerShipData ship : ships) {
            data.addShip(ship);
        }
        Map<String, MemoryAPI> memoryMap = new HashMap<>();
        memoryMap.put(MemKeys.LOCAL, Global.getFactory().createMemory());

        dialog.setBackgroundDimAmount(VANILLA_BACKGROUND_DIM);
        dialog.setPromptText("You decide to...");
        dialog.showTextPanel();

        BycatchRecovery plugin = new BycatchRecovery(dialog, data, memoryMap);
        dialog.setPlugin(plugin);
        plugin.init(dialog);
    }

    // vanilla fires salvage rules here, or despawns the interaction target
    @Override
    public void endSpecial(boolean withContinue, boolean withAbort) {
        CargoAPI scuttled = BaseSalvageSpecial.getCombinedExtraSalvage(getMemoryMap());
        if (scuttled.isEmpty()) {
            dialog.dismiss();
            return;
        }

        scuttled.sort();
        dialog.getOptionPanel().clearOptions();
        dialog.setPromptText("");
        dialog.getVisualPanel().showLoot("Salvaged", scuttled, false, true, true, () -> {
            dialog.dismiss();
            dialog.hideTextPanel();
            dialog.hideVisualPanel();
        });
    }
}
