package com.machinera.mhera.crop;

import static org.junit.jupiter.api.Assertions.*;

import com.machinera.mhera.api.crop.*;
import com.machinera.mhera.content.SeedMachineLogic;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class FlavorSelectionTest {
    private static final String GRAPE = "cvera:grape";
    private static final String MOSS = "minecraft:moss_block", HONEY = "minecraft:honey_block";
    private static final CropRandom HIGH = bound -> bound - 1;

    private static CropGenome cross(CropGenome a, CropGenome b, String block) {
        return CropLineage.cross(GRAPE, GRAPE, a, GRAPE, b, HIGH, block);
    }

    private static CropGenome stableBase() {
        var g = CropGenome.EMPTY;
        for (int i = 0; i < 3; i++) g = CropLineage.cross(GRAPE, GRAPE, g, GRAPE, g, HIGH);
        assertTrue(CropLineage.stable(GRAPE, g));
        assertFalse(g.values().containsKey(CropLineage.FLAVOR));
        return g;
    }

    @Test
    void fifthTraitHasItsOwnThreeGenerationsAndSelectedParent() {
        var plain = stableBase();
        var left = plain;
        var right = plain;
        for (int stage = 1; stage <= 3; stage++) {
            left = cross(left, left, stage == 1 ? MOSS : HONEY);
            right = cross(right, right, stage == 1 ? HONEY : MOSS);
            assertEquals(1, CropLineage.flavor(left));
            assertEquals(2, CropLineage.flavor(right));
            assertEquals(3, CropLineage.progress(left, CropLineage.FORM));
            assertEquals(stage, CropLineage.progress(left, CropLineage.FLAVOR));
            assertEquals(stage == 3, CropLineage.stable(GRAPE, left));
            var status = SeedMachineLogic.productionStatus(GRAPE, left, 1000, 400, true, true);
            assertEquals(
                    stage == 3
                            ? SeedMachineLogic.Status.PRODUCING
                            : SeedMachineLogic.Status.UNSTABLE,
                    status);
        }
        var chosen = cross(left, right, HONEY);
        assertEquals(1, CropLineage.flavor(chosen));
        assertEquals(2, CropLineage.flavor(cross(right, left, MOSS)));
        var young = cross(plain, plain, MOSS);
        assertEquals(2, CropLineage.flavor(cross(young, right, MOSS)));
        assertEquals(1, CropLineage.flavor(cross(young, plain, HONEY)));
        assertEquals(
                0,
                CropLineage.flavor(
                        CropLineage.cross(
                                "cvera:dewberry", GRAPE, left, "cvera:hops", right, HIGH, MOSS)));
        var seed = new CropGenomeCodec.Seed(GRAPE, chosen, 4);
        assertEquals(seed, CropGenomeCodec.decode(CropGenomeCodec.encode(seed)));
        var filter = new SeedMachineLogic.Filter(0, 0, 0, 0, true);
        assertEquals(SeedMachineLogic.Lane.SELECTED, filter.classify(GRAPE, 1, GRAPE, left));
        assertEquals(SeedMachineLogic.Lane.RESERVE, filter.classify(GRAPE, 1, GRAPE, right));
        assertEquals(SeedMachineLogic.Lane.NOVEL, filter.classify(GRAPE, 1, GRAPE, young));
    }

    @Test
    void frameNeedsPrimaryForTwoFixedFlavorsEvenWhenFormsAreIdentical() {
        var files = new TreeMap<String, Map<String, Object>>();
        var traits =
                List.of(
                        "mhera:growth",
                        "mhera:gain",
                        "mhera:resistance",
                        "mhera:form",
                        "mhera:flavor",
                        "mhera:growth_steps",
                        "mhera:gain_steps",
                        "mhera:resistance_steps",
                        "mhera:form_steps",
                        "mhera:flavor_steps");
        for (String id : traits)
            files.put(
                    "mhera:traits/" + id.substring(6),
                    Map.of("schema", 1, "type", "mhera:int", "default", 0));
        files.put("mhera:frames/crop_stick", Map.of("schema", 1, "material", "mhera:crop_stick"));
        files.put(
                "cvera:species/grape",
                Map.of("schema", 1, "tier", 1, "stages", 8, "traits", traits));
        var catalog = CropCatalog.load(files, "mhera:standard");
        var base = stableBase();
        var l = base;
        var r = base;
        for (int i = 0; i < 3; i++) {
            l = cross(l, l, MOSS);
            r = cross(r, r, HONEY);
        }
        var left = new PlotSnapshot(GRAPE, "mhera:crop_stick", false, 7, 0, 0, 0, 0, 4, l);
        var right = new PlotSnapshot(GRAPE, "mhera:crop_stick", false, 7, 0, 0, 0, 0, 4, r);
        var empty =
                new PlotSnapshot(
                        null, "mhera:crop_stick", true, 0, 0, 0, 0, 0, 0, CropGenome.EMPTY);
        var env =
                new CropEnvironment(
                        15,
                        7,
                        "minecraft:farmland",
                        MOSS,
                        "minecraft:plains",
                        "minecraft:overworld",
                        false,
                        t -> false,
                        t -> false);
        var ctx =
                new CropContext(
                        catalog, empty, env, (x, y, z) -> x < 0 ? left : x > 0 ? right : null);
        assertEquals("primary", CropRoutes.preview(ctx).status());
        ctx.withSite(
                new CropRoutes.Site() {
                    public CropRoutes.Role role(int x, int z) {
                        return x > 0 ? CropRoutes.Role.PRIMARY : CropRoutes.Role.PRODUCTION;
                    }
                });
        var preview = CropRoutes.preview(ctx);
        assertEquals("selection", preview.status());
        assertEquals(
                2,
                CropLineage.flavor(
                        CropEngine.defaultInheritance(ctx, preview.parents(), GRAPE, HIGH)));
        assertEquals(
                1,
                CropLineage.flavor(
                        CropEngine.defaultInheritance(
                                ctx,
                                List.of(
                                        new PlotSnapshot(
                                                GRAPE,
                                                "mhera:crop_stick",
                                                false,
                                                7,
                                                0,
                                                0,
                                                0,
                                                0,
                                                4,
                                                base),
                                        new PlotSnapshot(
                                                GRAPE,
                                                "mhera:crop_stick",
                                                false,
                                                7,
                                                0,
                                                0,
                                                0,
                                                0,
                                                4,
                                                base)),
                                GRAPE,
                                HIGH)));
    }
}
