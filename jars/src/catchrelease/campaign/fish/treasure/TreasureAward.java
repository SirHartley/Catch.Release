package catchrelease.campaign.fish.treasure;

import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.PerShipData;

import java.util.ArrayList;
import java.util.List;
import java.awt.Color;

public class TreasureAward {

    public final TreasureRarity rarity;
    public final String label;
    public final Color color;
    public final List<Item> items = new ArrayList<>();
    // listed in items too, but only handed over by BycatchRecovery
    public final List<PerShipData> wrecks = new ArrayList<>();

    public static class Item {

        public final String name;
        public final String sprite;
        public final int count;
        public final Color color;

        public Item(String name, String sprite, int count) {
            this(name, sprite, count, null);
        }

        public Item(String name, String sprite, int count, Color color) {
            this.name = name;
            this.sprite = sprite;
            this.count = Math.max(1, count);
            this.color = color;
        }
    }

    public TreasureAward(TreasureRarity rarity) {
        this(rarity, rarity == null ? null : rarity.name, rarity == null ? null : rarity.color);
    }

    // rarity still ranks the award for the loot card; label and colour name it there and in the catch log
    public TreasureAward(TreasureRarity rarity, String label, Color color) {
        this.rarity = rarity;
        this.label = label;
        this.color = color;
    }

    public String describe() {
        StringBuilder out = new StringBuilder();

        for (Item item : items) {
            if (!out.isEmpty()) out.append(", ");

            out.append(item.name);
            if (item.count > 1) out.append(" x").append(item.count);
        }

        return out.isEmpty() ? "nothing" : out.toString();
    }
}
