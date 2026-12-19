package catchrelease.campaign.fish.jobs;

import catchrelease.campaign.fish.colony.Backdrop;
import catchrelease.campaign.fish.colony.Backdrops;
import catchrelease.campaign.fish.constants.FishConstants;
import catchrelease.campaign.fish.data.FishCatch;
import catchrelease.campaign.fish.data.FishLog;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.helper.loading.BackdropLoader;
import catchrelease.campaign.fish.tackle.Tackle;
import catchrelease.campaign.fish.ships.FishingShips;
import catchrelease.campaign.fish.shop.ShopEntry;
import catchrelease.campaign.fish.shop.ShopGroup;
import catchrelease.campaign.fish.shop.ShopMarks;
import catchrelease.campaign.fish.shop.ShopPricing;
import catchrelease.campaign.fish.shop.ShopSchematics;
import catchrelease.config.SurvivalMode;
import catchrelease.helper.CampaignHelper;
import catchrelease.helper.loading.FishSpecLoader;
import catchrelease.memory.upgrades.UpgradeManager;
import catchrelease.memory.upgrades.UpgradeStat;
import catchrelease.ui.FishIcons;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Items;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.ui.UIPanelAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.lazywizard.lazylib.MathUtils;

public abstract class FishReward {

    /**
     * Captured before a reward is granted so stateful rewards, such as range data that can turn
     * into credits, report what the player actually received.
     */
    public static class Receipt {

        public final String description;
        public final String highlight;
        public final Color highlightColor;
        public final String note;
        public final String noteHighlight;
        public final Color noteHighlightColor;

        public Receipt(String description) {
            this(description, description, Misc.getHighlightColor());
        }

        public Receipt(String description, String highlight, Color highlightColor) {
            this(description, highlight, highlightColor, null, null, null);
        }

        protected Receipt(String description, String highlight, Color highlightColor,
                          String note, String noteHighlight, Color noteHighlightColor) {
            this.description = description;
            this.highlight = highlight;
            this.highlightColor = highlightColor;
            this.note = note;
            this.noteHighlight = noteHighlight;
            this.noteHighlightColor = noteHighlightColor;
        }

        public Receipt withNote(String note, String highlight, Color highlightColor) {
            return new Receipt(description, this.highlight, this.highlightColor,
                    note, highlight, highlightColor);
        }

        public void addTo(TextPanelAPI text) {
            addTo(text, "Gained");
        }

        public void addTo(TextPanelAPI text, String verb) {
            if (text == null || description == null || description.isEmpty()) return;

            text.setFontSmallInsignia();
            text.addParagraph(verb + ": " + description, Misc.getPositiveHighlightColor());
            if (highlight != null && !highlight.isEmpty() && highlightColor != null) {
                text.highlightInLastPara(highlightColor, highlight);
            }
            text.setFontInsignia();
        }

        public void addNoteTo(TextPanelAPI text) {
            if (text == null || note == null || note.isEmpty()) return;

            text.setFontSmallInsignia();
            text.addParagraph(note, Misc.getTextColor());
            if (noteHighlight != null && !noteHighlight.isEmpty()
                    && noteHighlightColor != null) {
                text.highlightInLastPara(noteHighlightColor, noteHighlight);
            }
            text.setFontInsignia();
        }
    }

    public static class Credits extends FishReward {

        public final int amount;
        public final float valueMultiplier;

        public Credits(int amount) {
            this(amount, 0f);
        }

        public Credits(int amount, float valueMultiplier) {
            this.amount = amount;
            this.valueMultiplier = Math.max(0f, valueMultiplier);
        }

        @Override
        public String describe() {
            if (valueMultiplier > 0f) {
                String onTop = formatMultiplier(valueMultiplier)
                        + "x the value of the fish handed in";
                if (amount <= 0) return onTop;

                return Misc.getWithDGS(amount) + " credits guaranteed, plus " + onTop;
            }

            return Misc.getWithDGS(amount) + " credits";
        }

        @Override
        public void grant() {
            CargoAPI cargo = getPlayerCargo();
            if (cargo != null) cargo.getCredits().add(amount);
        }

        @Override
        public Receipt grantWithReceipt() {
            return grantWithReceipt(Collections.emptyList());
        }

        @Override
        public Receipt grantWithReceipt(List<FishCatch> handedIn) {
            int payout = amount + Math.round(totalValue(handedIn) * valueMultiplier);
            CargoAPI cargo = getPlayerCargo();
            if (cargo != null) cargo.getCredits().add(payout);

            String description = Misc.getWithDGS(payout) + " credits";
            return new Receipt(description);
        }

        protected static float totalValue(List<FishCatch> handedIn) {
            float total = 0f;

            if (handedIn != null) {
                for (FishCatch fish : handedIn) {
                    if (fish != null) total += fish.getValue();
                }
            }

            return total;
        }

        protected static String formatMultiplier(float multiplier) {
            int tenths = Math.round(multiplier * 10f);

            return tenths % 10 == 0
                    ? String.valueOf(tenths / 10)
                    : (tenths / 10) + "." + Math.abs(tenths % 10);
        }
    }

    public static class UpgradeSchematic extends FishReward {

        public final String statId;
        public final int targetLevel;

        public UpgradeSchematic(String statId, int targetLevel) {
            this.statId = statId;
            this.targetLevel = targetLevel;
        }

        @Override
        public String describe() {
            UpgradeStat stat = UpgradeManager.getInstance().getAll().get(statId);
            String name = stat == null ? statId : ShopEntry.of(stat).getName();

            return "a schematic for " + name.toLowerCase() + " tier " + targetLevel;
        }

        @Override
        public void grant() {
            ShopSchematics.unlock(statId, targetLevel);
        }

        @Override
        public boolean addOfferDetails(TooltipMakerAPI tooltip, float pad) {
            UpgradeStat stat = UpgradeManager.getInstance().getAll().get(statId);
            if (tooltip == null || stat == null) return false;

            ShopEntry entry = ShopEntry.of(stat);
            TooltipMakerAPI item = tooltip.beginImageWithText(entry.getIconName(), 48f);
            item.addPara("Fishing Outfitter schematic", Misc.getBasePlayerColor(), 0f);
            item.addPara("%s - Tier %s", 3f, Misc.getTextColor(), Misc.getHighlightColor(),
                    entry.getName(), String.valueOf(targetLevel));
            item.addPara(stat.description, 6f);
            addSchematicPurchase(item, ShopPricing.getPrice(stat, targetLevel), "upgrade tier");
            UIPanelAPI card = tooltip.addImageWithText(pad);
            addMarkOverlay(card, () -> ShopMarks.isMarkedUpgrade(statId, targetLevel));

            return true;
        }

        @Override
        public boolean hasOfferDetails() {
            return true;
        }

        @Override
        public String getSchematicKey() {
            return ShopSchematics.getKey(statId, targetLevel);
        }
    }

    protected static void addMarkOverlay(UIPanelAPI card, BooleanSupplier marked) {
        CustomPanelAPI mark = Global.getSettings().createCustom(48f, 48f, new SchematicMarkOverlay(marked));
        card.addComponent(mark).inLMid(0f);
        card.bringComponentToTop(mark);
    }

    protected static class SchematicMarkOverlay extends BaseCustomUIPanelPlugin {

        protected final BooleanSupplier marked;
        protected PositionAPI pos;

        protected SchematicMarkOverlay(BooleanSupplier marked) {
            this.marked = marked;
        }

        @Override
        public void positionChanged(PositionAPI position) {
            pos = position;
        }

        @Override
        public void render(float alphaMult) {
            if (pos == null || alphaMult <= 0f) return;
            if (!marked.getAsBoolean()) return;

            ShopMarks.drawItemStar(pos.getX(), pos.getY(), pos.getWidth(), alphaMult);
        }
    }

    public static class TackleSchematic extends FishReward {

        public final Tackle tackle;

        public TackleSchematic(Tackle tackle) {
            this.tackle = tackle;
        }

        @Override
        public String describe() {
            return "a schematic for the " + tackle.name;
        }

        @Override
        public void grant() {
            ShopSchematics.unlock(tackle);
        }

        @Override
        public boolean addOfferDetails(TooltipMakerAPI tooltip, float pad) {
            if (tooltip == null) return false;

            // the player has now seen this module offered, so the outfitter can name it
            ShopSchematics.see(tackle);

            ShopEntry entry = ShopEntry.of(tackle);
            TooltipMakerAPI item = tooltip.beginImageWithText(entry.getIconName(), 48f);
            item.addPara("Fishing Outfitter schematic", Misc.getBasePlayerColor(), 0f);
            item.addPara(tackle.name, Misc.getTextColor(), 3f);
            item.addPara("Fits: %s", 3f, Misc.getGrayColor(), Misc.getHighlightColor(),
                    describeFit(tackle.fit));
            item.addPara(tackle.description, 6f);
            addSchematicPurchase(item, ShopPricing.getPrice(tackle),
                    ShopGroup.getModuleType(tackle.fit));
            UIPanelAPI card = tooltip.addImageWithText(pad);
            addMarkOverlay(card, () -> ShopMarks.isMarkedTackle(tackle));

            return true;
        }

        @Override
        public boolean hasOfferDetails() {
            return true;
        }

        @Override
        public String getSchematicKey() {
            return ShopSchematics.getKey(tackle);
        }
    }

    public static class BackdropReward extends FishReward {

        public final String backdropId;

        public BackdropReward(String backdropId) {
            this.backdropId = backdropId;
        }

        @Override
        public String describe() {
            Backdrop backdrop = BackdropLoader.get(backdropId);

            return backdrop == null ? "a rolled-up backdrop"
                    : "an aquarium backdrop - " + backdrop.getDisplayName();
        }

        @Override
        public void grant() {
            Backdrops.own(backdropId);
        }
    }

    public static class LocationData extends FishReward {

        public final String speciesId;
        public final int fallbackCredits;

        public LocationData(String speciesId, int fallbackCredits) {
            this.speciesId = speciesId;
            this.fallbackCredits = fallbackCredits;
        }

        @Override
        public String describe() {
            if (isRedundant()) return new Credits(getFallbackCredits()).describe();

            String name = FishSpecLoader.getFishSpec(speciesId) == null
                    ? speciesId : FishSpecLoader.getFishSpec(speciesId).getDisplayName();

            return "range data on the " + name;
        }

        @Override
        public Receipt receipt() {
            FishSpec spec = FishSpecLoader.getFishSpec(speciesId);
            if (isRedundant()) {
                Receipt credits = new Credits(getFallbackCredits()).receipt();
                if (spec == null) return credits;

                String name = spec.getDisplayName();
                String note = "Range data for " + name
                        + " was already known, so that reward was converted to credits.";

                return credits.withNote(note, name, spec.rarity.color);
            }

            if (spec == null) return super.receipt();

            return new Receipt(describe(), spec.getDisplayName(), spec.rarity.color);
        }

        @Override
        public boolean addOfferDetails(TooltipMakerAPI tooltip, float pad) {
            FishSpec spec = FishSpecLoader.getFishSpec(speciesId);
            if (tooltip == null || spec == null || isRedundant()) return false;

            TooltipMakerAPI item = tooltip.beginImageWithText(
                    "graphics/catchrelease/icon/blank.png", 42f);
            item.addPara("Range data: %s", 0f, Misc.getHighlightColor(), spec.rarity.color, spec.getDisplayName());
            item.addPara("Range data unlocks the habitat of the pattern on your map, allowing you"
                    + " to see its range and plot a course to catch it.", Misc.getGrayColor(), 6f);
            UIPanelAPI card = tooltip.addImageWithText(pad);

            CustomPanelAPI silhouette = Global.getSettings().createCustom(42f, 42f,
                    new RangeDataSilhouetteOverlay(spec));
            card.addComponent(silhouette).inLMid(0f);
            card.bringComponentToTop(silhouette);

            return true;
        }

        @Override
        public boolean hasOfferDetails() {
            return !isRedundant();
        }

        @Override
        public void grant() {
            if (isRedundant()) {
                new Credits(getFallbackCredits()).grant();
            } else {
                FishLog.unlockLocationData(speciesId);
            }
        }

        protected boolean isRedundant() {
            return FishLog.isLocationDataUnlocked(speciesId);
        }

        protected int getFallbackCredits() {
            int value = fallbackCredits > 0 ? fallbackCredits : FishRewardRoller.VALUE_PER_FISH;

            return FishRewardRoller.creditPayout(value);
        }
    }

    protected static class RangeDataSilhouetteOverlay extends BaseCustomUIPanelPlugin {

        protected final FishSpec spec;
        protected PositionAPI pos;

        protected RangeDataSilhouetteOverlay(FishSpec spec) {
            this.spec = spec;
        }

        @Override
        public void positionChanged(PositionAPI position) {
            pos = position;
        }

        @Override
        public void render(float alphaMult) {
            if (pos == null || alphaMult <= 0f) return;

            float size = Math.min(pos.getWidth(), pos.getHeight());
            FishIcons.drawBacklit(spec, pos.getCenterX(), pos.getCenterY(),
                    size * 0.5f, size * 0.7f, alphaMult);
        }
    }

    public static class Blueprint extends FishReward {

        public final String itemId;
        public final String data;

        public Blueprint(String itemId, String data) {
            this.itemId = itemId;
            this.data = data;
        }

        @Override
        public String describe() {
            if (Items.SHIP_BP.equals(itemId)) return named("blueprint", hullName());
            if (Items.WEAPON_BP.equals(itemId)) return named("weapon blueprint", weaponName());
            if (Items.FIGHTER_BP.equals(itemId)) return named("fighter blueprint", wingName());

            return "something out of a crate";
        }

        protected String named(String kind, String what) {
            return what == null ? "a " + kind : "a " + what + " " + kind;
        }

        protected String hullName() {
            ShipHullSpecAPI spec = data == null ? null : Global.getSettings().getHullSpec(data);

            return spec == null ? null : spec.getHullName();
        }

        protected String weaponName() {
            WeaponSpecAPI spec = data == null ? null : Global.getSettings().getWeaponSpec(data);

            return spec == null ? null : spec.getWeaponName();
        }

        protected String wingName() {
            FighterWingSpecAPI spec = data == null ? null : Global.getSettings().getFighterWingSpec(data);

            return spec == null ? null : spec.getWingName();
        }

        @Override
        public void grant() {
            CargoAPI cargo = getPlayerCargo();
            if (cargo == null) return;

            cargo.addSpecial(new SpecialItemData(itemId, data), 1);
        }

        // Printed by vanilla's AddRemoveCommodity item helper, as rule-granted items are.
        @Override
        public Receipt grantWithReceipt() {
            Receipt plain = receipt();
            grant();

            return new Receipt(plain.description, plain.highlight, plain.highlightColor) {
                @Override
                public void addTo(TextPanelAPI text, String verb) {
                    if (text != null) AddRemoveCommodity.addItemGainText(new SpecialItemData(itemId, data), 1, text);
                }
            };
        }
    }

    public static class Ship extends FishReward {

        public final String hullId;
        public final int dMods;

        public Ship(String hullId) {
            this(hullId, 0);
        }

        public Ship(String hullId, int dMods) {
            this.hullId = hullId;
            this.dMods = dMods;
        }

        @Override
        public String describe() {
            ShipHullSpecAPI spec = getSpec();
            if (spec == null) return "a ship";

            String hull = spec.getHullNameWithDashClass();
            String designation = spec.getDesignation();
            String kind = designation == null || designation.isEmpty() ? "ship" : designation.toLowerCase();

            return Misc.getAOrAnFor(hull) + " " + hull + " " + kind;
        }

        @Override
        public void grant() {
            addToPlayerFleet();
        }

        // Printed by vanilla's AddShip helper, as rule-granted ships are.
        @Override
        public Receipt grantWithReceipt() {
            FleetMemberAPI member = addToPlayerFleet();
            if (member == null) return new Receipt(null);

            return new Receipt(member.getVariant().getFullDesignationWithHullNameForShip()) {
                @Override
                public void addTo(TextPanelAPI text, String verb) {
                    if (text != null) AddRemoveCommodity.addFleetMemberGainText(member, text);
                }
            };
        }

        // Named and at full readiness the way FleetFactoryV3 adds a member.
        protected FleetMemberAPI addToPlayerFleet() {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            if (fleet == null || getSpec() == null) return null;

            FleetMemberAPI member = createMember(fleet);
            fleet.getFleetData().addFleetMember(member);
            CampaignHelper.setMaxCR(member);
            // adding a member reports nothing; a fishing ship's second slot must open now
            FishingShips.reconcile();

            return member;
        }

        protected FleetMemberAPI createMember(CampaignFleetAPI fleet) {
            FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                    FishingShips.getStockVariant(hullId));
            if (dMods > 0) addDMods(member);
            member.setShipName(fleet.getFleetData().pickShipName(member, null));

            return member;
        }

        // as DefaultFleetInflater: the stock variant is shared, so a clone becomes the d-hull before the d-mods go on
        protected void addDMods(FleetMemberAPI member) {
            ShipVariantAPI variant = member.getVariant().clone();
            DModManager.setDHull(variant);
            member.setVariant(variant, false, true);
            DModManager.addDMods(member, true, dMods, MathUtils.getRandom());
        }

        // getHullSpec throws for an unknown id instead of returning null
        protected ShipHullSpecAPI getSpec() {
            if (hullId == null) return null;

            try {
                return Global.getSettings().getHullSpec(hullId);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    // The original's fit, d-mods and name on a fresh hull; the original itself stays as it was lost.
    public static class ShipCopy extends Ship {

        public final FleetMemberAPI original;

        public ShipCopy(FleetMemberAPI original) {
            super(original.getHullSpec().getHullId());
            this.original = original;
        }

        @Override
        protected FleetMemberAPI createMember(CampaignFleetAPI fleet) {
            FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                    original.getVariant().clone());
            member.setShipName(original.getShipName());

            return member;
        }
    }

    public abstract String describe();

    public abstract void grant();

    public Receipt receipt() {
        return new Receipt(describe());
    }

    public Receipt grantWithReceipt() {
        Receipt receipt = receipt();
        grant();
        return receipt;
    }

    public Receipt grantWithReceipt(List<FishCatch> handedIn) {
        return grantWithReceipt();
    }

    public static void showReceipts(TextPanelAPI text, Collection<Receipt> receipts) {
        showReceipts(text, receipts, "Gained");
    }

    public static void showReceipts(TextPanelAPI text, Collection<Receipt> receipts, String verb) {
        if (text == null || receipts == null) return;
        for (Receipt receipt : receipts) {
            if (receipt != null) receipt.addTo(text, verb);
        }
        for (Receipt receipt : receipts) {
            if (receipt != null) receipt.addNoteTo(text);
        }
    }

    public boolean addOfferDetails(TooltipMakerAPI tooltip, float pad) {
        return false;
    }

    public boolean hasOfferDetails() {
        return false;
    }

    public String getSchematicKey() {
        return null;
    }

    protected static void addSchematicPurchase(TooltipMakerAPI item, ShopPricing.Price price,
                                               String thing) {
        if (item == null) return;

        item.addPara("Unlocks the %s for purchase at the Fishing Outfitter.", 6f, Misc.getGrayColor(), Misc.getHighlightColor(),
                thing, thing);
    }

    protected static String describeFit(Tackle.Fit fit) {
        if (fit == null) return "fishing rig";

        switch (fit) {
            case DRONE: return "LYNE drone rig";
            case HARPOON: return "harpoon line";
            case SEARCHLIGHT: return "Breach Light rig";
            case BOTH: return "LYNE drone rig or harpoon line";
            default: return "fishing rig";
        }
    }

    public static FishReward credits(int amount) {
        return new Credits(amount);
    }

    public static FishReward questCredits(int amount, float valueMultiplier) {
        return new Credits(amount, valueMultiplier);
    }

    public static FishReward upgradeSchematic(String statId, int targetLevel) {
        return new UpgradeSchematic(statId, targetLevel);
    }

    public static FishReward tackleSchematic(Tackle tackle) {
        return new TackleSchematic(tackle);
    }

    public static FishReward locationData(String speciesId, int fallbackCredits) {
        return new LocationData(speciesId, fallbackCredits);
    }

    public static FishReward backdrop(String backdropId) {
        return new BackdropReward(backdropId);
    }

    public static FishReward blueprint(String itemId, String data) {
        return new Blueprint(itemId, data);
    }

    public static FishReward shipBlueprint(String hullId) {
        return new Blueprint(Items.SHIP_BP, hullId);
    }

    public static FishReward ship(String hullId) {
        return new Ship(hullId);
    }

    public static FishReward shipCopy(FleetMemberAPI original) {
        return new ShipCopy(original);
    }

    // survival: the chain hands its ships over worn, whether given, traded or sold at the friend's price
    public static FishReward chainShip(String hullId) {
        int dMods = SurvivalMode.isOn() ? MathUtils.getRandomNumberInRange(FishConstants.CHAIN_SHIP_MIN_DMODS,
                FishConstants.CHAIN_SHIP_MAX_DMODS) : 0;

        return new Ship(hullId, dMods);
    }

    public static FishReward specialItem(String itemId, String data) {
        return new Blueprint(itemId, data);
    }

    protected static CargoAPI getPlayerCargo() {
        return Global.getSector().getPlayerFleet() == null
                ? null : Global.getSector().getPlayerFleet().getCargo();
    }
}
