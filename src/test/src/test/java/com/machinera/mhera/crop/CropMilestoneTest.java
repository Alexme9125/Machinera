package com.machinera.mhera.crop;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.machinera.mhera.api.crop.CropGenome;
import com.machinera.mhera.api.crop.CropLineage;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;

/** Check the actions against the actual criteria shipped for each loader. */
final class CropMilestoneTest {
    private static final String WHEAT = "mhera:wheat";
    private static final String GEM = "mhera:diareed";
    private static final String TEARS = "mhera:tearstalks";
    private static final String GRAPE = "cvera:grape";

    @Test
    void discoveryCriteriaTrackIndividualCrossesAndMetalParents() throws Exception {
        for (String target : System.getProperty("mhera.targets").split(",")) {
            try (var jar = new JarFile(System.getProperty("mhera.target." + target + ".jar"))) {
                var earned = new HashSet<CropMilestone>();
                for (var entry :
                        jar.stream()
                                .filter(
                                        e ->
                                                e.getName()
                                                                .startsWith(
                                                                        "data/mhera/mhera_crops/species/")
                                                        && e.getName().endsWith(".json"))
                                .toList()) {
                    try (var reader =
                            new InputStreamReader(
                                    jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                        var crop = JsonParser.parseReader(reader).getAsJsonObject();
                        if (!crop.has("cross")) continue;
                        var route = crop.getAsJsonObject("cross");
                        var parents = route.getAsJsonArray("parents");
                        String a = parents.get(0).getAsString(), b = parents.get(1).getAsString();
                        String condition = route.get("condition").getAsString();
                        String path = entry.getName();
                        String child =
                                "mhera:"
                                        + path.substring(
                                                path.lastIndexOf('/') + 1, path.length() - 5);
                        var awards =
                                CropMilestone.offspring(a, b, condition, child, CropGenome.EMPTY);
                        assertTrue(awards.contains(new CropMilestone("first_hybrid", "done")));
                        assertEquals(
                                awards,
                                CropMilestone.offspring(b, a, condition, child, CropGenome.EMPTY));
                        assertTrue(earned.addAll(awards));
                        assertFalse(earned.addAll(awards));
                    }
                }
                assertEquals(33, earned.stream().filter(a -> a.node().equals("catalogue")).count());
                assertEquals(
                        5, earned.stream().filter(a -> a.node().equals("five_metals")).count());
                earned.add(CropMilestone.CROSSING);
                earned.addAll(CropMilestone.saved(WHEAT, false));
                earned.addAll(CropMilestone.scanned(WHEAT, 4, 4));
                var stable = selected(3);
                earned.addAll(
                        CropMilestone.offspring(WHEAT, WHEAT, "mhera:selection", WHEAT, stable));
                earned.addAll(CropMilestone.multiplied(WHEAT, stable));
                earned.addAll(
                        CropMilestone.picked(GEM, 1, false, 0, "mhera:small_diamond_dust", 1));
                earned.addAll(CropMilestone.picked(GEM, 2, false, 0, "minecraft:diamond", 1));
                earned.addAll(CropMilestone.picked(TEARS, 2, false, 3, "minecraft:ghast_tear", 4));
                assertEquals(packagedCriteria(jar), earned, target);
            }
        }
    }

    private static Set<CropMilestone> packagedCriteria(JarFile jar) throws Exception {
        var names = new HashSet<CropMilestone>();
        for (var entry :
                jar.stream()
                        .filter(
                                e ->
                                        e.getName().contains("/industry/crops/")
                                                && e.getName().endsWith(".json"))
                        .toList()) {
            String path = entry.getName();
            String node = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
            try (var reader =
                    new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                var data = JsonParser.parseReader(reader).getAsJsonObject();
                var requirements = data.getAsJsonArray("requirements");
                for (var group : requirements) {
                    assertEquals(1, group.getAsJsonArray().size());
                    assertTrue(
                            names.add(
                                    new CropMilestone(
                                            node, group.getAsJsonArray().get(0).getAsString())));
                }
            }
        }
        return names;
    }

    private static CropGenome selected(int generations) {
        var genes = CropGenome.EMPTY;
        for (int i = 0; i < generations; i++)
            genes = CropLineage.cross(WHEAT, WHEAT, genes, WHEAT, genes, limit -> limit - 1);
        return genes;
    }

    @Test
    void seedActionsDoNotReplaceBreedingOrAwardPartialWork() {
        assertTrue(CropMilestone.saved(WHEAT, true).isEmpty());
        assertTrue(CropMilestone.scanned(WHEAT, 3, 4).isEmpty());
        assertTrue(CropMilestone.scanned(GRAPE, 4, 4).isEmpty());
        assertTrue(CropMilestone.saved(GRAPE, false).isEmpty());
        assertTrue(CropMilestone.multiplied(GRAPE, selected(3)).isEmpty());
        assertTrue(
                CropMilestone.offspring(
                                GRAPE,
                                "cvera:hops",
                                "cvera:leaves",
                                "cvera:moon_grape",
                                selected(3))
                        .isEmpty());
        for (int generation = 0; generation < 3; generation++) {
            var genes = selected(generation);
            assertTrue(
                    CropMilestone.offspring(WHEAT, WHEAT, "mhera:selection", WHEAT, genes)
                            .isEmpty());
            assertTrue(CropMilestone.multiplied(WHEAT, genes).isEmpty());
        }
        assertEquals(
                List.of(new CropMilestone("stable_line", "done")),
                CropMilestone.offspring(WHEAT, WHEAT, "mhera:selection", WHEAT, selected(3)));
    }

    @Test
    void onlyCorrectRipeHarvestAndFormQualify() {
        assertTrue(CropMilestone.picked(GEM, 2, true, 0, "minecraft:diamond", 1).isEmpty());
        assertTrue(CropMilestone.picked(GEM, 1, false, 0, "minecraft:diamond", 1).isEmpty());
        assertTrue(CropMilestone.picked(GEM, 2, false, 0, "mhera:small_diamond_dust", 1).isEmpty());
        assertTrue(CropMilestone.picked(TEARS, 1, false, 3, "minecraft:ghast_tear", 4).isEmpty());
        assertTrue(CropMilestone.picked(TEARS, 2, false, 2, "minecraft:ghast_tear", 4).isEmpty());
        assertTrue(CropMilestone.picked(TEARS, 2, false, 3, "minecraft:ghast_tear", 3).isEmpty());
        assertTrue(CropMilestone.picked(WHEAT, 2, false, 3, "minecraft:ghast_tear", 4).isEmpty());
    }
}
