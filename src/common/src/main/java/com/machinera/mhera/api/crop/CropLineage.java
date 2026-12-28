package com.machinera.mhera.api.crop;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Independent progress for each inherited trait. A stable trait on a selected parent cannot be lost
 * by a sibling roll. Copies and transplants never pass through this operation.
 */
public final class CropLineage {
    /** Number of selected generations needed to fix a trait. */
    public static final int GENERATIONS = 3;

    /** The mutually exclusive specializations share one locus. */
    public static final String FORM = "mhera:form";

    /** Optional, species-specific flavor. The two directions are independent of specialization. */
    public static final String FLAVOR = "mhera:flavor";

    private static final List<String> BASE =
            List.of("mhera:growth", "mhera:gain", "mhera:resistance");

    private CropLineage() {}

    /** Specialization 1 or 2; zero is an ordinary unselected seed. Old diamond cane bears gems. */
    public static int form(String speciesId, CropGenome genome) {
        return genome.integer(FORM, "mhera:diareed".equals(speciesId) ? 2 : 0);
    }

    /** Returns the selected flavor branch, or zero for an ordinary plant. */
    public static int flavor(CropGenome genome) {
        return genome.integer(FLAVOR, 0);
    }

    /** Progress of a single trait, independent of the identification level. */
    public static int progress(CropGenome genome, String traitId) {
        return Math.max(0, Math.min(GENERATIONS, genome.integer(traitId + "_steps", 0)));
    }

    /** Only fully stabilized lines, including their special trait, can be batch propagated. */
    public static boolean stable(String speciesId, CropGenome genome) {
        int branch = form(speciesId, genome);
        int flavor = flavor(genome);
        return (branch == 1 || branch == 2)
                && progress(genome, FORM) == GENERATIONS
                && (flavor == 0
                        || (flavor == 1 || flavor == 2) && progress(genome, FLAVOR) == GENERATIONS)
                && BASE.stream().allMatch(t -> progress(genome, t) == GENERATIONS);
    }

    /** Offspring values for the standard crop traits, with the selected main parent first. */
    public static CropGenome cross(
            String target,
            String motherId,
            CropGenome mother,
            String fatherId,
            CropGenome father,
            CropRandom random) {
        return cross(
                target,
                motherId,
                mother,
                fatherId,
                father,
                random,
                mother.values().containsKey(FLAVOR) || father.values().containsKey(FLAVOR)
                        ? ""
                        : null);
    }

    /**
     * Selects a line on a specific substrate. Pass null for a species without a flavor trait.
     * Flavor directions only have meaning within the same species. Moss and honey select an initial
     * direction from two plain parents, and never overwrite an existing selection.
     */
    public static CropGenome cross(
            String target,
            String motherId,
            CropGenome mother,
            String fatherId,
            CropGenome father,
            CropRandom random,
            String flavorSubstrate) {
        Map<String, String> out = new TreeMap<>();
        boolean sameA = target.equals(motherId), sameB = target.equals(fatherId);
        for (String trait : BASE) {
            int a = mother.integer(trait, 1), b = father.integer(trait, 1);
            int pa = sameA ? progress(mother, trait) : 0, pb = sameB ? progress(father, trait) : 0;
            int floor = Math.max(pa == GENERATIONS ? a : 0, pb == GENERATIONS ? b : 0);
            int next =
                    Math.max(
                            floor,
                            Math.max(0, Math.min(31, (a + b + 1) / 2 + random.nextInt(3) - 1)));
            int retained = Math.max(next >= a ? pa : 0, next >= b ? pb : 0);
            put(out, trait, next, retained);
        }
        int a = sameA ? form(motherId, mother) : 0, b = sameB ? form(fatherId, father) : 0;
        int pa = a == 0 ? 0 : progress(mother, FORM), pb = b == 0 ? 0 : progress(father, FORM);
        int branch;
        if (pa == GENERATIONS) branch = a;
        else if (pb == GENERATIONS) branch = b;
        else if (a == 0 && b == 0) branch = random.nextInt(2) + 1;
        else if (a == 0 || b == 0)
            branch = random.nextInt(4) == 0 ? 3 - Math.max(a, b) : Math.max(a, b);
        else if (a != b) branch = random.nextBoolean() ? a : b;
        else branch = random.nextInt(12) == 0 ? 3 - a : a;
        put(out, FORM, branch, Math.max(branch == a ? pa : 0, branch == b ? pb : 0));
        if (flavorSubstrate != null && sameA && sameB) {
            int first = flavor(mother), second = flavor(father);
            int left = first == 0 ? 0 : progress(mother, FLAVOR);
            int right = second == 0 ? 0 : progress(father, FLAVOR);
            int selected;
            if (left == GENERATIONS) selected = first;
            else if (right == GENERATIONS) selected = second;
            else if (first == 0 && second == 0) {
                selected =
                        switch (flavorSubstrate) {
                            case "minecraft:moss_block" -> 1;
                            case "minecraft:honey_block" -> 2;
                            default -> random.nextInt(2) + 1;
                        };
            } else if (first == 0 || second == 0 || first == second)
                selected = Math.max(first, second);
            else selected = random.nextBoolean() ? first : second;
            put(
                    out,
                    FLAVOR,
                    selected,
                    Math.max(selected == first ? left : 0, selected == second ? right : 0));
        }
        return new CropGenome(out);
    }

    private static void put(Map<String, String> values, String id, int value, int parentSteps) {
        values.put(id, Integer.toString(value));
        values.put(id + "_steps", Integer.toString(Math.min(GENERATIONS, parentSteps + 1)));
    }
}
