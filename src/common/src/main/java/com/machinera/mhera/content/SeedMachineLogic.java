package com.machinera.mhera.content;

import com.machinera.mhera.api.crop.CropGenome;
import com.machinera.mhera.api.crop.CropLineage;

/** Seed sorting and propagation rules shared by the server and the machine panels. */
public final class SeedMachineLogic {
    private SeedMachineLogic() {}

    /** Number of seed bags produced together. */
    public static final int BAGS = 4;

    /** A single propagation cycle, measured in powered ticks. */
    public static final int TICKS = BAGS * 32;

    /** Electricity consumed on each running tick of the propagator. */
    public static final int FE_PER_TICK = 128;

    /** Water reserved for the complete batch, in millibuckets. */
    public static final int WATER_MB = BAGS * 250;

    /** Fertilizer slurry reserved for the complete batch, in millibuckets. */
    public static final int SLURRY_MB = BAGS * 100;

    /** Base power per sorted bag, before identification costs. */
    public static final int SORT_FE = 64;

    /** Tick interval between bags on the sorter. */
    public static final int SORT_TICKS = 10;

    /** Each lane has its own storage. No seed is destroyed for failing a filter. */
    public enum Lane {
        SELECTED,
        RESERVE,
        NOVEL
    }

    /** Form zero allows either specialization. A blank species filter allows all species. */
    public record Filter(int growth, int gain, int resistance, int form, boolean stableOnly) {
        /** Restrict disk and menu values to the bounds supported by the crop definitions. */
        public Filter {
            growth = clamp(growth);
            gain = clamp(gain);
            resistance = clamp(resistance);
            form = Math.max(0, Math.min(2, form));
        }

        private static int clamp(int value) {
            return Math.max(0, Math.min(31, value));
        }

        /** Manual selections take precedence over setting aside newly expressed traits. */
        public Lane classify(String reference, String speciesId, CropGenome genome) {
            return classify(reference, 0, speciesId, genome);
        }

        /** An identified flavored reference also selects the same flavor within that species. */
        public Lane classify(String reference, int flavor, String speciesId, CropGenome genome) {
            int branch = CropLineage.form(speciesId, genome);
            boolean matches =
                    (reference.isEmpty() || reference.equals(speciesId))
                            && (flavor == 0 || flavor == CropLineage.flavor(genome))
                            && genome.integer("mhera:growth", 0) >= growth
                            && genome.integer("mhera:gain", 0) >= gain
                            && genome.integer("mhera:resistance", 0) >= resistance
                            && (form == 0 || branch == form)
                            && (!stableOnly || CropLineage.stable(speciesId, genome));
            if ((form != 0 || flavor != 0) && matches) return Lane.SELECTED;
            if (branch > 0 && CropLineage.progress(genome, CropLineage.FORM) == 1
                    || CropLineage.flavor(genome) > 0
                            && CropLineage.progress(genome, CropLineage.FLAVOR) == 1)
                return Lane.NOVEL;
            return matches ? Lane.SELECTED : Lane.RESERVE;
        }
    }

    /** Player-visible state, always derived from the current inputs on the server. */
    public enum Status {
        EMPTY,
        UNAVAILABLE,
        UNSTABLE,
        NO_WATER,
        NO_SLURRY,
        NO_POWER,
        FULL,
        PAUSED,
        SCAN_BLOCKED,
        SORTING,
        PRODUCING
    }

    /** Check every prerequisite before consuming a tick's power or the final fluid charge. */
    public static Status productionStatus(
            String speciesId,
            CropGenome genome,
            int water,
            int slurry,
            boolean power,
            boolean fits) {
        if (!CropLineage.stable(speciesId, genome)) return Status.UNSTABLE;
        if (!fits) return Status.FULL;
        if (water < WATER_MB) return Status.NO_WATER;
        if (slurry < SLURRY_MB) return Status.NO_SLURRY;
        if (!power) return Status.NO_POWER;
        return Status.PRODUCING;
    }
}
