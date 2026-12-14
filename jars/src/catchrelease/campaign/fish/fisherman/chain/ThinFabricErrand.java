package catchrelease.campaign.fish.fisherman.chain;

import catchrelease.campaign.fish.data.FishCatch;
import catchrelease.campaign.fish.fisherman.FishermanConstants;
import catchrelease.campaign.fish.fisherman.FishermanIdentity;
import catchrelease.campaign.fish.intel.FishIntelMapButton;
import catchrelease.campaign.fish.intel.FishIntelNotifications;
import catchrelease.campaign.fish.jobs.FishHandoffPicker;
import catchrelease.campaign.fish.jobs.FishReward;
import catchrelease.campaign.fish.jobs.QuestRewards;
import catchrelease.campaign.fish.shop.FishCurrency;
import catchrelease.campaign.fish.shop.FishRequirement;
import catchrelease.campaign.fish.tutorial.FishingIntro;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireAll;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

// optional errand beside T1, gates nothing; rewards roll once so a reopened offer keeps them
public final class ThinFabricErrand {

    public static final String KEY = "$catchrelease_thinErrand";

    public static final String OFFER = "$catchreleaseThinOffer";
    public static final String ACTIVE = "$catchreleaseThinActive";
    public static final String MET = "$catchreleaseThinMet";
    public static final String REWARDS = "$catchreleaseThinRewards";
    public static final String FISH = "$catchreleaseThinFish";

    public static final String PAID_OPTION = "catchrelease_thinPaid";

    public static final String COHERENCE_HINT = "Show Coherence at the bottom of the map's fishing pane marks "
            + "low-coherence space. Brighter purple is less stable.";

    public static class Saved implements Serializable {

        public List<FishReward> rewards = new ArrayList<>();
        public boolean accepted;
        public long acceptedAt;
        public boolean done;
    }

    // offered from the moment T1 is, which the tutorial skip also passes
    public static boolean isOpen() {
        Saved saved = get(false);

        return !FishermanChain.isBefore(FishermanChain.Stage.T1_OFFERED) && (saved == null || !saved.done);
    }

    public static boolean isOffered() {
        return isOpen() && !isActive();
    }

    public static boolean isActive() {
        Saved saved = get(false);

        return saved != null && saved.accepted && !saved.done;
    }

    public static boolean isDone() {
        Saved saved = get(false);

        return saved != null && saved.done;
    }

    public static boolean prepareOffer(SectorEntityToken giver) {
        if (!isOffered()) return false;

        Saved saved = get(true);
        if (saved.rewards.isEmpty()) {
            saved.rewards.addAll(QuestRewards.roll(new QuestRewards.Request(getAsks(saved)).at(giver)).rewards);
        }

        return true;
    }

    public static boolean accept(SectorEntityToken giver, TextPanelAPI text) {
        if (!prepareOffer(giver)) return false;

        Saved saved = get(true);
        saved.accepted = true;
        saved.acceptedAt = Global.getSector().getClock().getTimestamp();

        FishIntelNotifications.queue(new ErrandIntel(), text);
        return true;
    }

    public static boolean isSatisfied() {
        FishRequirement ask = getAsk(get(false));

        return isActive() && FishCurrency.count(ask) >= ask.count;
    }

    public static boolean showTurnInPicker(final InteractionDialogAPI dialog, final Map<String, MemoryAPI> memoryMap) {
        if (!isActive()) return false;

        boolean opened = FishHandoffPicker.show(dialog, "Select a catch from thin fabric", getAsks(get(false)),
                new FishHandoffPicker.Listener() {
                    @Override
                    public void picked(FishHandoffPicker.Selection selection) {
                        FishCatch handed = selection == null ? null : selection.getBestForFirstAsk();
                        List<FishReward.Receipt> receipts = turnIn(selection);
                        if (receipts == null) {
                            FireAll.fire(null, dialog, memoryMap, "CatchReleaseFisherResume");
                            return;
                        }

                        MemoryAPI local = memoryMap == null ? null : memoryMap.get(MemKeys.LOCAL);
                        if (local != null) {
                            local.set("$option", PAID_OPTION, 0f);
                            local.set(FISH, handed.getDisplayName(), 0f);
                        }

                        FireBest.fire(null, dialog, memoryMap, "DialogOptionSelected");
                        FishReward.showReceipts(dialog == null ? null : dialog.getTextPanel(), receipts);
                    }

                    @Override
                    public void cancelled() {
                        FireAll.fire(null, dialog, memoryMap, "CatchReleaseFisherResume");
                    }
                });

        if (!opened) FireAll.fire(null, dialog, memoryMap, "CatchReleaseFisherResume");
        return opened;
    }

    protected static List<FishReward.Receipt> turnIn(FishHandoffPicker.Selection selection) {
        Saved saved = get(false);
        FishRequirement ask = getAsk(saved);
        FishCatch selected = selection == null ? null : selection.getBestForFirstAsk();
        if (!isActive() || !ask.matches(selected)) return null;

        List<FishCatch> handedIn = new ArrayList<>(selection.getContents());
        if (!selection.spend()) return null;

        List<FishReward.Receipt> receipts = new ArrayList<>();
        for (FishReward reward : saved.rewards) receipts.add(reward.grantWithReceipt(handedIn));

        saved.done = true;
        removeIntel();

        return receipts;
    }

    public static void onCatchStored(FishCatch caught) {
        if (caught == null || !isActive()) return;

        FishRequirement ask = getAsk(get(false));
        if (!ask.matches(caught) || FishCurrency.count(ask) != ask.count) return;

        for (IntelInfoPlugin intel : Global.getSector().getIntelManager().getIntel(ErrandIntel.class)) {
            FishIntelNotifications.update((ErrandIntel) intel, null);
        }
    }

    public static void showRewardDetails(TextPanelAPI text) {
        Saved saved = get(false);
        if (text == null || saved == null) return;

        TooltipMakerAPI tooltip = null;
        for (FishReward reward : saved.rewards) {
            if (reward == null || !reward.hasOfferDetails()) continue;
            if (tooltip == null) tooltip = text.beginTooltip();

            reward.addOfferDetails(tooltip, 10f);
        }

        if (tooltip != null) text.addTooltip();
    }

    public static String describeRewards() {
        Saved saved = get(false);
        if (saved == null) return "";

        List<String> parts = new ArrayList<>();
        for (FishReward reward : saved.rewards) parts.add(reward.describe());

        return Misc.getAndJoined(parts);
    }

    public static void writeTokens(MemoryAPI local) {
        local.set(OFFER, isOffered(), 0);
        local.set(ACTIVE, isActive(), 0);
        local.set(MET, isSatisfied(), 0);
        local.set(REWARDS, describeRewards(), 0);
    }

    protected static List<FishRequirement> getAsks(Saved saved) {
        return Collections.singletonList(getAsk(saved));
    }

    protected static FishRequirement getAsk(Saved saved) {
        FishRequirement ask = new FishRequirement();
        ask.lowCoherence = true;
        ask.freshCatch = true;
        if (saved != null && saved.accepted) ask.minCaughtAt = saved.acceptedAt;

        return ask;
    }

    protected static void removeIntel() {
        for (IntelInfoPlugin intel : new ArrayList<>(Global.getSector().getIntelManager()
                .getIntel(ErrandIntel.class))) {
            Global.getSector().getIntelManager().removeIntel(intel);
        }
    }

    public static Saved get(boolean create) {
        if (Global.getSector() == null) return null;

        Map<String, Object> data = Global.getSector().getPersistentData();
        if (data.get(KEY) instanceof Saved saved) return saved;
        if (!create) return null;

        Saved fresh = new Saved();
        data.put(KEY, fresh);

        return fresh;
    }

    public static class ErrandIntel extends BaseIntelPlugin {

        @Override
        public boolean shouldRemoveIntel() {
            if (isEnded()) return true;

            if (!isActive()) endImmediately();

            return isEnded();
        }

        @Override
        public String getName() {
            if (isSatisfied()) return "Return a catch from thin fabric";

            return "A catch from thin fabric";
        }

        @Override
        public String getSmallDescriptionTitle() {
            return getName();
        }

        @Override
        public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
            info.addPara(getName(), getTitleColor(mode), 0f);

            addBulletPoints(info, mode);
        }

        @Override
        protected void addBulletPoints(TooltipMakerAPI info, ListInfoMode mode) {
            Color text = getBulletColorForMode(mode);
            float pad = mode == ListInfoMode.IN_DESC ? 10f : 3f;

            bullet(info);
            if (isSatisfied()) {
                info.addPara("Return to the nearest fishing boat", text, pad);
            } else {
                info.addPara(Misc.ucFirst(getAsk(get(false)).describe()), text, pad);
            }
            unindent(info);
        }

        @Override
        public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
            float opad = 10f;
            Color h = Misc.getHighlightColor();
            FactionAPI faction = Global.getSector().getFaction(FishermanConstants.FACTION);

            info.addImages(width, 128, opad, opad, FishermanIdentity.getPortrait(0f), faction.getCrest());

            info.addPara("The Fisherman wants a catch from thin fabric. Any pattern will do, as long as its own "
                    + "coherence reading is Unstable or worse.", opad);
            if (!isSatisfied()) info.addPara(COHERENCE_HINT, opad);
            info.addPara("Reward: %s.", opad, h, describeRewards());
            addBulletPoints(info, ListInfoMode.IN_DESC);

            if (isSatisfied()) FishIntelMapButton.addSetAutopilot(info, width, FishingIntro.getNearestBoat());
        }

        @Override
        public void buttonPressConfirmed(Object buttonId, IntelUIAPI ui) {
            if (isSatisfied() && FishIntelMapButton.handleSetAutopilot(buttonId, FishingIntro.getNearestBoat())) {
                return;
            }

            super.buttonPressConfirmed(buttonId, ui);
        }

        @Override
        public String getIcon() {
            return FishermanIdentity.getPortrait(0f);
        }

        @Override
        public String getSortString() {
            return getSortStringNewestFirst();
        }

        @Override
        public FactionAPI getFactionForUIColors() {
            return Global.getSector().getPlayerFaction();
        }

        @Override
        public Set<String> getIntelTags(SectorMapAPI map) {
            Set<String> tags = super.getIntelTags(map);
            tags.add(Tags.INTEL_MISSIONS);
            tags.add(Tags.INTEL_ACCEPTED);
            tags.add(FishermanConstants.FACTION);

            return tags;
        }
    }
}
