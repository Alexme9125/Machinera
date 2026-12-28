package orchardprobe;

import com.machinera.mhera.api.crop.CropGenome;
import com.machinera.mhera.api.crop.PlotSnapshot;
import com.machinera.mhera.api.crop.minecraft.CropAccess;
import com.machinera.mhera.api.crop.minecraft.CropFrameAccess;
import com.machinera.mhera.api.crop.minecraft.CropSeedAccess;
import com.machinera.mhera.industrial.WorkshopPlatform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Runs against actual previous and current jars. Never compile against a new game API here. */
final class BreedingProbe {
    private static final BlockPos ORIGIN = new BlockPos(3, 115, 3);
    private static final String CANE = "mhera:diareed";
    private static final String FRAME = "mhera:crop_stick";
    private static final CropGenome LEGACY =
            new CropGenome(
                    Map.of("mhera:growth", "31", "mhera:gain", "30", "mhera:resistance", "17"));
    private static final RandomSource RANDOM = RandomSource.create(9125);

    private BreedingProbe() {}

    static void run(ServerLevel level, String phase) throws IOException {
        level.getChunkAt(ORIGIN);
        var report = new ArrayList<String>();
        boolean kitchen = Boolean.getBoolean("mhera.breeding.dual");
        BlockPos vine = ORIGIN.south(3);
        var age = net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_7;
        switch (phase) {
            case "breedingOld" -> {
                require(
                        !CropSeedAccess.catalog().species(CANE).traits().contains("mhera:form"),
                        "old artifact");
                for (int i = 0; i < 4; i++) {
                    BlockPos pos = ORIGIN.east(i);
                    place(level, pos, Blocks.DIAMOND_BLOCK, false);
                    plant(level, pos, CANE, LEGACY);
                    grow(level, pos, i == 1 ? 2 : 3);
                    if (i == 2) take(level, pos, 16);
                    if (i == 3)
                        level.setBlockAndUpdate(pos.below(2), Blocks.DIRT.defaultBlockState());
                    report.add("old " + pos + " " + plot(level, pos));
                }
                require(harvestCount(level, ORIGIN) == 16, "old production");
                for (int i : new int[] {7, 10}) {
                    var pos = ORIGIN.east(i);
                    place(level, pos, Blocks.DIAMOND_BLOCK, false);
                    plant(level, pos, CANE, LEGACY);
                    grow(level, pos, 3);
                }
                if (kitchen) {
                    level.setBlockAndUpdate(vine.below(), Blocks.FARMLAND.defaultBlockState());
                    level.setBlockAndUpdate(vine.west(), Blocks.OAK_FENCE.defaultBlockState());
                    level.setBlockAndUpdate(
                            vine, block("cvera:grape_seeds").defaultBlockState().setValue(age, 7));
                    require(level.getBlockState(vine).getValue(age) == 7, "old grape");
                    report.add("old grape at " + vine);
                }
            }
            case "breedingFirst" -> {
                require(
                        CropSeedAccess.catalog().species(CANE).traits().contains("mhera:form"),
                        "new artifact");
                for (int i = 0; i < 4; i++) {
                    var p = plot(level, ORIGIN.east(i));
                    require(
                            p.genome().equals(LEGACY) && p.scan() == 3,
                            "preserved old traits " + p);
                    require(p.age() == (i == 1 ? 2 : i == 2 ? 0 : 3), "preserved age " + p);
                    report.add("before " + ORIGIN.east(i) + " " + p);
                }
                // An abandoned reservation and a rival harvester must not consume two batches.
                var rival = CropAccess.planHarvest(level, ORIGIN).orElseThrow();
                require(harvestCount(level, ORIGIN) == 16, "preview changed plot");
                take(level, ORIGIN, 16);
                require(!rival.commit(), "stale charge");
                place(level, ORIGIN.east(4), Blocks.DIAMOND_BLOCK, false);
                plant(level, ORIGIN.east(4), CANE, LEGACY);
                for (int i : new int[] {0, 1, 2, 4}) {
                    var pos = ORIGIN.east(i);
                    var before = plot(level, pos);
                    for (int n = 0; n < 80; n++) tick(level, pos);
                    require(
                            before.age() == plot(level, pos).age()
                                    && CropAccess.planHarvest(level, pos).isEmpty(),
                            "no dry crystal " + i);
                }
                require(harvestCount(level, ORIGIN.east(3)) == 16, "delayed claim");
                report.add("first harvest 16, stale rejected, dry pause 4 plants");
                for (int i : new int[] {7, 10}) {
                    var pos = ORIGIN.east(i);
                    if (i == 10) {
                        level.destroyBlock(pos.below(), true);
                        var state = level.getBlockState(pos);
                        if (!state.isAir()) state.tick(level, pos, RANDOM);
                    } else level.destroyBlock(pos, true);
                    var drops =
                            level.getEntitiesOfClass(
                                    net.minecraft.world.entity.item.ItemEntity.class,
                                    new net.minecraft.world.phys.AABB(pos).inflate(0.9));
                    int diamonds =
                            drops.stream()
                                    .map(e -> e.getItem())
                                    .filter(it -> it.is(Items.DIAMOND))
                                    .mapToInt(ItemStack::getCount)
                                    .sum();
                    int seeds =
                            drops.stream()
                                    .map(e -> e.getItem())
                                    .filter(it -> CropSeedAccess.read(it).isPresent())
                                    .mapToInt(ItemStack::getCount)
                                    .sum();
                    require(
                            diamonds == 16 && seeds == 1 && level.getBlockState(pos).isAir(),
                            "break "
                                    + i
                                    + " = "
                                    + diamonds
                                    + " diamonds and "
                                    + seeds
                                    + " bags, actual "
                                    + drops.stream().map(e -> e.getItem().toString()).toList());
                    report.add(
                            (i == 10 ? "soil removed" : "frame removed")
                                    + " 16 diamonds and 1 bag");
                }
                level.setChunkForced(0, 0, false);
                if (kitchen) {
                    var plan =
                            com.machinera.mhera.api.crop.minecraft.FieldAccess.planHarvest(
                                            level, vine)
                                    .orElseThrow();
                    var grape = WorkshopPlatform.itemStack("cvera:grape", 1).getItem();
                    require(
                            plan.outputs().stream().anyMatch(s -> s.is(grape))
                                    && plan.commit()
                                    && !plan.commit()
                                    && level.getBlockState(vine).getValue(age) == 4,
                            "grape regrowth");
                    report.add("old grape harvested once, original vine at age 4");
                }
            }
            case "breedingSecond" -> {
                take(level, ORIGIN.east(3), 16);
                for (int i : new int[] {0, 1, 2, 4}) {
                    var pos = ORIGIN.east(i);
                    supply(level, pos);
                    int steps = grow(level, pos, 3);
                    take(level, pos, 1);
                    report.add(
                            "new "
                                    + pos
                                    + " 1 diamond in "
                                    + steps
                                    + " random ticks "
                                    + plot(level, pos));
                }
                branches(level, report);
                if (kitchen) kitchenPlots(level, report);
                sensors(level, report);
                benchmark(level, report);
            }
            default -> throw new AssertionError(phase);
        }
        require(level.getServer().saveEverything(false, true, true), "save");
        Files.write(Path.of(phase + ".tsv"), report);
        Files.writeString(Path.of(phase + ".passed"), Long.toString(ProcessHandle.current().pid()));
    }

    private static void kitchenPlots(ServerLevel level, List<String> report) {
        var catalog = CropSeedAccess.catalog();
        var pos = ORIGIN.south(9);
        var list =
                catalog.species().values().stream()
                        .filter(s -> s.id().startsWith("cvera:"))
                        .toList();
        require(list.size() == 13, "kitchen species count " + list.size());
        for (var def : list) {
            String id = def.id();
            level.removeBlock(pos, false);
            place(level, pos, Blocks.DIRT, false);
            plant(level, pos, id, catalog.defaultGenome(id));
            int steps = grow(level, pos, def.maxAge());
            var harvest = CropAccess.planHarvest(level, pos).orElseThrow();
            var out = harvest.outputs();
            require(
                    !out.isEmpty() && harvest.commit() && !harvest.commit(),
                    "trellis harvest " + id);
            report.add(
                    String.join(
                            "	", id, "kitchen trellis", Integer.toString(steps), out.toString()));
        }
    }

    private static void sensors(ServerLevel level, List<String> report) {
        var pos = new BlockPos(8, 118, 8);
        var dry = pos.north().below();
        var moisture =
                net.minecraft.world.level.block.state.properties.BlockStateProperties.MOISTURE;
        var signal = net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;
        for (String id : List.of("mhera:drought_flower", "mhera:field_bell", "mhera:red_wheat")) {
            level.removeBlock(pos, false);
            level.removeBlock(pos.east(), false);
            place(level, pos, Blocks.DIRT, false);
            level.setBlockAndUpdate(
                    pos.below(), Blocks.FARMLAND.defaultBlockState().setValue(moisture, 7));
            plant(level, pos, id, new CropGenome(Map.of("mhera:form", "2")));
            grow(level, pos, CropSeedAccess.catalog().species(id).maxAge());
            if (id.endsWith("flower")) {
                require(!level.getBlockState(pos).getValue(signal), "wet sensor");
                level.setBlockAndUpdate(dry, Blocks.FARMLAND.defaultBlockState());
            } else if (id.endsWith("bell")) {
                require(!level.getBlockState(pos).getValue(signal), "idle bell");
                place(level, pos.east(), Blocks.DIRT, false);
                plant(
                        level,
                        pos.east(),
                        "mhera:weed",
                        CropSeedAccess.catalog().defaultGenome("mhera:weed"));
            }
            level.getBlockState(pos).tick(level, pos, RANDOM);
            require(level.getBlockState(pos).getValue(signal), "missing signal " + id);
            if (id.endsWith("flower"))
                level.setBlockAndUpdate(
                        dry, Blocks.FARMLAND.defaultBlockState().setValue(moisture, 7));
            else if (id.endsWith("bell")) {
                require(
                        level.getBlockState(pos)
                                        .getValue(
                                                net.minecraft.world.level.block.state.properties
                                                        .BlockStateProperties.AGE_7)
                                == 2,
                        "wrong lean");
                level.removeBlock(pos.east(), false);
            } else
                require(
                        CropAccess.planHarvest(level, pos).orElseThrow().commit(),
                        "signal harvest");
            level.getBlockState(pos).tick(level, pos, RANDOM);
            require(!level.getBlockState(pos).getValue(signal), "stuck signal " + id);
            report.add("signal " + id + " on and reset");
        }
    }

    private static void benchmark(ServerLevel level, List<String> report) {
        // Measure only the crop callbacks, not whole-server tick time.
        var origin = new BlockPos(1, 130, 1);
        var positions = new ArrayList<BlockPos>();
        for (int i = 0; i < 243; i++) {
            var pos = origin.offset(i % 9, 0, i / 9);
            level.getChunkAt(pos);
            place(level, pos, Blocks.DIRT, false);
            var id = "mhera:wheat";
            plant(level, pos, id, CropSeedAccess.catalog().defaultGenome(id));
            positions.add(pos);
        }
        for (int size : new int[] {1, 81, 243}) {
            long[] samples = new long[100];
            for (int i = -25; i < samples.length; i++) {
                long start = System.nanoTime();
                for (int k = 0; k < size; k++) tick(level, positions.get(k));
                if (i >= 0) samples[i] = System.nanoTime() - start;
                for (int k = 0; k < size; k++)
                    CropAccess.planHarvest(level, positions.get(k))
                            .ifPresent(CropAccess.Plan::commit);
            }
            java.util.Arrays.sort(samples);
            report.add(
                    "random tick callbacks "
                            + size
                            + " median_ns="
                            + samples[49]
                            + " p95_ns="
                            + samples[94]);
        }
    }

    private static void branches(ServerLevel level, List<String> report) {
        var catalog = CropSeedAccess.catalog();
        var center = ORIGIN.offset(5, 0, 6);
        level.setRainLevel(0);
        int tested = 0;
        for (var crop : catalog.species().values()) {
            if (!(crop.data().get("cross") instanceof Map<?, ?> cross)) continue;
            var ids = (List<?>) cross.get("parents");
            String condition = cross.get("condition").toString();
            for (BlockPos pos : List.of(center, center.west(), center.east())) {
                level.removeBlock(pos, false);
                level.removeBlock(pos.above(2), false);
            }
            for (int i = 0; i < 2; i++) {
                String id = ids.get(i).toString();
                var pos = i == 0 ? center.west() : center.east();
                var def = catalog.species(id);
                var support =
                        def.data().get("growth") instanceof Map<?, ?> g
                                        && g.get("support") instanceof String s
                                ? block(s)
                                : Blocks.DIRT;
                place(level, pos, support, false);
                plant(level, pos, id, catalog.defaultGenome(id));
                // The fixture is in open daylight. Start shade-only mushroom parents at full age.
                if (id.endsWith("_mushroom"))
                    level.setBlockAndUpdate(
                            pos,
                            level.getBlockState(pos)
                                    .setValue(
                                            net.minecraft.world.level.block.state.properties
                                                    .BlockStateProperties.AGE_7,
                                            def.maxAge()));
                else grow(level, pos, def.maxAge());
            }
            place(level, center, Blocks.STONE, true);
            if (!condition.equals("mhera:daylight")) {
                if (condition.equals("mhera:leaves"))
                    level.setBlockAndUpdate(center.above(2), Blocks.GLASS.defaultBlockState());
                tick(level, center);
                require(plot(level, center).speciesId() == null, "wrong branch " + crop.id());
            }
            if (condition.equals("mhera:leaves"))
                level.setBlockAndUpdate(center.above(2), Blocks.OAK_LEAVES.defaultBlockState());
            else if (!condition.equals("mhera:daylight"))
                level.setBlockAndUpdate(center.below(2), block(condition).defaultBlockState());
            if (crop.id().equals("mhera:blazereed")) {
                tick(level, center);
                require(plot(level, center).speciesId() == null, "free blaze");
                var powder = new ItemStack(Items.BLAZE_POWDER);
                require(
                        CropAccess.planCare(level, center, powder).orElseThrow().commit()
                                && powder.isEmpty(),
                        "blaze dose");
            }
            tick(level, center);
            var p = plot(level, center);
            require(
                    crop.id().equals(p.speciesId()),
                    "expected " + crop.id() + " at " + condition + " got " + p);
            level.removeBlock(center.above(2), false);
            if (crop.id().equals(CANE)) supply(level, center);
            int ticks = grow(level, center, crop.maxAge());
            if (crop.id().equals("mhera:tearstalks") && p.genome().integer("mhera:form", 0) == 2) {
                require(CropAccess.planHarvest(level, center).isEmpty(), "tears must accumulate");
                for (int i = 0; i < 24; i++) tick(level, center);
            }
            var harvest = CropAccess.planHarvest(level, center).orElseThrow();
            var out = harvest.outputs();
            require(!out.isEmpty() && harvest.commit() && !harvest.commit(), "yield " + crop.id());
            report.add(
                    String.join(
                            "\t",
                            crop.id(),
                            ids.toString(),
                            condition,
                            p.genome().toString(),
                            Integer.toString(ticks),
                            out.toString()));
            tested++;
        }
        require(tested == 33, "route count " + tested);
    }

    private static Block block(String id) {
        var block = Block.byItem(WorkshopPlatform.itemStack(id, 1).getItem());
        require(block != Blocks.AIR, "substrate " + id);
        return block;
    }

    private static void place(ServerLevel level, BlockPos pos, Block substrate, boolean crossed) {
        level.setBlockAndUpdate(pos.below(2), substrate.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
        require(CropFrameAccess.place(level, pos, FRAME, crossed), "frame " + pos);
    }

    private static void plant(ServerLevel level, BlockPos pos, String id, CropGenome genome) {
        var bag = CropSeedAccess.create(new CropSeedAccess.Seed(id, genome, 3));
        require(
                CropAccess.planPlant(level, pos, bag).orElseThrow().commit() && bag.isEmpty(),
                "plant " + id);
    }

    private static void supply(ServerLevel level, BlockPos pos) {
        for (var stack :
                List.of(
                        new ItemStack(Items.WATER_BUCKET),
                        WorkshopPlatform.itemStack("mhera:fertilizer", 1))) {
            require(CropAccess.planCare(level, pos, stack).orElseThrow().commit(), "care");
        }
    }

    private static int grow(ServerLevel level, BlockPos pos, int max) {
        int i = 0;
        for (; i < 800 && plot(level, pos).age() < max; i++) {
            if (CANE.equals(plot(level, pos).speciesId())
                    && i > 0
                    && i % 95 == 0
                    && plot(level, pos).nutrients() < 20) supply(level, pos);
            tick(level, pos);
        }
        require(plot(level, pos).age() == max, "growth " + plot(level, pos));
        return i;
    }

    private static int harvestCount(ServerLevel level, BlockPos pos) {
        var stack = CropAccess.planHarvest(level, pos).orElseThrow().outputs().get(0);
        require(stack.is(Items.DIAMOND), "natural diamond");
        return stack.getCount();
    }

    private static void take(ServerLevel level, BlockPos pos, int amount) {
        require(harvestCount(level, pos) == amount, "harvest " + pos);
        var plan = CropAccess.planHarvest(level, pos).orElseThrow();
        require(
                plan.commit() && !plan.commit() && CropAccess.planHarvest(level, pos).isEmpty(),
                "single harvest");
    }

    private static PlotSnapshot plot(ServerLevel level, BlockPos pos) {
        return CropAccess.inspect(level, pos).orElseThrow();
    }

    private static void tick(ServerLevel level, BlockPos pos) {
        level.getBlockState(pos).randomTick(level, pos, RANDOM);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
