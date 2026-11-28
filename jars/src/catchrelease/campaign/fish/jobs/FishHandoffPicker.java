package catchrelease.campaign.fish.jobs;

import catchrelease.campaign.fish.data.FishCatch;
import catchrelease.campaign.fish.items.FishItems;
import catchrelease.campaign.fish.shop.FishCurrency;
import catchrelease.campaign.fish.shop.FishRequirement;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoPickerListener;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FishHandoffPicker {

    public interface Listener {

        void picked(Selection selection);

        void cancelled();
    }

    public interface Eligibility {

        boolean accepts(FishCatch fish);
    }

    public static final class Selection {

        protected final List<SpecialItemData> items;
        protected final List<FishCatch> contents;
        protected final FishCatch bestForFirstAsk;
        protected final boolean boxed;

        protected Selection(List<SpecialItemData> items, List<FishCatch> contents,
                            FishCatch bestForFirstAsk, boolean boxed) {
            this.items = items;
            this.contents = contents;
            this.bestForFirstAsk = bestForFirstAsk;
            this.boxed = boxed;
        }

        public FishCatch getBestForFirstAsk() {
            return bestForFirstAsk;
        }

        public List<FishCatch> getContents() {
            return contents;
        }

        public boolean spend() {
            if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) {
                return false;
            }

            CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();

            return boxed ? spendBoxed(cargo) : spendLoose(cargo);
        }

        protected boolean spendLoose(CargoAPI cargo) {
            Map<SpecialItemData, Integer> quantities = new LinkedHashMap<>();

            for (SpecialItemData item : items) quantities.merge(item, 1, Integer::sum);

            for (Map.Entry<SpecialItemData, Integer> entry : quantities.entrySet()) {
                if (cargo.getQuantity(CargoAPI.CargoItemType.SPECIAL, entry.getKey())
                        < entry.getValue()) return false;
            }

            for (Map.Entry<SpecialItemData, Integer> entry : quantities.entrySet()) {
                cargo.removeItems(CargoAPI.CargoItemType.SPECIAL, entry.getKey(), entry.getValue());
            }

            return true;
        }

        protected boolean spendBoxed(CargoAPI cargo) {
            Map<String, Integer> need = new LinkedHashMap<>();
            for (FishCatch fish : contents) need.merge(fish.encode(), 1, Integer::sum);

            Map<String, Integer> aboard = new LinkedHashMap<>();
            for (CargoStackAPI stack : cargo.getStacksCopy()) {
                SpecialItemData data = stack.getSpecialDataIfSpecial();
                if (data == null) continue;

                if (FishItems.FISH.equals(data.getId())) {
                    aboard.merge(data.getData(), (int) stack.getSize(), Integer::sum);
                } else if (FishItems.isContainer(data)) {
                    for (FishCatch fish : FishItems.decodeBundle(data.getData())) {
                        aboard.merge(fish.encode(), (int) stack.getSize(), Integer::sum);
                    }
                }
            }

            for (Map.Entry<String, Integer> entry : need.entrySet()) {
                Integer have = aboard.get(entry.getKey());
                if (have == null || have < entry.getValue()) return false;
            }

            for (Map.Entry<String, Integer> entry : need.entrySet()) {
                final String key = entry.getKey();

                int left = FishCurrency.spendMatching(cargo,
                        fish -> key.equals(fish.encode()), entry.getValue(), false);
                if (left > 0) {
                    left = FishCurrency.spendMatching(cargo,
                            fish -> key.equals(fish.encode()), left, true);
                }

                if (left > 0) return false;
            }

            return true;
        }
    }

    protected static final class Candidate {

        protected final SpecialItemData item;
        protected final FishCatch fish;

        protected Candidate(SpecialItemData item, FishCatch fish) {
            this.item = item;
            this.fish = fish;
        }
    }

    private FishHandoffPicker() {
    }

    public static boolean show(InteractionDialogAPI dialog, String title,
                               final List<FishRequirement> asks, final Listener listener) {
        return show(dialog, title, asks, null, listener);
    }

    public static boolean show(InteractionDialogAPI dialog, String title, String confirmText,
                               final List<FishRequirement> asks, final Listener listener) {
        return show(dialog, title, confirmText, asks, null, listener);
    }

    public static boolean show(InteractionDialogAPI dialog, String title,
                               final List<FishRequirement> asks, final Eligibility eligibility,
                               final Listener listener) {
        return show(dialog, title, "Hand over", asks, eligibility, listener);
    }

    protected static boolean show(InteractionDialogAPI dialog, String title, String confirmText,
                                  final List<FishRequirement> asks,
                                  final Eligibility eligibility, final Listener listener) {
        if (dialog == null || listener == null || asks == null || asks.isEmpty()) return false;
        if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) return false;

        CargoAPI player = Global.getSector().getPlayerFleet().getCargo();
        FishItems.unbox(player);

        CargoAPI offer = Global.getFactory().createCargo(true);
        for (CargoStackAPI stack : player.getStacksCopy()) {
            SpecialItemData data = stack.getSpecialDataIfSpecial();
            if (data == null || !FishItems.FISH.equals(data.getId())) continue;

            FishCatch fish = FishCatch.decode(data.getData());
            if (fish == null || !matchesAny(fish, asks)
                    || eligibility != null && !eligibility.accepts(fish)) continue;

            offer.addItems(CargoAPI.CargoItemType.SPECIAL, data, stack.getSize());
        }
        offer.sort();

        final int required = requiredCount(asks);
        final String confirm = confirmText == null || confirmText.trim().isEmpty()
                ? "Hand over"
                : confirmText;

        dialog.showCargoPickerDialog(title, confirm, "Never mind", false, 350f, offer,
                new CargoPickerListener() {
                    @Override
                    public void pickedCargo(CargoAPI picked) {
                        Selection selection = match(picked, asks);

                        if (selection != null) {
                            listener.picked(selection);
                            return;
                        }

                        if (picked == null || picked.getStacksCopy().isEmpty()) {
                            listener.cancelled();
                            return;
                        }

                        if (dialog.getTextPanel() != null) {
                            dialog.getTextPanel().addPara(
                                    "That selection does not cover the order - nothing was"
                                            + " handed over.",
                                    Misc.getNegativeHighlightColor());
                        }

                        showNextFrame(() -> show(
                                dialog, title, confirm, asks, eligibility, listener));
                    }

                    @Override
                    public void cancelledCargoSelection() {
                        listener.cancelled();
                    }

                    @Override
                    public void recreateTextPanel(TooltipMakerAPI panel, CargoAPI cargo,
                                                  CargoStackAPI pickedUp,
                                                  boolean pickedUpFromSource,
                                                  CargoAPI combined) {
                        int selected = countLoose(combined);
                        boolean ready = match(combined, asks) != null;

                        // one line per ask, ticking off as the selection covers it - refreshed every frame by the picker itself
                        panel.addPara("The order:", 0f);

                        List<Candidate> picked = readLoose(combined);
                        boolean[] consumed = new boolean[picked.size()];

                        for (FishRequirement ask : asks) {
                            int need = Math.max(0, ask.count);
                            int have = Math.min(need, attribute(ask, picked, consumed));
                            boolean met = have >= need;

                            String request = ask.describe();
                            LabelAPI line = panel.addPara((met ? "[OK] " : "[  ] ")
                                            + have + " / " + need + " - %s", 3f,
                                    met ? Misc.getPositiveHighlightColor() : Misc.getGrayColor(),
                                    Misc.getHighlightColor(), request);
                            FishRequirement.highlight(line, asks, request);
                        }

                        panel.addPara("Selected: %s of %s specimens.", 10f,
                                ready ? Misc.getPositiveHighlightColor() : Misc.getGrayColor(),
                                String.valueOf(selected), String.valueOf(required));

                        if (selected > required) {
                            panel.addPara("Only what the order asks will be taken - a larger"
                                    + " selection is refused.", Misc.getNegativeHighlightColor(), 5f);
                        } else if (!ready) {
                            panel.addPara("The selection does not yet cover the full request.",
                                    Misc.getGrayColor(), 5f);
                        }
                    }
                });

        return true;
    }

    protected static void showNextFrame(final Runnable action) {
        Global.getSector().addTransientScript(new EveryFrameScript() {

            protected boolean done;

            @Override
            public boolean isDone() {
                return done;
            }

            @Override
            public boolean runWhilePaused() {
                return true;
            }

            @Override
            public void advance(float amount) {
                if (done) return;

                done = true;
                action.run();
            }
        });
    }

    public static Selection autoSelect(List<FishRequirement> asks, Eligibility eligibility) {
        if (asks == null || asks.isEmpty()) return null;
        if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) return null;

        List<Candidate> candidates = new ArrayList<>();
        for (CargoStackAPI stack
                : Global.getSector().getPlayerFleet().getCargo().getStacksCopy()) {
            SpecialItemData data = stack.getSpecialDataIfSpecial();
            if (data == null) continue;

            List<FishCatch> held = new ArrayList<>();
            if (FishItems.FISH.equals(data.getId())) {
                FishCatch fish = FishCatch.decode(data.getData());
                if (fish != null) held.add(fish);
            } else if (FishItems.isContainer(data)) {
                held.addAll(FishItems.decodeBundle(data.getData()));
            }

            for (FishCatch fish : held) {
                if (fish.getSpec() == null || !autoPayableByAny(fish, asks)) continue;
                if (eligibility != null && !eligibility.accepts(fish)) continue;

                for (int i = 0; i < (int) stack.getSize(); i++) {
                    candidates.add(new Candidate(FishItems.toItem(fish), fish));
                }
            }
        }

        // worst-first, so the assignment reaches for the cheapest fish that still qualifies
        candidates.sort(java.util.Comparator.comparingDouble(c -> c.fish.getValue()));

        int required = requiredCount(asks);
        if (candidates.size() < required) return null;

        int[] slots = new int[required];
        int at = 0;
        for (int ask = 0; ask < asks.size(); ask++) {
            for (int i = 0; i < Math.max(0, asks.get(ask).count); i++) slots[at++] = ask;
        }

        int[] assignment = assign(slots, candidates, asks, true);
        if (assignment == null) return null;

        List<SpecialItemData> items = new ArrayList<>();
        List<FishCatch> contents = new ArrayList<>();
        FishCatch best = null;

        for (int slot = 0; slot < assignment.length; slot++) {
            Candidate candidate = candidates.get(assignment[slot]);
            items.add(candidate.item);
            contents.add(candidate.fish);

            if (slots[slot] == 0 && (best == null
                    || candidate.fish.getSizeFraction() > best.getSizeFraction())) {
                best = candidate.fish;
            }
        }

        return new Selection(items, contents, best, true);
    }

    protected static Selection match(CargoAPI picked, List<FishRequirement> asks) {
        List<Candidate> candidates = readLoose(picked);
        int required = requiredCount(asks);
        if (candidates.size() != required) return null;

        int[] slots = new int[required];
        int at = 0;
        for (int ask = 0; ask < asks.size(); ask++) {
            for (int i = 0; i < Math.max(0, asks.get(ask).count); i++) slots[at++] = ask;
        }

        int[] assignment = assign(slots, candidates, asks, false);
        if (assignment == null) return null;

        List<SpecialItemData> items = new ArrayList<>();
        List<FishCatch> contents = new ArrayList<>();
        FishCatch best = null;

        for (int slot = 0; slot < assignment.length; slot++) {
            Candidate candidate = candidates.get(assignment[slot]);
            items.add(candidate.item);
            contents.add(candidate.fish);

            if (slots[slot] == 0 && (best == null
                    || candidate.fish.getSizeFraction() > best.getSizeFraction())) {
                best = candidate.fish;
            }
        }

        return new Selection(items, contents, best, false);
    }

    protected static int[] assign(int[] slots, List<Candidate> candidates,
                                  List<FishRequirement> asks, boolean automatic) {
        List<List<Integer>> allowed = new ArrayList<>();
        List<List<String>> speciesChoices = new ArrayList<>();

        for (FishRequirement ask : asks) {
            List<Integer> matching = new ArrayList<>();
            Map<String, Integer> perSpecies = new LinkedHashMap<>();

            for (int i = 0; i < candidates.size(); i++) {
                FishCatch fish = candidates.get(i).fish;
                if (automatic ? !FishCurrency.isAutoPayable(ask, fish) : !ask.matches(fish)) continue;

                matching.add(i);
                perSpecies.merge(fish.speciesId, 1, Integer::sum);
            }

            if (matching.size() < Math.max(0, ask.count)) return null;
            allowed.add(matching);

            if (!ask.sameSpecies || ask.speciesId != null) {
                speciesChoices.add(null);
                continue;
            }

            // candidates are worst first, so species keep the order of their cheapest specimen
            List<String> species = new ArrayList<>();
            for (Map.Entry<String, Integer> entry : perSpecies.entrySet()) {
                if (entry.getValue() >= ask.count) species.add(entry.getKey());
            }
            if (species.isEmpty() && ask.count > 0) return null;
            speciesChoices.add(species);
        }

        return assignWithSpecies(0, new String[asks.size()], slots, candidates, allowed, speciesChoices);
    }

    protected static int[] assignWithSpecies(int ask, String[] chosen, int[] slots,
                                             List<Candidate> candidates, List<List<Integer>> allowed,
                                             List<List<String>> speciesChoices) {
        if (ask >= speciesChoices.size()) return matchSlots(chosen, slots, candidates, allowed);

        List<String> choices = speciesChoices.get(ask);
        if (choices == null || choices.isEmpty()) {
            return assignWithSpecies(ask + 1, chosen, slots, candidates, allowed, speciesChoices);
        }

        for (String species : choices) {
            chosen[ask] = species;
            int[] assignment = assignWithSpecies(ask + 1, chosen, slots, candidates, allowed, speciesChoices);
            if (assignment != null) return assignment;
        }

        chosen[ask] = null;
        return null;
    }

    protected static int[] matchSlots(String[] chosen, int[] slots, List<Candidate> candidates,
                                      List<List<Integer>> allowed) {
        List<List<Integer>> perAsk = new ArrayList<>();
        for (int ask = 0; ask < allowed.size(); ask++) {
            if (chosen[ask] == null) {
                perAsk.add(allowed.get(ask));
                continue;
            }

            List<Integer> sameSpecies = new ArrayList<>();
            for (int i : allowed.get(ask)) {
                if (chosen[ask].equals(candidates.get(i).fish.speciesId)) sameSpecies.add(i);
            }
            perAsk.add(sameSpecies);
        }

        int[] owner = new int[candidates.size()];
        Arrays.fill(owner, -1);
        int[] assignment = new int[slots.length];

        for (int slot = 0; slot < slots.length; slot++) {
            if (takeFree(slot, slots, perAsk, owner, assignment)) continue;
            if (!augment(slot, slots, perAsk, owner, assignment, new boolean[candidates.size()])) return null;
        }

        return assignment;
    }

    // the cheapest free fish first, so a request that needs no reshuffling stays worst first
    protected static boolean takeFree(int slot, int[] slots, List<List<Integer>> perAsk,
                                      int[] owner, int[] assignment) {
        for (int i : perAsk.get(slots[slot])) {
            if (owner[i] != -1) continue;

            owner[i] = slot;
            assignment[slot] = i;
            return true;
        }

        return false;
    }

    protected static boolean augment(int slot, int[] slots, List<List<Integer>> perAsk,
                                     int[] owner, int[] assignment, boolean[] visited) {
        for (int i : perAsk.get(slots[slot])) {
            if (visited[i]) continue;
            visited[i] = true;

            if (owner[i] == -1 || augment(owner[i], slots, perAsk, owner, assignment, visited)) {
                owner[i] = slot;
                assignment[slot] = i;
                return true;
            }
        }

        return false;
    }

    protected static int attribute(FishRequirement ask, List<Candidate> picked,
                                   boolean[] consumed) {
        int need = Math.max(0, ask.count);
        if (need <= 0) return 0;

        if (ask.sameSpecies && ask.speciesId == null) {
            Map<String, List<Integer>> bySpecies = new LinkedHashMap<>();
            for (int i = 0; i < picked.size(); i++) {
                if (consumed[i] || !ask.matches(picked.get(i).fish)) continue;
                bySpecies.computeIfAbsent(picked.get(i).fish.speciesId,
                        k -> new ArrayList<>()).add(i);
            }

            List<Integer> best = null;
            for (List<Integer> group : bySpecies.values()) {
                if (best == null || group.size() > best.size()) best = group;
            }
            if (best == null) return 0;

            int took = 0;
            for (int i : best) {
                if (took >= need) break;
                consumed[i] = true;
                took++;
            }
            return took;
        }

        int took = 0;
        for (int i = 0; i < picked.size(); i++) {
            if (took >= need) break;
            if (consumed[i] || !ask.matches(picked.get(i).fish)) continue;
            consumed[i] = true;
            took++;
        }
        return took;
    }

    protected static List<Candidate> readLoose(CargoAPI cargo) {
        List<Candidate> out = new ArrayList<>();
        if (cargo == null) return out;

        for (CargoStackAPI stack : cargo.getStacksCopy()) {
            SpecialItemData data = stack.getSpecialDataIfSpecial();
            if (data == null || !FishItems.FISH.equals(data.getId())) continue;

            FishCatch fish = FishCatch.decode(data.getData());
            if (fish == null) continue;

            for (int i = 0; i < (int) stack.getSize(); i++) out.add(new Candidate(data, fish));
        }

        return out;
    }

    protected static int countLoose(CargoAPI cargo) {
        return readLoose(cargo).size();
    }

    protected static int requiredCount(List<FishRequirement> asks) {
        int total = 0;
        for (FishRequirement ask : asks) total += Math.max(0, ask.count);

        return total;
    }

    protected static boolean matchesAny(FishCatch fish, List<FishRequirement> asks) {
        for (FishRequirement ask : asks) if (ask.matches(fish)) return true;

        return false;
    }

    protected static boolean autoPayableByAny(FishCatch fish, List<FishRequirement> asks) {
        for (FishRequirement ask : asks) if (FishCurrency.isAutoPayable(ask, fish)) return true;

        return false;
    }

    protected static String describe(List<FishRequirement> asks) {
        List<String> parts = new ArrayList<>();
        for (FishRequirement ask : asks) parts.add(ask.describe());

        if (parts.size() == 1) return parts.get(0);

        StringBuilder out = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out.append(i == parts.size() - 1 ? " and " : ", ");
            out.append(parts.get(i));
        }

        return out.toString();
    }
}
