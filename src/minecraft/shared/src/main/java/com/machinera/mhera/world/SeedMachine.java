package com.machinera.mhera.world;

import com.machinera.mhera.api.crop.CropContext;
import com.machinera.mhera.api.crop.CropEngine;
import com.machinera.mhera.api.crop.CropLineage;
import com.machinera.mhera.content.SeedMachineLogic;
import com.machinera.mhera.content.SeedMachineLogic.Filter;
import com.machinera.mhera.content.SeedMachineLogic.Status;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Server-side operation of seed machines. Reference bags can only be changed by a player. */
final class SeedMachine {
    static final int REFERENCE = 4; // sorter: input slots 0-3, reference 4, three lanes of four
    static final int LANE_SIZE = 4;
    static final int EMPTIES = 6; // producer: sample 0, fluids 1-2, seeds 3-5, containers 6-7
    static final int LOWER = 30;
    static final int RAISE = 33;
    static final int FORM = 36;
    static final int STABLE = 37;
    static final int FIELDS = 38;
    private final WorldMachine owner;
    private final WorldInventory inventory;
    Filter filter = new Filter(0, 0, 0, 0, false);
    Status status = Status.EMPTY;
    int progress;
    String sample = "";
    private CropSeed.SeedData cachedSeed;
    private ItemStack batch = ItemStack.EMPTY;

    SeedMachine(WorldMachine owner) {
        this.owner = owner;
        inventory = owner.inventory;
    }

    static boolean outputSide(int slot, Direction side) {
        int lane = (slot - REFERENCE - 1) / LANE_SIZE;
        return switch (lane) {
            case 0 -> side == Direction.DOWN;
            case 1 -> side != null && side.getAxis().isHorizontal();
            case 2 -> side == Direction.UP;
            default -> false;
        };
    }

    boolean adjust(int id) {
        if (id < LOWER || id > STABLE) return false;
        int[] limits = {filter.growth(), filter.gain(), filter.resistance()};
        if (id < RAISE) limits[id - LOWER]--;
        else if (id < FORM) limits[id - RAISE]++;
        int form = id == FORM ? (filter.form() + 1) % 3 : filter.form();
        filter =
                new Filter(
                        limits[0],
                        limits[1],
                        limits[2],
                        form,
                        filter.stableOnly() ^ (id == STABLE));
        return true;
    }

    boolean tick(boolean paused) {
        if (paused) return idle(Status.PAUSED);
        if (owner.kind == WorldMachineBlock.Kind.SEED_PRODUCER) return produce();
        int slot = 0;
        while (slot < REFERENCE && inventory.getItem(slot).isEmpty()) slot++;
        if (slot == REFERENCE) {
            progress = 0;
            return idle(Status.EMPTY);
        }
        if (!owner.canPay(SeedMachineLogic.SORT_FE)) return idle(Status.NO_POWER);
        if (++progress < SeedMachineLogic.SORT_TICKS) {
            if (status == Status.EMPTY || status == Status.PAUSED) status = Status.SORTING;
            return false;
        }
        progress = 0;
        return sort(slot);
    }

    private boolean idle(Status reason) {
        status = reason;
        return false;
    }

    private boolean sort(int slot) {
        var input = inventory.getItem(slot);
        var seed = CropSeed.read(input);
        var reference = inventory.getItem(REFERENCE);
        var target = CropSeed.read(reference);
        if (seed == null
                || !seed.available()
                || (!reference.isEmpty() && (target == null || !target.available())))
            return idle(Status.UNAVAILABLE);
        // Preview every missing scan stage with the same modifiers as the handheld analyzer.
        var stages = new ArrayList<CropContext>();
        long cost = SeedMachineLogic.SORT_FE;
        int max = CropDisplay.maxScan(seed.speciesId());
        while (seed.scan() < max) {
            var context = CropActions.bagContext(seed);
            int next = seed.scan() + 1;
            int base = 60 + 30 * next;
            var action =
                    CropEngine.action(
                            context,
                            "scan",
                            WorldNative.itemId(input),
                            Map.of("scan", next, "cost", base));
            int scan = action.values().getOrDefault("scan", next);
            int charge = action.values().getOrDefault("cost", base);
            if (!action.allowed() || charge < 0 || scan <= seed.scan() || scan > max)
                return idle(Status.SCAN_BLOCKED);
            cost += 4L * charge;
            if (!owner.canPay(cost))
                return idle(cost > owner.kind.capacity() ? Status.SCAN_BLOCKED : Status.NO_POWER);
            stages.add(context);
            seed = new CropSeed.SeedData(seed.speciesId(), seed.genes(), scan);
        }
        var sorted = input.copy();
        sorted.setCount(1);
        if (!stages.isEmpty()) {
            try {
                CropSeed.write(sorted, seed);
            } catch (IllegalArgumentException tooLarge) {
                // A longer scan-level field can take a third-party genome over the codec limit.
                return idle(Status.SCAN_BLOCKED);
            }
        }
        var lane =
                filter.classify(
                        target == null ? "" : target.speciesId(),
                        target == null || target.scan() < CropDisplay.maxScan(target.speciesId())
                                ? 0
                                : CropLineage.flavor(target.genes()),
                        seed.speciesId(),
                        seed.genes());
        int start = REFERENCE + 1 + lane.ordinal() * LANE_SIZE;
        var store = inventory.prepareOutput(List.of(sorted), start, start + LANE_SIZE);
        if (store == null) return idle(Status.FULL);
        owner.pay(cost);
        inventory.removeItem(slot, 1);
        store.run();
        status = Status.SORTING;
        for (var context : stages) CropEngine.committed(context, "scan");
        return true;
    }

    private boolean produce() {
        var stack = inventory.getItem(0);
        String key = stack.getItem() instanceof CropSeed ? WorldNative.genome(stack) : "";
        if (!sample.equals(key)) {
            sample = key;
            progress = 0;
            cachedSeed = null;
            batch = ItemStack.EMPTY;
            owner.setChanged();
        }
        if (stack.isEmpty()) return idle(Status.EMPTY);
        if (cachedSeed == null) cachedSeed = CropSeed.read(stack);
        if (cachedSeed == null || !cachedSeed.available()) return idle(Status.UNAVAILABLE);
        if (batch.isEmpty()) {
            // Never duplicate arbitrary item components attached to the reference stack.
            batch = CropSeed.forCrop(cachedSeed);
            batch.setCount(SeedMachineLogic.BAGS);
        }
        status =
                SeedMachineLogic.productionStatus(
                        cachedSeed.speciesId(),
                        cachedSeed.genes(),
                        owner.water(),
                        owner.fertilizerSlurry(),
                        owner.canPay(SeedMachineLogic.FE_PER_TICK),
                        inventory.fits(batch, 3, EMPTIES));
        if (status != Status.PRODUCING) return false;
        // Only paid ticks advance. Fluids and the complete output are settled together.
        boolean finished = progress + 1 == SeedMachineLogic.TICKS;
        var store = finished ? inventory.prepareOutput(List.of(batch), 3, EMPTIES) : null;
        if (finished && store == null) return idle(Status.FULL);
        if (!owner.pay(SeedMachineLogic.FE_PER_TICK)) return idle(Status.NO_POWER);
        if (finished) {
            progress = 0;
            owner.consumeSeedFluids();
            store.run();
        } else progress++;
        return true;
    }

    void save(BiConsumer<String, Double> state) {
        WorldSaveBase.number(state, "seed_ticks", progress);
        if (owner.kind != WorldMachineBlock.Kind.SEED_SORTER) return;
        WorldSaveBase.number(state, "min_growth", filter.growth());
        WorldSaveBase.number(state, "min_gain", filter.gain());
        WorldSaveBase.number(state, "min_resistance", filter.resistance());
        WorldSaveBase.number(state, "form_filter", filter.form());
        WorldSaveBase.number(state, "stable_only", filter.stableOnly() ? 1 : 0);
    }

    void load(ToDoubleFunction<String> state) {
        cachedSeed = null;
        batch = ItemStack.EMPTY;
        boolean sorter = owner.kind == WorldMachineBlock.Kind.SEED_SORTER;
        int ticks = sorter ? SeedMachineLogic.SORT_TICKS : SeedMachineLogic.TICKS;
        progress = Math.min(ticks - 1, WorldSaveBase.integer(state, "seed_ticks"));
        if (sorter)
            filter =
                    new Filter(
                            WorldSaveBase.integer(state, "min_growth"),
                            WorldSaveBase.integer(state, "min_gain"),
                            WorldSaveBase.integer(state, "min_resistance"),
                            WorldSaveBase.integer(state, "form_filter"),
                            WorldSaveBase.integer(state, "stable_only") != 0);
    }
}
