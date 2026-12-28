package com.machinera.mhera.crop;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.machinera.mhera.api.crop.*;
import com.machinera.mhera.content.ProcessingMachine;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.JarFile;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/** Read the real definitions from each distributable, without a game or loader test dependency. */
final class BreedingRosterTest {
    private static final String GEM = "mhera:diareed";
    private static final String FRAME = "mhera:crop_stick";
    private static final String FORM = CropLineage.FORM;
    private static final CropRandom MIN = bound -> 0, MAX = bound -> bound - 1;
    private static final String PREFIX = "data/mhera/mhera_crops/";
    private static final String[] ROSTER = {
        "wheat reed dirt sticky_reed",
        "wheat reed clay flax",
        "dandelion poppy mhera:daylight cyazint",
        "dandelion poppy mhera:leaves venomilia",
        "wheat beetroots redstone_block red_wheat",
        "wheat beetroots glowstone shining",
        "nether_wart red_mushroom dirt terra_wart",
        "nether_wart red_mushroom snow_block milk_wart",
        "melon cocoa dark_oak_log blackthorn",
        "melon cocoa sandstone oil_berries",
        "melon cocoa emerald_block bobs_yer_uncle_ranks_berries",
        "pumpkin brown_mushroom hay_block egg_plant",
        "pumpkin brown_mushroom soul_sand corpse_plant",
        "pumpkin brown_mushroom red_wool meat_rose",
        "flax venomilia brown_wool corium",
        "flax venomilia cobweb spidernip",
        "flax venomilia bone_block eating_plant",
        "reed brown_mushroom moss_block slime_plant",
        "reed brown_mushroom sand creeper_weed",
        "red_wheat dandelion copper_block cyprium",
        "red_wheat dandelion mhera:tin_block stagnium",
        "red_wheat dandelion mhera:lead_block plumbiscus",
        "red_wheat dandelion iron_block ferru",
        "red_wheat dandelion gold_block aurelia",
        "sticky_reed nether_wart magma_block blazereed",
        "sticky_reed nether_wart soul_soil withereed",
        "terra_wart shining end_stone ender_blossom",
        "terra_wart shining crying_obsidian tearstalks",
        "blazereed aurelia diamond_block diareed",
        "sticky_reed flax clay resin_grass",
        "sticky_reed flax gravel filter_cotton",
        "red_wheat cyazint sponge drought_flower",
        "red_wheat cyazint moss_block field_bell"
    };

    private static CropCatalog catalog(String target) throws Exception {
        var files = new TreeMap<String, Map<String, Object>>();
        var gson = new Gson();
        try (var jar = new JarFile(System.getProperty("mhera.target." + target + ".jar"))) {
            for (var e :
                    jar.stream()
                            .filter(
                                    e ->
                                            e.getName().startsWith(PREFIX)
                                                    && e.getName().endsWith(".json"))
                            .toList()) {
                try (var reader =
                        new InputStreamReader(jar.getInputStream(e), StandardCharsets.UTF_8)) {
                    String key = e.getName().substring(PREFIX.length(), e.getName().length() - 5);
                    files.put(
                            "mhera:" + key,
                            gson.fromJson(reader, new TypeToken<Map<String, Object>>() {}));
                }
            }
        }
        var catalog = CropCatalog.load(files, "mhera:standard");
        assertTrue(catalog.unresolved().isEmpty(), catalog.unresolved().toString());
        return catalog;
    }

    private static PlotSnapshot plot(String id, CropGenome g, int age, int water, int food) {
        return new PlotSnapshot(id, FRAME, id == null, age, 0, water, food, 0, 4, g);
    }

    private static PlotSnapshot parent(CropCatalog c, String id) {
        return plot(id, c.defaultGenome(id), c.species(id).maxAge(), 0, 0);
    }

    private static CropContext ctx(
            CropCatalog c, PlotSnapshot p, String condition, PlotSnapshot... parents) {
        var env =
                new CropEnvironment(
                        15,
                        7,
                        "minecraft:farmland",
                        condition,
                        "minecraft:plains",
                        "minecraft:overworld",
                        false,
                        t -> false,
                        t -> false);
        return new CropContext(
                        c,
                        p,
                        env,
                        (x, y, z) -> {
                            int i = x < 0 ? 0 : x > 0 ? 1 : z < 0 ? 2 : 3;
                            return i < parents.length ? parents[i] : null;
                        })
                .withSite(
                        new CropRoutes.Site() {
                            @Override
                            public boolean daylight() {
                                return condition.equals("mhera:daylight");
                            }

                            @Override
                            public boolean leaves() {
                                return condition.equals("mhera:leaves");
                            }

                            @Override
                            public boolean primed() {
                                return condition.equals("minecraft:magma_block");
                            }
                        });
    }

    @TestFactory
    List<DynamicTest> allBranches() throws Exception {
        var tests = new ArrayList<DynamicTest>();
        for (String target : System.getProperty("mhera.targets").split(",")) {
            var c = catalog(target);
            assertEquals(54, c.species().size());
            var acquired = new HashSet<String>();
            c.species().values().stream()
                    .filter(s -> s.seeds().stream().anyMatch(seed -> seed.startsWith("minecraft:")))
                    .forEach(s -> acquired.add(s.id()));
            assertEquals(20, acquired.size());
            for (String row : ROSTER) {
                var fields = row.split(" ");
                String left = "mhera:" + fields[0],
                        right = "mhera:" + fields[1],
                        condition = fields[2].contains(":") ? fields[2] : "minecraft:" + fields[2],
                        result = "mhera:" + fields[3];
                assertTrue(acquired.contains(left) && acquired.contains(right), row);
                assertTrue(acquired.add(result), row);
                tests.add(
                        DynamicTest.dynamicTest(
                                target + " " + row,
                                () -> {
                                    var a = parent(c, left);
                                    var b = parent(c, right);
                                    var empty = plot(null, CropGenome.EMPTY, 0, 0, 0);
                                    var breeding = ctx(c, empty, condition, a, b);
                                    for (int i = 0; i < 40; i++) {
                                        var random = new Random(i);
                                        var child =
                                                CropEngine.breed(
                                                        i % 2 == 0
                                                                ? breeding
                                                                : ctx(c, empty, condition, b, a),
                                                        random::nextInt);
                                        assertEquals(result, child.speciesId());
                                        var ripe =
                                                plot(
                                                        result,
                                                        child.genome(),
                                                        c.species(result).maxAge(),
                                                        1,
                                                        1);
                                        assertFalse(
                                                CropEngine.harvest(
                                                                ctx(c, ripe, condition), false, MIN)
                                                        .outputs()
                                                        .isEmpty());
                                    }
                                    for (var invalid :
                                            List.of(
                                                    ctx(c, empty, condition, a),
                                                    ctx(c, empty, condition, a, b, b),
                                                    ctx(
                                                            c,
                                                            empty,
                                                            condition,
                                                            plot(left, a.genome(), 0, 0, 0),
                                                            b),
                                                    ctx(c, empty, "minecraft:air", a, b))) {
                                        assertFalse(CropEngine.breed(invalid, MIN).produced(), row);
                                    }
                                    if (result.equals("mhera:blazereed")) {
                                        breeding.withSite(new CropRoutes.Site() {});
                                        assertEquals(
                                                "powder", CropRoutes.preview(breeding).status());
                                        assertFalse(CropEngine.breed(breeding, MAX).produced());
                                    }
                                }));
            }
            assertEquals(53, acquired.size());
            tests.add(
                    DynamicTest.dynamicTest(
                            target + " farm inputs and cycle costs", () -> inputs(c)));
            tests.add(DynamicTest.dynamicTest(target + " production traits", () -> production(c)));
            tests.add(
                    DynamicTest.dynamicTest(
                            target + " selection with four neighbors", () -> roles(c)));
            tests.add(DynamicTest.dynamicTest(target + " diamond production", () -> diamonds(c)));
            tests.add(
                    DynamicTest.dynamicTest(target + " directed inheritance", () -> selection(c)));
        }
        return tests;
    }

    private static CropGenome branch(int form, int step) {
        return new CropGenome(
                Map.of(FORM, "" + form, FORM + "_steps", "" + step, "mhera:gain", "30"));
    }

    private static void selection(CropCatalog c) {
        var empty = plot(null, CropGenome.EMPTY, 0, 0, 0);
        for (int a = 0; a <= 3; a++)
            for (int b = 0; b <= 3; b++) {
                var powder = plot(GEM, branch(1, a), 3, 1, 1);
                var crystal = plot(GEM, branch(2, b), 3, 1, 1);
                var field = ctx(c, empty, "minecraft:diamond_block", powder, crystal);
                if (a == 3 && b == 3) {
                    assertEquals("primary", CropRoutes.preview(field).status());
                    assertFalse(CropEngine.breed(field, MAX).produced());
                }
                for (int pos : new int[] {-1, 1}) {
                    field.withSite(
                            new CropRoutes.Site() {
                                @Override
                                public CropRoutes.Role role(int x, int z) {
                                    return x == pos
                                            ? CropRoutes.Role.PRIMARY
                                            : CropRoutes.Role.PRODUCTION;
                                }
                            });
                    var forms = new TreeSet<Integer>();
                    for (var rand : List.of(MIN, MAX)) {
                        var child = CropEngine.breed(field, rand);
                        assertEquals(GEM, child.speciesId());
                        forms.add(CropLineage.form(GEM, child.genome()));
                    }
                    assertEquals(
                            a == 3 && b == 3
                                    ? Set.of(pos < 0 ? 1 : 2)
                                    : a == 3 ? Set.of(1) : b == 3 ? Set.of(2) : Set.of(1, 2),
                            forms);
                }
            }
        var g = branch(1, 0);
        for (int i = 1; i <= 3; i++) {
            g = CropLineage.cross(GEM, GEM, g, GEM, g, MAX);
            assertEquals(i, CropLineage.progress(g, FORM));
            assertEquals(i == 3, CropLineage.stable(GEM, g));
        }
        var mixed = CropLineage.cross(GEM, GEM, g, GEM, CropGenome.EMPTY, MIN);
        assertTrue(CropLineage.stable(GEM, mixed));
        assertEquals(31, mixed.integer("mhera:gain", 0));
        assertEquals(1, CropLineage.form(GEM, mixed));
        var partial = CropLineage.cross(GEM, GEM, branch(2, 2), GEM, branch(2, 2), MAX);
        assertEquals(3, CropLineage.progress(partial, FORM));
        assertEquals(1, CropLineage.progress(partial, "mhera:growth"));
        assertFalse(CropLineage.stable(GEM, partial));
    }

    private static void roles(CropCatalog c) {
        var a = parent(c, "mhera:wheat");
        var b = parent(c, "mhera:reed");
        var field =
                ctx(
                        c,
                        plot(null, CropGenome.EMPTY, 0, 0, 0),
                        "minecraft:clay",
                        a,
                        b,
                        parent(c, "mhera:dandelion"),
                        parent(c, "mhera:poppy"));
        assertEquals("multiple", CropRoutes.preview(field).status());
        assertFalse(CropEngine.breed(field, MIN).produced());
        assertNull(field.selectedRoute());
        field.withSite(
                new CropRoutes.Site() {
                    @Override
                    public CropRoutes.Role role(int x, int z) {
                        return x == -1
                                ? CropRoutes.Role.SECONDARY
                                : x == 1 ? CropRoutes.Role.PRIMARY : CropRoutes.Role.PRODUCTION;
                    }
                });
        assertEquals("mhera:flax", CropEngine.breed(field, MIN).speciesId());
        assertEquals(List.of(b, a), field.selectedRoute().parents());
        var young = plot("mhera:flax", branch(2, 3), 1, 0, 0);
        assertEquals(0, CropEngine.seedYield(c, young));
        for (int form = 1; form <= 2; form++) {
            var fixed =
                    new CropGenome(
                            Map.of(
                                    FORM,
                                    "" + form,
                                    FORM + "_steps",
                                    "3",
                                    "mhera:gain_steps",
                                    "3",
                                    "mhera:resistance_steps",
                                    "3",
                                    "mhera:growth_steps",
                                    "3"));
            assertEquals(
                    form == 1 ? 2 : 4, CropEngine.seedYield(c, plot("mhera:flax", fixed, 3, 0, 0)));
        }
    }

    private static HarvestResult pick(
            CropCatalog c, String path, int form, int reserves, int height) {
        String id = "mhera:" + path;
        var p = plot(id, new CropGenome(Map.of(FORM, "" + form)), c.species(id).maxAge(), 1, 1);
        var field =
                ctx(c, p, "minecraft:dirt")
                        .withSite(
                                new CropRoutes.Site() {
                                    @Override
                                    public int reserves() {
                                        return reserves;
                                    }

                                    @Override
                                    public int height() {
                                        return height;
                                    }
                                });
        var picked = CropEngine.harvest(field, false, MIN);
        var broken = CropEngine.harvest(field, true, MIN);
        assertEquals(picked.outputs(), broken.outputs(), id);
        assertTrue(broken.dropSeed(), id);
        assertFalse(picked.dropSeed(), id);
        assertTrue(picked.regrowStage() < p.age(), id);
        return picked;
    }

    private static void production(CropCatalog c) {
        for (String row : ROSTER) {
            String path = row.split(" ")[3];
            var first = pick(c, path, 1, 0, 0);
            var second = pick(c, path, 2, 0, 0);
            assertNotEquals(first, second, path);
        }
        assertEquals("minecraft:magenta_dye", pick(c, "cyazint", 2, 0, 0).outputs().get(0).item());
        assertEquals("mhera:potent_pollen", pick(c, "venomilia", 2, 0, 0).outputs().get(0).item());
        assertEquals("minecraft:charcoal", pick(c, "withereed", 2, 0, 0).outputs().get(0).item());
        assertEquals(4, pick(c, "tearstalks", 2, 3, 0).outputs().get(0).count());
        assertEquals(4, pick(c, "corium", 2, 0, 3).outputs().get(0).count());
        assertEquals(2, pick(c, "sticky_reed", 1, 0, 0).regrowStage());
        assertEquals(0, pick(c, "sticky_reed", 2, 0, 0).regrowStage());
        assertEquals(1, pick(c, "egg_plant", 1, 0, 0).regrowStage());
        var dark =
                new CropEnvironment(
                        4,
                        7,
                        "minecraft:farmland",
                        "minecraft:dirt",
                        "",
                        "",
                        false,
                        t -> false,
                        t -> false);
        for (int form = 1; form <= 2; form++) {
            var p = plot("mhera:corpse_plant", branch(form, 1), 0, 0, 0);
            var field = new CropContext(c, p, dark, (x, y, z) -> null);
            assertEquals(form == 2, CropEngine.grow(field, MIN).growthPoints() > 0);
        }
        var blossom = plot("mhera:ender_blossom", branch(1, 1), 2, 0, 0);
        assertEquals(2, CropEngine.grow(ctx(c, blossom, "minecraft:dirt"), MIN).age());
        assertEquals(
                3,
                CropEngine.grow(
                                ctx(c, blossom, "minecraft:dirt", parent(c, "mhera:ender_blossom")),
                                MIN)
                        .age());
    }

    private static void inputs(CropCatalog c) {
        var berries = pick(c, "oil_berries", 1, 0, 0).outputs().get(0);
        var chaff = ProcessingMachine.recipe("macerator", berries.item());
        assertNotNull(chaff);
        assertEquals(4, chaff.inputCount());
        assertEquals("mhera:bio_chaff", chaff.output());
        assertEquals(1, chaff.outputCount());
        var mill = new ProcessingMachine("macerator");
        mill.receive(4800);
        assertFalse(mill.tick(chaff, chaff.inputCount() - 1, 64));
        for (int t = 1; t <= 300; t++) assertEquals(t == 300, mill.tick(chaff, 4, 64));
        var crystal = ProcessingMachine.recipe("compressor", "mhera:energium_dust");
        assertNotNull(crystal);
        assertEquals(9, crystal.inputCount());
        assertEquals("mhera:energy_crystal", crystal.output());
        var press = new ProcessingMachine("compressor");
        press.receive(4800);
        for (int t = 1; t <= 300; t++) assertEquals(t == 300, press.tick(crystal, 9, 64));

        for (int growth : new int[] {1, 16, 31}) {
            var ticks = new int[2];
            for (int form = 1; form <= 2; form++) {
                var genome =
                        new CropGenome(
                                Map.of(
                                        FORM,
                                        "" + form,
                                        "mhera:growth",
                                        "" + growth,
                                        "mhera:gain",
                                        "31"));
                var plant = plot(GEM, genome, 0, 200, 100);
                Random random = new Random(19);
                // Same fully irrigated farmland and continuous matron doses for both forms.
                int minimumPoints = 2 + 7 / 2 + 4 + 4 + growth;
                int requiredPoints = (3 * (12 + 8 * 4) + 6) * (form == 1 ? 3 : 24);
                int latest = (requiredPoints + minimumPoints - 1) / minimumPoints;
                int earliest = (requiredPoints + minimumPoints + 3) / (minimumPoints + 4);
                while (plant.age() < 3) {
                    var grown =
                            CropEngine.grow(
                                    ctx(c, plant, "minecraft:diamond_block"), random::nextInt);
                    plant =
                            new PlotSnapshot(
                                    GEM,
                                    FRAME,
                                    false,
                                    grown.age(),
                                    grown.growthPoints(),
                                    grown.hydration() < 50 ? 200 : grown.hydration(),
                                    grown.nutrients() < 20
                                            ? 100 + grown.nutrients()
                                            : grown.nutrients(),
                                    0,
                                    4,
                                    genome);
                    assertTrue(++ticks[form - 1] <= latest);
                }
                assertTrue(ticks[form - 1] >= earliest);
                var out = CropEngine.harvest(ctx(c, plant, "minecraft:diamond_block"), false, MIN);
                assertEquals(1, out.outputs().get(0).count());
                assertEquals(
                        form == 1 ? "mhera:small_diamond_dust" : "minecraft:diamond",
                        out.outputs().get(0).item());
            }
            assertTrue(ticks[0] * 5 < ticks[1], Arrays.toString(ticks));
        }
    }

    private static void diamonds(CropCatalog c) {
        String diamond = "minecraft:diamond_block";
        var oldBag =
                new CropGenome(
                        Map.of("mhera:gain", "30", "mhera:growth", "31", "mhera:resistance", "9"));
        var context = ctx(c, plot(GEM, oldBag, 3, 0, 0), diamond);
        assertEquals(1, CropEngine.harvest(context, false, MAX).outputs().get(0).count());
        context.withSite(
                new CropRoutes.Site() {
                    @Override
                    public boolean oldHarvest() {
                        return true;
                    }
                });
        for (boolean broken : List.of(true, false)) {
            var result = CropEngine.harvest(context, broken, MAX);
            assertEquals(
                    List.of(new HarvestResult.Output("minecraft:diamond", 16)), result.outputs());
            assertEquals(broken, result.dropSeed());
        }
        for (int form = 1; form <= 2; form++) {
            var g = branch(form, 3);
            var current = plot(GEM, g, 3, 0, 0);
            assertEquals(
                    List.of(
                            new HarvestResult.Output(
                                    form == 1 ? "mhera:small_diamond_dust" : "minecraft:diamond",
                                    1)),
                    CropEngine.harvest(ctx(c, current, diamond), false, MAX).outputs());
            assertEquals(
                    0,
                    CropEngine.grow(ctx(c, plot(GEM, g, 2, 100, 100), "minecraft:dirt"), MAX)
                            .growthPoints());
            if (form == 2) {
                for (int water : new int[] {0, 100})
                    assertEquals(
                            0,
                            CropEngine.grow(
                                            ctx(c, plot(GEM, g, 1, water, 100 - water), diamond),
                                            MAX)
                                    .growthPoints());
            }
        }
    }
}
