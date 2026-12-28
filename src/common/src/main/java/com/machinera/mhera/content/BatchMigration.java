package com.machinera.mhera.content;

import com.machinera.mhera.content.ChemicalPoolLogic.ItemView;
import com.machinera.mhera.content.ChemicalPoolLogic.MatchResult;
import com.machinera.mhera.content.ChemicalPoolLogic.TankView;
import java.util.List;
import java.util.TreeSet;

/** In-flight decisions shared by both reaction channels and workshop controllers. */
public final class BatchMigration {
    private BatchMigration() {}

    /** Stable on-disk and menu codes. Only the last four require the operator's approval. */
    public enum State {
        READY,
        INPUT,
        OUTPUT,
        CARBON,
        TANK,
        TRAY,
        POWER,
        SHARED,
        PAUSED,
        HEAT,
        RETIRED,
        WRONG_MACHINE,
        WRONG_INPUT,
        UNKNOWN;

        /** Whether new processing must wait for explicit release. */
        public boolean held() {
            return this == RETIRED
                    || this == WRONG_MACHINE
                    || this == WRONG_INPUT
                    || this == UNKNOWN;
        }

        /** Treat unknown nonzero data as an unverified batch. */
        public static State from(int number) {
            return number >= 0 && number < VALUES.length ? VALUES[number] : UNKNOWN;
        }

        private static final State[] VALUES = values();
    }

    /** A reason plus the only progress still eligible to be committed. */
    public record Review(State state, int progress) {}

    /**
     * Validate against the previous definition before replacing a pinned target or spending energy.
     */
    public static Review review(
            int progress,
            long before,
            long after,
            boolean changedLegacy,
            boolean recognizedLegacy,
            boolean foreign) {
        if (before == 0 && progress > 0 && !changedLegacy && !recognizedLegacy)
            return new Review(State.UNKNOWN, progress);
        boolean changed = before == 0 ? changedLegacy : before != after;
        if (changed && foreign) return new Review(State.WRONG_INPUT, progress);
        return new Review(State.READY, changed ? 0 : progress);
    }

    /** Definition identity excludes its name, position and all localized presentation. */
    public static long signature(ChemicalReactionRecipe recipe) {
        return stamp(
                recipe.fluidInputs()
                        + "|"
                        + recipe.itemInputs()
                        + "|"
                        + recipe.fluidOutputs()
                        + "|"
                        + recipe.itemOutputs()
                        + "|"
                        + recipe.duration()
                        + "|"
                        + recipe.energyPerTick()
                        + "|"
                        + recipe.heatTier().id()
                        + "|"
                        + new TreeSet<>(recipe.requiredMods()));
    }

    /** Subtract a pending lane's claims from fresh snapshots before matching the second lane. */
    public static void reserve(
            MatchResult prior,
            List<TankView> inputs,
            List<TankView> outputs,
            List<ItemView> trays,
            List<ItemView> products) {
        if (prior == null || !prior.ready()) return;
        for (var d : prior.fluidDebits()) {
            var lane = inputs.get(d.tankIndex());
            inputs.set(
                    d.tankIndex(),
                    new TankView(lane.fluidId(), lane.amount() - d.amountMb(), lane.capacity()));
        }
        for (var d : prior.itemDebits()) {
            var lane = trays.get(d.slotIndex());
            trays.set(
                    d.slotIndex(),
                    new ItemView(lane.itemId(), lane.count() - d.count(), lane.maxStackSize()));
        }
        for (var c : prior.fluidCredits()) {
            var lane = outputs.get(c.tankIndex());
            outputs.set(
                    c.tankIndex(),
                    new TankView(c.fluidId(), lane.amount() + c.amountMb(), lane.capacity()));
        }
        for (var c : prior.itemCredits()) {
            var lane = products.get(c.slotIndex());
            products.set(
                    c.slotIndex(),
                    new ItemView(c.itemId(), lane.count() + c.count(), lane.maxStackSize()));
        }
    }

    /** Stable content marker. Zero is reserved for old saves with no marker. */
    public static long stamp(String text) {
        long marker = 0xcbf29ce484222325L;
        for (int i = 0; i < text.length(); ++i) marker = (marker ^ text.charAt(i)) * 0x100000001b3L;
        return marker == 0 ? 1 : marker;
    }
}
