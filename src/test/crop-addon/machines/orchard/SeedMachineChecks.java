package orchard;

import com.machinera.mhera.api.crop.CropGenome;
import com.machinera.mhera.api.crop.minecraft.CropAccess;
import com.machinera.mhera.api.crop.minecraft.CropFrameAccess;
import com.machinera.mhera.api.crop.minecraft.CropSeedAccess;
import com.machinera.mhera.api.crop.minecraft.CropSeedAccess.Seed;
import com.machinera.mhera.api.crop.minecraft.FieldAccess;
import com.machinera.mhera.logistics.FluidContentsProvider;
import com.machinera.mhera.power.WorldPowerPort;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Installed-jar checks for seed bags, FE, output lanes and a cold restart mid-batch. */
public final class SeedMachineChecks {
    private static final BlockPos SORTER = new BlockPos(72, 110, 72);
    private static final BlockPos PRODUCER = SORTER.east(2);
    private static final BlockPos HARVESTER = SORTER.south(2);
    private static final BlockPos DISABLED = SORTER.north(7).west(7);
    private static final BlockPos STICK_HARVESTER = SORTER.above(12);
    private static final BlockPos NURSERY = STICK_HARVESTER.offset(-4, -1, -4);
    private static final BlockPos WASHER = SORTER.below(8);
    private static final int SORT_FE = 64 + 4 * (90 + 120 + 150 + 180);
    private final ServerLevel level;
    private final ServerPlayer player;
    private final BiConsumer<String, Boolean> check;
    private final boolean restart;
    private final AbstractContainerMenu sorter;
    private final AbstractContainerMenu producer;
    private final AbstractContainerMenu harvester;
    private final Consumer<BlockPos> verifyPorts;
    private int previews;
    private int harvested;
    private final Function<String, Item> items;
    private int phase;
    private int ticks;

    /** Install the machines once and reopen their native menus after reloading the same save. */
    public SeedMachineChecks(
            ServerLevel level,
            ServerPlayer player,
            boolean restart,
            Function<String, Block> blocks,
            Function<String, Item> items,
            Consumer<BlockPos> verifyPorts,
            BiConsumer<String, Boolean> check) {
        this.level = level;
        this.player = player;
        this.check = check;
        this.restart = restart;
        this.items = items;
        this.verifyPorts = verifyPorts;
        level.setChunkForced(4, 4, true);
        level.getChunk(4, 4);
        player.setPos(73.5, 111, 73.5);
        if (!restart) {
            level.setBlockAndUpdate(SORTER, blocks.apply("seed_sorter").defaultBlockState());
            level.setBlockAndUpdate(PRODUCER, blocks.apply("seed_producer").defaultBlockState());
            level.setBlockAndUpdate(HARVESTER, blocks.apply("crop_harvester").defaultBlockState());
            level.setBlockAndUpdate(DISABLED, blocks.apply("crop_harvester").defaultBlockState());
            power(DISABLED, 124);
        }
        sorter = menu(SORTER);
        producer = menu(PRODUCER);
        harvester = menu(HARVESTER);
        FieldAccess.register(this::field);
        power(HARVESTER, 124);
        if (restart) {
            check.accept(
                    "seed-restart-mid-batch",
                    energy(PRODUCER) == 0
                            && matches(producer, 0, bag(1, 5, 3, 4), 1)
                            && matches(producer, 3, bag(1, 5, 3, 4), 4)
                            && tanks().equals(List.of(1000, 600)));
            check.accept("sorter-reference-restored", matches(sorter, 4, bag(1, 2, 3, 4), 1));
            sorter.getSlot(0).set(CropSeedAccess.create(bag(2, 6, 3, 0)));
            power(SORTER, SORT_FE);
            power(PRODUCER, 64 * 128);
            return;
        }
        configure(sorter, 36); // First specialization
        configure(sorter, 37); // Stable only
        configure(harvester, 38); // Opt into ordinary fields
        for (int i = 1; i < 8; i++) harvester.getSlot(i).set(new ItemStack(Items.STONE, 64));
        sorter.getSlot(0).set(CropSeedAccess.create(bag(1, 4, 3, 0)));
        sorter.getSlot(1).set(CropSeedAccess.create(bag(1, 5, 3, 0)));
        sorter.getSlot(2).set(CropSeedAccess.create(bag(2, 4, 3, 0)));
        sorter.getSlot(3).set(CropSeedAccess.create(bag(1, 6, 1, 0)));
        sorter.getSlot(4).set(CropSeedAccess.create(bag(1, 2, 3, 4)));
        producer.getSlot(0).set(CropSeedAccess.create(bag(1, 4, 2, 4)));
        producer.getSlot(1).set(new ItemStack(Items.WATER_BUCKET));
        producer.getSlot(2).set(new ItemStack(items.apply("fertilizer_slurry_bucket")));
        checkPorts();
        power(SORTER, 4 * SORT_FE);
        power(PRODUCER, 9 * 128);
        placeNursery(blocks);
        insulateCables(blocks);
        for (var pos : List.of(WASHER, WASHER.east(2))) {
            level.setBlockAndUpdate(pos, blocks.apply("ore_washing_plant").defaultBlockState());
            var washer = menu(pos);
            var ore = new ItemStack(items.apply("crushed_copper"));
            var water = new ItemStack(items.apply("water_cell"));
            if (!washer.getSlot(0).mayPlace(ore) || !washer.getSlot(6).mayPlace(water))
                throw new AssertionError("Washer rejected copper or a water cell");
            washer.getSlot(0).set(ore);
            washer.getSlot(6).set(water);
            if (pos.equals(WASHER)) {
                var filter = new ItemStack(items.apply("wash_filter"), 2);
                check.accept("seed-wash-filter-slot", washer.getSlot(18).mayPlace(filter));
                washer.getSlot(18).set(filter);
            }
            power(pos, 32_000);
        }
    }

    private void verifyWasher(BlockPos pos, int water) {
        var washer = menu(pos);
        var node = (FluidContentsProvider) level.getBlockEntity(pos);
        check.accept(
                "seed-wash-copper-" + water,
                washer.getSlot(0).getItem().isEmpty()
                        && washer.getSlot(9).getItem().is(items.apply("purified_copper"))
                        && node.fluidContents().get(0).amount() == water);
        if (pos.equals(WASHER))
            check.accept(
                    "seed-one-filter-consumed",
                    washer.getSlot(18).getItem().is(items.apply("wash_filter"))
                            && washer.getSlot(18).getItem().getCount() == 1);
    }

    private void placeNursery(Function<String, Block> blocks) {
        level.setBlockAndUpdate(
                STICK_HARVESTER, blocks.apply("crop_harvester").defaultBlockState());
        var analyzer = new ItemStack(items.apply("cropnalyzer"));
        for (int i = 0; i < 4; i++) {
            var pos = NURSERY.east(i);
            level.setBlockAndUpdate(
                    pos.below(),
                    Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
            check.accept(
                    "seed-stick-frame-" + i,
                    CropFrameAccess.place(level, pos, "mhera:crop_stick", false));
            var sample = CropSeedAccess.create(bag(1, 4, 3, 4));
            check.accept(
                    "seed-stick-plant-" + i,
                    CropAccess.planPlant(level, pos, sample).orElseThrow().commit()
                            && sample.isEmpty());
            level.setBlockAndUpdate(
                    pos, level.getBlockState(pos).setValue(BlockStateProperties.AGE_7, 3));
            // Main parent, secondary parent, seed plant, then production plant.
            for (int click = 0; click < (i + 1) % 4; click++)
                use(pos, Direction.UP, analyzer, true);
        }
        check.accept(
                "seed-marked-parent-preview",
                CropAccess.planHarvest(level, NURSERY).isEmpty()
                        && CropAccess.planHarvest(level, NURSERY.east()).isEmpty());
        var preview = CropAccess.planHarvest(level, NURSERY.east(2)).orElseThrow();
        check.accept(
                "seed-batch-preview",
                preview.costFe() == 124 && preview.outputs().get(0).getCount() == 2);
        power(STICK_HARVESTER, 248);
    }

    private void verifyNursery() {
        var harvest = menu(STICK_HARVESTER);
        check.accept(
                "seed-stick-preserve-parents",
                CropAccess.inspect(level, NURSERY).orElseThrow().age() == 3
                        && CropAccess.inspect(level, NURSERY.east()).orElseThrow().age() == 3);
        check.accept(
                "seed-stick-harvest-two-roles",
                energy(STICK_HARVESTER) == 0
                        && matches(harvest, 0, bag(1, 4, 3, 4), 2)
                        && harvest.getSlot(1).getItem().is(items.apply("resin")));
        sorter.getSlot(0).set(harvest.getSlot(0).remove(2));
        power(SORTER, 128);
        use(NURSERY, Direction.UP, new ItemStack(Items.SHEARS), true);
        int seeds = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (CropSeedAccess.read(stack).filter(bag(1, 4, 3, 4)::equals).isPresent())
                seeds += stack.getCount();
        }
        check.accept(
                "seed-transplant-exactly-one",
                seeds == 1 && CropAccess.inspect(level, NURSERY).orElseThrow().speciesId() == null);
    }

    private void insulateCables(Function<String, Block> blocks) {
        var start = SORTER.above(6).west(2);
        var copper = blocks.apply("copper_cable");
        for (int n : new int[] {0, 1, 2, 4})
            level.setBlockAndUpdate(start.east(n), copper.defaultBlockState());
        var tape = new ItemStack(items.apply("insulation_tape"), 4);
        use(start, Direction.WEST, tape, false);
        var coated = blocks.apply("insulated_copper_cable");
        check.accept(
                "seed-tape-stops-at-gap",
                tape.getCount() == 1
                        && level.getBlockState(start).is(coated)
                        && level.getBlockState(start.east()).is(coated)
                        && level.getBlockState(start.east(2)).is(coated)
                        && level.getBlockState(start.east(4)).is(copper));
    }

    private void use(BlockPos pos, Direction face, ItemStack stack, boolean sneaking) {
        var hit =
                new BlockHitResult(
                        Vec3.atCenterOf(pos)
                                .add(
                                        face.getStepX() * 0.5,
                                        face.getStepY() * 0.5,
                                        face.getStepZ() * 0.5),
                        face,
                        pos,
                        false);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setShiftKeyDown(sneaking);
        player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit);
        player.setShiftKeyDown(false);
    }

    // A two-output field provider exercises the same optional host boundary as Cultivera.
    private Optional<CropAccess.Plan> field(ServerLevel world, BlockPos pos) {
        if (pos.equals(DISABLED.east())) throw new AssertionError("Unrequested field access");
        if (world != level || !pos.equals(HARVESTER.east()) || harvested > 0)
            return Optional.empty();
        previews++;
        long tick = level.getGameTime();
        return Optional.of(
                new CropAccess.Plan() {
                    @Override
                    public CropAccess.Action action() {
                        return CropAccess.Action.HARVEST;
                    }

                    @Override
                    public List<ItemStack> outputs() {
                        return List.of(
                                new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS));
                    }

                    @Override
                    public long costFe() {
                        return 124;
                    }

                    @Override
                    public int inputCount() {
                        return 0;
                    }

                    @Override
                    public boolean commit() {
                        if (tick != level.getGameTime() || harvested != 0) return false;
                        harvested++;
                        return true;
                    }
                });
    }

    private void verifyFields(int expected) {
        check.accept(
                "seed-field-opt-in",
                harvested == 1
                        && energy(HARVESTER) == 0
                        && energy(DISABLED) == 124
                        && harvester.getSlot(0).getItem().is(Items.WHEAT)
                        && harvester.getSlot(0).getItem().getCount() == expected
                        && harvester.getSlot(1).getItem().is(Items.WHEAT_SEEDS)
                        && harvester.getSlot(1).getItem().getCount() == expected);
    }

    private void configure(AbstractContainerMenu menu, int action) {
        var original = player.containerMenu;
        try {
            player.containerMenu = menu;
            check.accept("seed-menu-button-" + action, menu.clickMenuButton(player, action));
        } finally {
            player.containerMenu = original;
        }
    }

    private void checkPorts() {
        var sort = (WorldlyContainer) sorter.getSlot(0).container;
        var production = (WorldlyContainer) producer.getSlot(0).container;
        ItemStack bag = producer.getSlot(0).getItem();
        for (Direction side : Direction.values()) {
            check.accept(
                    "sample-protected-" + side.getName(),
                    !sort.canPlaceItemThroughFace(4, bag, side)
                            && !sort.canTakeItemThroughFace(4, bag, side)
                            && !production.canPlaceItemThroughFace(0, bag, side)
                            && !production.canTakeItemThroughFace(0, bag, side)
                            && !production.canPlaceItemThroughFace(3, bag, side));
        }
        check.accept(
                "seed-automation-ports",
                sort.canPlaceItemThroughFace(0, bag, Direction.UP)
                        && sort.canTakeItemThroughFace(5, bag, Direction.DOWN)
                        && !sort.canTakeItemThroughFace(5, bag, Direction.UP)
                        && sort.canTakeItemThroughFace(9, bag, Direction.WEST)
                        && sort.canTakeItemThroughFace(13, bag, Direction.UP)
                        && production.canPlaceItemThroughFace(
                                1, producer.getSlot(1).getItem(), Direction.UP)
                        && production.canPlaceItemThroughFace(
                                2, producer.getSlot(2).getItem(), Direction.WEST)
                        && production.canTakeItemThroughFace(3, bag, Direction.DOWN));
    }

    /** Sample actual block tickers, including power starvation and a paid partial cycle. */
    public boolean tick() {
        if (!level.isPositionEntityTicking(PRODUCER)) return false;
        ticks++;
        if (restart) {
            if ((energy(PRODUCER) > 0 || energy(SORTER) > 0 || harvested == 0) && ticks < 400)
                return false;
            verifyFields(2);
            check.accept(
                    "seed-reload-marked-parent",
                    CropAccess.planHarvest(level, NURSERY.east()).isEmpty()
                            && CropAccess.inspect(level, NURSERY.east()).orElseThrow().age() == 3);
            check.accept(
                    "seed-restart-one-settlement",
                    energy(PRODUCER) == 0
                            && matches(producer, 0, bag(1, 5, 3, 4), 1)
                            && matches(producer, 3, bag(1, 5, 3, 4), 8)
                            && producer.getSlot(4).getItem().isEmpty()
                            && tanks().equals(List.of(200)));
            check.accept(
                    "seed-restart-filter",
                    energy(SORTER) == 0 && matches(sorter, 10, bag(2, 6, 3, 4), 1));
            return true;
        }
        // A ticking entity ticket can precede the block tickers when the server is sprinting.
        if (phase == 0 && (energy(SORTER) == 0 || ticks >= 400)) {
            check.accept(
                    "seed-sort-scan-preserve-four",
                    energy(SORTER) == 0
                            && matches(sorter, 5, bag(1, 4, 3, 4), 1)
                            && matches(sorter, 6, bag(1, 5, 3, 4), 1)
                            && matches(sorter, 9, bag(2, 4, 3, 4), 1)
                            && matches(sorter, 13, bag(1, 6, 1, 4), 1)
                            && matches(sorter, 4, bag(1, 2, 3, 4), 1));
            check.accept(
                    "seed-unstable-free",
                    energy(PRODUCER) == 9 * 128
                            && tanks().equals(List.of(1000, 1000))
                            && producer.getSlot(6).getItem().is(Items.BUCKET)
                            && producer.getSlot(6).getItem().getCount() == 2);
            producer.getSlot(0).set(sorter.getSlot(5).remove(1));
            verifyPorts.accept(PRODUCER);
            verifyNursery();
            for (int i = 3; i < 6; i++) producer.getSlot(i).set(new ItemStack(Items.STONE, 64));
            phase++;
            ticks = 0;
        } else if (phase == 1 && ticks >= 10) {
            check.accept(
                    "seed-full-free",
                    energy(PRODUCER) == 9 * 128 && tanks().equals(List.of(2000, 1000)));
            for (int i = 3; i < 6; i++) producer.getSlot(i).set(ItemStack.EMPTY);
            phase++;
            ticks = 0;
        } else if (phase == 2 && ticks >= 22) {
            check.accept(
                    "seed-harvest-direct-to-sorter",
                    energy(SORTER) == 0 && matches(sorter, 5, bag(1, 4, 3, 4), 2));
            check.accept(
                    "seed-power-loss-no-output",
                    energy(PRODUCER) == 0
                            && producer.getSlot(3).getItem().isEmpty()
                            && tanks().equals(List.of(2000, 1000)));
            producer.getSlot(0).set(sorter.getSlot(6).remove(1));
            power(PRODUCER, 127 * 128);
            phase++;
            ticks = 0;
        } else if (phase == 3 && ticks >= 140) {
            check.accept(
                    "seed-change-resets-progress",
                    energy(PRODUCER) == 0
                            && producer.getSlot(3).getItem().isEmpty()
                            && tanks().equals(List.of(2000, 1000)));
            check.accept(
                    "seed-full-field-no-commit",
                    previews > 0
                            && harvested == 0
                            && energy(HARVESTER) == 124
                            && harvester.getSlot(0).getItem().isEmpty());
            harvester.getSlot(1).set(ItemStack.EMPTY);
            power(PRODUCER, 65 * 128);
            phase++;
            ticks = 0;
        } else if (phase == 4 && ticks >= 360) {
            verifyWasher(WASHER, 950);
            verifyWasher(WASHER.east(2), 900);
            verifyFields(1);
            check.accept(
                    "seed-first-batch",
                    energy(PRODUCER) == 0
                            && matches(producer, 0, bag(1, 5, 3, 4), 1)
                            && matches(producer, 3, bag(1, 5, 3, 4), 4)
                            && tanks().equals(List.of(1000, 600)));
            return true;
        }
        return false;
    }

    private static Seed bag(int form, int gain, int progress, int scan) {
        return new Seed(
                "mhera:sticky_reed",
                new CropGenome(
                        Map.of(
                                "mhera:growth",
                                "6",
                                "mhera:gain",
                                Integer.toString(gain),
                                "mhera:resistance",
                                "8",
                                "mhera:form",
                                Integer.toString(form),
                                "mhera:growth_steps",
                                "3",
                                "mhera:gain_steps",
                                "3",
                                "mhera:resistance_steps",
                                "3",
                                "mhera:form_steps",
                                Integer.toString(progress))),
                scan);
    }

    private static boolean matches(AbstractContainerMenu menu, int index, Seed seed, int count) {
        var item = menu.getSlot(index).getItem();
        return item.getCount() == count
                && CropSeedAccess.read(item).filter(seed::equals).isPresent();
    }

    private List<Integer> tanks() {
        return ((FluidContentsProvider) level.getBlockEntity(PRODUCER))
                .fluidContents().stream().map(tank -> tank.amount()).toList();
    }

    private void power(BlockPos pos, int fe) {
        var port = (WorldPowerPort) level.getBlockEntity(pos);
        if (port.receiveFe(fe, false) != fe)
            throw new AssertionError("Machine refused FE at " + pos);
    }

    private long energy(BlockPos pos) {
        return ((WorldPowerPort) level.getBlockEntity(pos)).feStored();
    }

    private AbstractContainerMenu menu(BlockPos pos) {
        return ((MenuProvider) level.getBlockEntity(pos))
                .createMenu(7, player.getInventory(), player);
    }
}
