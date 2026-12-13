package catchrelease.campaign.fish.shop;

import catchrelease.campaign.fish.jobs.FishReward;
import catchrelease.memory.upgrades.StatIds;
import catchrelease.memory.upgrades.UpgradeManager;
import catchrelease.memory.upgrades.UpgradeStat;
import com.fs.starfarer.api.util.Misc;

public class ShopLesson {

    public enum Step {

        OPEN_TAB(1),
        OPEN_SHELF(1),
        PICK_ROW(2),
        BUY(3),
        LEAVE(4);

        public final int number;

        Step(int number) {
            this.number = number;
        }
    }

    public static final String STAT_ID = StatIds.HARPOON_RECHARGE_TIME;
    public static final ShopGroup SHELF = ShopGroup.HARPOON;
    public static final int STEPS = 4;

    public static final String UNAVAILABLE = "Available from your next visit.";
    public static final String LEAVE_LOCKED = "Buy the harpoon upgrade before you leave.";
    public static final String FREE = "No charge.";

    protected final FishRequirement payment;

    // a null payment means nothing matching is aboard, and the tier is free
    public ShopLesson(FishRequirement payment) {
        if (payment == null) {
            this.payment = null;
            return;
        }

        this.payment = new FishRequirement(payment);
        this.payment.count = 1;
    }

    public String getKey() {
        return "stat:" + STAT_ID;
    }

    public boolean isFree() {
        return payment == null;
    }

    public static boolean isRungOwned() {
        UpgradeStat stat = UpgradeManager.getInstance().getAll().get(STAT_ID);

        return stat != null && stat.level >= 1;
    }

    public boolean isOwned() {
        return isRungOwned();
    }

    // the tutorial skip hands over the lesson's tier; null when it is owned already
    public static FishReward.Receipt grantRung() {
        UpgradeStat stat = UpgradeManager.getInstance().getAll().get(STAT_ID);
        if (stat == null || stat.level >= 1) return null;

        ShopEntry entry = ShopEntry.of(stat);
        entry.grant();
        String name = entry.getName();

        return new FishReward.Receipt(name + " tier 1", name, Misc.getHighlightColor());
    }

    // the one thing for sale: the first tier, until it is owned
    public boolean isForSale(ShopEntry entry) {
        return entry != null && entry.isUpgrade() && STAT_ID.equals(entry.stat.id) && entry.getLevel() == 0;
    }

    public ShopPricing.Price getPrice() {
        return payment == null ? null : new ShopPricing.Price(0, payment);
    }

    public ShopEntry stock(UpgradeStat stat) {
        return STAT_ID.equals(stat.id) ? new Rung(stat) : ShopEntry.of(stat);
    }

    public Step getStep(ShopEntry.Kind tab, ShopGroup shelf, String selectedKey) {
        if (isOwned()) return Step.LEAVE;
        if (tab != ShopEntry.Kind.UPGRADE) return Step.OPEN_TAB;
        if (shelf != SHELF) return Step.OPEN_SHELF;
        if (!getKey().equals(selectedKey)) return Step.PICK_ROW;

        return Step.BUY;
    }

    public String getText(Step step) {
        return switch (step) {
            case OPEN_TAB -> "Open %s.";
            case OPEN_SHELF -> "Upgrades are sorted by rig. Open %s.";
            case PICK_ROW -> "Each row is one upgrade. The squares are its tiers. Pick %s.";
            case BUY -> isFree() ? "This tier costs nothing. Press %s."
                    : "This tier costs no credits, only the fish you brought. Press %s.";
            case LEAVE -> "Undo takes a purchase back for as long as you stay. %s when you are done.";
        };
    }

    public String getHighlight(Step step, String rowName) {
        return switch (step) {
            case OPEN_TAB -> ShopEntry.Kind.UPGRADE.tabTitle;
            case OPEN_SHELF -> SHELF.tabTitle;
            case PICK_ROW -> rowName;
            case BUY -> "Upgrade";
            case LEAVE -> "Leave";
        };
    }

    protected class Rung extends ShopEntry {

        protected Rung(UpgradeStat stat) {
            super(Kind.UPGRADE, ShopGroup.forStat(stat), stat, null, null, null);
        }

        // never through ShopPricing, so no payment is generated or cached for this tier
        @Override
        public ShopPricing.Price getPrice() {
            return isForSale(this) ? ShopLesson.this.getPrice() : super.getPrice();
        }
    }
}
