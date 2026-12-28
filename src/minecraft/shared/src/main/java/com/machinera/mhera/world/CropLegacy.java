package com.machinera.mhera.world;

import java.util.Set;

/** Frozen block identities for old worlds. The data pack owns all crop behavior. */
final class CropLegacy {
    static final String FRAME = "mhera:crop_stick";
    static final String CARRIER = "mhera:crop_carrier";
    static final Set<String> IDS =
            Set.of(
                    "mhera:acacia_sapling",
                    "mhera:aurelia",
                    "mhera:beetroots",
                    "mhera:birch_sapling",
                    "mhera:blackthorn",
                    "mhera:blazereed",
                    "mhera:bobs_yer_uncle_ranks_berries",
                    "mhera:brown_mushroom",
                    "mhera:carrots",
                    "mhera:cocoa",
                    "mhera:corium",
                    "mhera:corpse_plant",
                    "mhera:creeper_weed",
                    "mhera:cyazint",
                    "mhera:cyprium",
                    "mhera:dandelion",
                    "mhera:dark_oak_sapling",
                    "mhera:diareed",
                    "mhera:eating_plant",
                    "mhera:egg_plant",
                    "mhera:ender_blossom",
                    "mhera:ferru",
                    "mhera:flax",
                    "mhera:jungle_sapling",
                    "mhera:meat_rose",
                    "mhera:melon",
                    "mhera:milk_wart",
                    "mhera:nether_wart",
                    "mhera:oak_sapling",
                    "mhera:oil_berries",
                    "mhera:plumbiscus",
                    "mhera:poppy",
                    "mhera:potato",
                    "mhera:pumpkin",
                    "mhera:red_mushroom",
                    "mhera:red_wheat",
                    "mhera:reed",
                    "mhera:shining",
                    "mhera:slime_plant",
                    "mhera:spidernip",
                    "mhera:spruce_sapling",
                    "mhera:stagnium",
                    "mhera:sticky_reed",
                    "mhera:tearstalks",
                    "mhera:terra_wart",
                    "mhera:tulip",
                    "mhera:venomilia",
                    "mhera:weed",
                    "mhera:wheat",
                    "mhera:withereed");

    // Frozen 4.1.0 ages. Reloadable data must not create additional migration entitlements.
    static boolean wasMature(String id, int age) {
        if (!IDS.contains(id) || id.equals("mhera:weed")) return false;
        int max =
                switch (id) {
                    case "mhera:wheat" -> 7;
                    case "mhera:red_wheat" -> 6;
                    case "mhera:eating_plant", "mhera:venomilia" -> 5;
                    case "mhera:brown_mushroom",
                            "mhera:egg_plant",
                            "mhera:milk_wart",
                            "mhera:nether_wart",
                            "mhera:oil_berries",
                            "mhera:red_mushroom",
                            "mhera:reed",
                            "mhera:terra_wart" ->
                            2;
                    default -> id.endsWith("_sapling") ? 4 : 3;
                };
        return age == max;
    }

    private CropLegacy() {}
}
