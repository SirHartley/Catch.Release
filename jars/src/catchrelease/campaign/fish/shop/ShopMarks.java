package catchrelease.campaign.fish.shop;

import catchrelease.campaign.fish.data.FishCatch;
import catchrelease.campaign.fish.data.FishSpec;
import catchrelease.campaign.fish.ships.FishingShips;
import catchrelease.campaign.fish.tackle.Tackle;
import catchrelease.campaign.fish.tackle.TackleManager;
import catchrelease.helper.loading.SpriteLoader;
import catchrelease.memory.upgrades.UpgradeManager;
import catchrelease.memory.upgrades.UpgradeStat;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ShopMarks {

    // white textures drawn at native size and tinted; a new size needs its own texture
    public enum Star {

        ITEM("star_9", 9f),
        SMALL("star_13", 13f),
        ROW("star_17", 17f);

        public final String id;
        public final float size;

        Star(String id, float size) {
            this.id = id;
            this.size = size;
        }
    }

    public static final String KEY = "$catchrelease_shop_marks";
    protected static final String OPEN_STAR = "star_17_open";
    // an item star's box sits this far in from the picture's right and bottom edge
    public static final float ITEM_STAR_INSET = 5f;
    // a list row's star is centred this far in from the row's right end
    public static final float STAR_INSET = 8f;

    protected static final long WANTED_CACHE_MS = 250L;
    protected static final catchrelease.helper.cache.TimedValue<List<Ask>> wantedAsks =
            new catchrelease.helper.cache.TimedValue<>(WANTED_CACHE_MS);

    public static class Ask {

        public final String name;
        public final FishRequirement requirement;

        public Ask(String name, FishRequirement requirement) {
            this.name = name;
            this.requirement = requirement;
        }
    }

    protected static class UpgradeMark {

        final UpgradeStat stat;
        final int targetLevel;

        UpgradeMark(UpgradeStat stat, int targetLevel) {
            this.stat = stat;
            this.targetLevel = targetLevel;
        }
    }

    @SuppressWarnings("unchecked")
    public static Set<String> getMarkedKeys() {
        if (Global.getSector() == null) return new LinkedHashSet<>();

        Object stored = Global.getSector().getPersistentData().get(KEY);

        if (!(stored instanceof Set)) {
            Set<String> fresh = new LinkedHashSet<>();
            Global.getSector().getPersistentData().put(KEY, fresh);
            return fresh;
        }

        return (Set<String>) stored;
    }

    public static String getMarkKey(ShopEntry entry) {
        if (entry == null) return null;

        return entry.isUpgrade()
                ? getUpgradeMarkKey(entry.stat.id, entry.getLevel() + 1)
                : entry.getKey();
    }

    public static String getUpgradeMarkKey(String statId, int targetLevel) {
        return statId == null || targetLevel <= 0
                ? null : "stat:" + statId + ":" + targetLevel;
    }

    public static boolean isMarked(String entryKey) {
        return entryKey != null && getMarkedKeys().contains(entryKey);
    }

    public static boolean isMarked(ShopEntry entry) {
        return isMarked(getMarkKey(entry));
    }

    public static boolean isMarkedUpgrade(String statId, int targetLevel) {
        return isMarked(getUpgradeMarkKey(statId, targetLevel));
    }

    // marked on any rig's shelf
    public static boolean isMarkedTackle(Tackle tackle) {
        if (tackle == null) return false;

        for (Tackle.Fit rig : Tackle.Fit.values()) {
            if (rig.isRig() && isMarked("tackle:" + rig.name() + ":" + tackle.name())) return true;
        }

        return false;
    }

    public static boolean mark(String entryKey) {
        if (entryKey == null) return false;

        boolean changed = getMarkedKeys().add(entryKey);
        if (changed) invalidateWantedCache();
        return changed;
    }

    public static boolean unmark(String entryKey) {
        if (entryKey == null) return false;

        boolean changed = getMarkedKeys().remove(entryKey);
        if (changed) invalidateWantedCache();
        return changed;
    }

    public static void toggle(String entryKey) {
        if (entryKey == null) return;

        if (!unmark(entryKey)) mark(entryKey);
    }

    public static void toggle(ShopEntry entry) {
        ShopSchematics.clearFresh(entry);

        toggle(getMarkKey(entry));
    }

    /**
     * Clears a module's mark on every shelf it appears on.
     * <p>
     * A BOTH-fit module is two entries with two keys - one per rig - so unmarking the shelf it was
     * bought from left the other shelf's row drawn as owned and still marked.
     */
    public static void unmarkTackle(Tackle tackle) {
        if (tackle == null) return;

        for (Tackle.Fit rig : Tackle.Fit.values()) {
            if (rig.isRig()) unmark("tackle:" + rig.name() + ":" + tackle.name());
        }
    }

    public static boolean isMarkable(ShopEntry entry) {
        if (entry == null) return false;
        if (entry.isUndiscovered()) return false;

        ShopPricing.Price price = entry.getPrice();

        return price != null && price.fish != null;
    }

    public static List<FishRequirement> getMarkedRequirements() {
        List<FishRequirement> out = new ArrayList<>();

        for (String key : getMarkedKeys()) {
            ShopPricing.Price price = null;

            if (key.startsWith("stat:")) {
                UpgradeMark mark = parseUpgradeMark(key);
                if (mark == null || mark.targetLevel != mark.stat.level + 1) continue;
                if (!ShopSchematics.has(mark.stat, mark.targetLevel)) continue;

                price = ShopPricing.getPrice(mark.stat);
            } else if (key.startsWith("tackle:")) {
                String[] parts = key.split(":", 3);
                if (parts.length < 3) continue;

                Tackle tackle;
                try {
                    tackle = Tackle.valueOf(parts[2]);
                } catch (IllegalArgumentException e) {
                    continue;
                }

                if (TackleManager.isOwned(tackle) || FishingShips.isShipModule(tackle)) continue;
                if (!ShopSchematics.has(tackle)) continue;

                price = ShopPricing.getPrice(tackle);
            }

            if (price != null && price.fish != null) out.add(price.fish);
        }

        return out;
    }

    public static boolean isMarked(FishCatch entry) {
        if (entry == null) return false;

        for (FishRequirement ask : getMarkedRequirements()) {
            if (ask.matches(entry)) return true;
        }

        return false;
    }

    public static boolean isMarked(FishSpec spec) {
        if (spec == null) return false;

        for (FishRequirement ask : getMarkedRequirements()) {
            if (ask.couldBeSatisfiedBy(spec)) return true;
        }

        return false;
    }

    protected static void invalidateWantedCache() {
        wantedAsks.invalidate();
    }

    protected static List<Ask> getWantedAsks() {
        return wantedAsks.get(System.currentTimeMillis(), () -> {
            List<Ask> out = new ArrayList<>(getMarkedAsks());

            if (Global.getSector() != null) {
                for (com.fs.starfarer.api.campaign.comm.IntelInfoPlugin intel
                        : Global.getSector().getIntelManager().getIntel()) {
                    if (intel.isEnding() || intel.isEnded()) continue;
                    if (!(intel instanceof FishAsker asker)) continue;
                    String name = asker.getAskerName();
                    if (name == null || name.isEmpty()) continue;

                    for (FishRequirement requirement : asker.getAsks()) {
                        if (requirement != null) out.add(new Ask(name, requirement));
                    }
                }
            }

            return out;
        });
    }

    public static boolean isWanted(FishCatch entry) {
        if (entry == null) return false;

        for (Ask ask : getWantedAsks()) {
            if (ask.requirement.matches(entry)) return true;
        }

        return false;
    }

    public static boolean isWanted(FishSpec spec) {
        if (spec == null) return false;

        for (Ask ask : getWantedAsks()) {
            if (ask.requirement.couldBeSatisfiedBy(spec)) return true;
        }

        return false;
    }

    public static List<Ask> getMarkedAsks() {
        List<Ask> out = new ArrayList<>();
        java.util.Set<Tackle> seen = new java.util.LinkedHashSet<>();

        for (String key : getMarkedKeys()) {
            if (key.startsWith("stat:")) {
                UpgradeMark mark = parseUpgradeMark(key);
                if (mark == null || mark.targetLevel != mark.stat.level + 1) continue;
                if (!ShopSchematics.has(mark.stat, mark.targetLevel)) continue;

                ShopPricing.Price price = ShopPricing.getPrice(mark.stat);
                if (price != null && price.fish != null) {
                    out.add(new Ask(ShopEntry.of(mark.stat).getName() + " tier "
                            + mark.targetLevel, price.fish));
                }
            } else if (key.startsWith("tackle:")) {
                String[] parts = key.split(":", 3);
                if (parts.length < 3) continue;

                Tackle tackle;
                try {
                    tackle = Tackle.valueOf(parts[2]);
                } catch (IllegalArgumentException e) {
                    continue;
                }

                if (TackleManager.isOwned(tackle) || FishingShips.isShipModule(tackle)) continue;
                if (!ShopSchematics.has(tackle)) continue;
                // one module marked on both its shelves is still one thing to save for
                if (!seen.add(tackle)) continue;

                ShopPricing.Price price = ShopPricing.getPrice(tackle);
                if (price != null && price.fish != null) {
                    out.add(new Ask(tackle.name, price.fish));
                }
            }
        }

        return out;
    }

    protected static UpgradeMark parseUpgradeMark(String key) {
        if (key == null || UpgradeManager.getInstance() == null) return null;

        String[] parts = key.split(":", 3);
        if (parts.length != 3 || !"stat".equals(parts[0])) return null;

        UpgradeStat stat = UpgradeManager.getInstance().getAll().get(parts[1]);
        if (stat == null) return null;

        try {
            int targetLevel = Integer.parseInt(parts[2]);
            if (targetLevel <= 0 || targetLevel > stat.maxLevel) return null;

            return new UpgradeMark(stat, targetLevel);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static List<String> getRequiredBy(FishSpec spec) {
        List<String> out = new ArrayList<>();
        if (spec == null) return out;

        for (Ask ask : getWantedAsks()) {
            if (ask.requirement.couldBeSatisfiedBy(spec) && !out.contains(ask.name)) {
                out.add(ask.name);
            }
        }

        return out;
    }

    public static List<String> getRequiredBy(FishCatch entry) {
        List<String> out = new ArrayList<>();
        if (entry == null) return out;

        for (Ask ask : getWantedAsks()) {
            if (ask.requirement.matches(entry) && !out.contains(ask.name)) {
                out.add(ask.name);
            }
        }

        return out;
    }

    public static void drawStar(float centerX, float centerY, Star star, float alphaMult) {
        drawSprite(star.id, star.size, centerX, centerY, Misc.getHighlightColor(), alphaMult);
    }

    // the shop row's star while not set: a rim in the given colour around a black face
    public static void drawOpenStar(float centerX, float centerY, Color rim, float alphaMult) {
        drawSprite(OPEN_STAR, Star.ROW.size, centerX, centerY, rim, alphaMult);
    }

    public static void drawItemStar(float x, float y, float w, float alphaMult) {
        float half = Star.ITEM.size * 0.5f;

        drawStar(x + w - ITEM_STAR_INSET - half, y + ITEM_STAR_INSET + half, Star.ITEM, alphaMult);
    }

    protected static void drawSprite(String id, float size, float centerX, float centerY,
                                     Color color, float alphaMult) {
        if (alphaMult <= 0f) return;

        SpriteAPI sprite = SpriteLoader.getSprite(id);
        if (sprite == null || sprite.getWidth() <= 0f) return;

        // native size on whole pixels: each texture is antialiased for its own size and blurs when scaled or offset
        sprite.setSize(size, size);
        sprite.setColor(color);
        sprite.setNormalBlend();
        sprite.setAlphaMult(alphaMult);
        sprite.render(Math.round(centerX - size * 0.5f), Math.round(centerY - size * 0.5f));
    }
}
