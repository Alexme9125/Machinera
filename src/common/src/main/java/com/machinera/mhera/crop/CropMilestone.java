package com.machinera.mhera.crop;

import com.machinera.mhera.api.crop.CropGenome;
import com.machinera.mhera.api.crop.CropLineage;
import java.util.List;
import java.util.Set;

/**
 * Native criteria for confirmed farming actions. The caller supplies the actual offspring or
 * harvest. Inventory scans, automation previews and journal reads are not farming actions.
 */
public record CropMilestone(String node, String criterion) {
    private static final Set<String> METALS =
            Set.of("cyprium", "stagnium", "ferru", "plumbiscus", "aurelia");

    /** Completing the second layer of a standard crossing. */
    public static final CropMilestone CROSSING = single("crossing");

    private static CropMilestone single(String node) {
        return new CropMilestone(node, "done");
    }

    /** A successful cross is credited to the breeder of the empty crossing, not its visitor. */
    public static List<CropMilestone> offspring(
            String first, String second, String condition, String child, CropGenome genes) {
        if (!child.startsWith("mhera:")
                || !first.startsWith("mhera:")
                || !second.startsWith("mhera:")) return List.of();
        if (first.equals(second)) {
            return first.equals(child)
                            && condition.equals("mhera:selection")
                            && CropLineage.stable(child, genes)
                    ? List.of(single("stable_line"))
                    : List.of();
        }
        if (child.equals(first) || child.equals(second) || condition.equals("mhera:selection"))
            return List.of();
        String name = child.substring("mhera:".length());
        var entry = new CropMilestone("catalogue", name);
        if (METALS.contains(name)
                && Set.of(first, second).equals(Set.of("mhera:red_wheat", "mhera:dandelion")))
            return List.of(single("first_hybrid"), entry, new CropMilestone("five_metals", name));
        return List.of(single("first_hybrid"), entry);
    }

    /** Shears must leave the ripe plant on its stick. */
    public static List<CropMilestone> saved(String species, boolean lifted) {
        return !lifted && species.startsWith("mhera:") ? List.of(single("save_seed")) : List.of();
    }

    /** Count only the final paid handheld scan of a Machinera seed bag. */
    public static List<CropMilestone> scanned(String species, int scan, int max) {
        return species.startsWith("mhera:") && scan == max && scan >= 4
                ? List.of(single("analysis"))
                : List.of();
    }

    /** A player took a stable bag from a Seed Producer's output, not from the sample slot. */
    public static List<CropMilestone> multiplied(String species, CropGenome genes) {
        return species.startsWith("mhera:") && CropLineage.stable(species, genes)
                ? List.of(single("multiply"))
                : List.of();
    }

    /** Match pre-pick plant state and delivered output together. Legacy harvests do not count. */
    public static List<CropMilestone> picked(
            String species, int form, boolean legacy, int reserves, String item, int count) {
        if (legacy) return List.of();
        if (species.equals("mhera:diareed") && count == 1) {
            if (form == 1 && item.equals("mhera:small_diamond_dust"))
                return List.of(new CropMilestone("diamond_harvest", "powder"));
            if (form == 2 && item.equals("minecraft:diamond"))
                return List.of(new CropMilestone("diamond_harvest", "crystal"));
        }
        if (species.equals("mhera:tearstalks")
                && form == 2
                && reserves == 3
                && item.equals("minecraft:ghast_tear")
                && count == 4) return List.of(single("full_tears"));
        return List.of();
    }
}
