package orchard;

import com.machinera.mhera.api.crop.minecraft.CropAccess;
import com.machinera.mhera.api.crop.minecraft.CropFrameAccess;
import com.machinera.mhera.api.crop.minecraft.CropSeedAccess;
import com.machinera.mhera.power.WorldPowerPort;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.registries.ForgeRegistries;

/** Exercise real machine ticks, without calls into the private world implementation. */
final class OrchardMachines {
    private static final int HARVEST_FE = 124;
    private static final int CARE_DOSE_FE = 40;
    private final AbstractContainerMenu[] menus = new AbstractContainerMenu[4];
    private CropAccess.Plan stale;
    private int elapsed;

    private static BlockPos plant(int row) {
        return new BlockPos(4, 80 + row * 4, 4);
    }

    private static BlockPos machine(int row) {
        // First position visited by each device's cursor. Vertical separation prevents overlap.
        return plant(row).offset(4, 1, 4);
    }

    void setUp(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
        level.setChunkForced(0, 0, true);
        var player = FakePlayerFactory.getMinecraft(level);
        var random = RandomSource.create(1201);
        for (int row = 0; row < 4; row++) {
            var pos = plant(row);
            level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
            check(CropFrameAccess.place(level, pos, "mhera:crop_stick", false), "plant frame");
            var bag = CropSeedAccess.create("orchard:rain_grain");
            var plant = CropAccess.planPlant(level, pos, bag).orElseThrow();
            check(!bag.isEmpty() && plant.commit() && bag.isEmpty(), "plant payment");
            for (int i = 0; i < 32; i++) level.getBlockState(pos).randomTick(level, pos, random);
            check(age(level, row) == 9, "mature");
            String path = row == 3 ? "cropmatron" : "crop_harvester";
            var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("mhera:" + path));
            level.setBlockAndUpdate(machine(row), block.defaultBlockState());
            var device = level.getBlockEntity(machine(row));
            menus[row] =
                    ((MenuProvider) device).createMenu(10 + row, player.getInventory(), player);
            int charge =
                    switch (row) {
                        case 1 -> HARVEST_FE - 1;
                        case 3 -> 2 * CARE_DOSE_FE;
                        default -> HARVEST_FE;
                    };
            check(((WorldPowerPort) device).receiveFe(charge, false) == charge, "initial power");
        }
        for (int index = 1; index < 8; index++) {
            menus[0].getSlot(index).set(new ItemStack(Items.STONE, 64));
        }
        stale = CropAccess.planHarvest(level, plant(0)).orElseThrow();
        check(stale.costFe() == HARVEST_FE, "harvest FE");
        stale.outputs().get(0).setCount(1);
        check(stale.outputs().get(0).getCount() == 2, "preview alias");
        menus[3].getSlot(0).set(new ItemStack(Items.KELP));
        var liquid = new FluidStack(Fluids.LAVA, 375);
        var tank = tank(level);
        check(tank.isFluidValid(2, liquid), "care tank validation");
        check(
                tank.fill(liquid, IFluidHandler.FluidAction.SIMULATE) == 375
                        && tank.getFluidInTank(2).isEmpty(),
                "simulate care fluid");
        check(tank.fill(liquid, IFluidHandler.FluidAction.EXECUTE) == 375, "insert care fluid");
    }

    boolean checkTick(ServerLevel level, Properties report) {
        if (++elapsed > 120)
            throw new AssertionError(
                    "Unfinished crop work, harvester FE="
                            + energy(level, 2)
                            + ", matron FE="
                            + energy(level, 3));
        if (elapsed == 1) check(!stale.commit(), "stale operation");
        if (energy(level, 2) != 0 || energy(level, 3) != 0) return false;
        check(
                energy(level, 0) == HARVEST_FE
                        && menus[0].getSlot(0).getItem().isEmpty()
                        && age(level, 0) == 9,
                "two outputs cannot fit one slot");
        check(
                energy(level, 1) == HARVEST_FE - 1
                        && menus[1].getSlot(0).getItem().isEmpty()
                        && age(level, 1) == 9,
                "insufficient power");
        var wheat = menus[2].getSlot(0).getItem();
        var apple = menus[2].getSlot(1).getItem();
        check(
                wheat.is(Items.WHEAT)
                        && wheat.getCount() == 2
                        && apple.is(Items.APPLE)
                        && apple.getCount() == 1
                        && age(level, 2) == 2,
                "multi-output harvest");
        var cared = CropAccess.inspect(level, plant(3)).orElseThrow();
        check(
                menus[3].getSlot(0).getItem().isEmpty()
                        && cared.nutrients() == 25
                        && cared.protection() == 45,
                "matron custom doses");
        checkTank(level);
        report.setProperty("harvest-full-low-success", "passed");
        report.setProperty("stale-plan", "passed");
        report.setProperty("matron-item-fluid", "passed");
        level.setChunkForced(0, 0, false);
        return true;
    }

    static void checkTank(ServerLevel level) {
        var saved = tank(level).getFluidInTank(2);
        check(
                saved.getFluid() == Fluids.LAVA && saved.getAmount() == 250,
                "matron persisted fluid");
    }

    static SeedMachineChecks seedChecks(ServerLevel level, boolean restart, Properties report) {
        return new SeedMachineChecks(
                level,
                FakePlayerFactory.getMinecraft(level),
                restart,
                path -> ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("mhera:" + path)),
                path -> ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("mhera:" + path)),
                pos -> verifySeedPorts(level, pos, report),
                (name, ok) -> {
                    check(ok, name);
                    report.setProperty(name, "passed");
                });
    }

    private static void verifySeedPorts(ServerLevel level, BlockPos pos, Properties report) {
        var machine = level.getBlockEntity(pos);
        for (var side : Direction.values()) {
            var handler =
                    machine.getCapability(ForgeCapabilities.ITEM_HANDLER, side)
                            .orElseThrow(() -> new AssertionError("missing item port " + side));
            check(
                    handler.extractItem(0, 1, false).isEmpty(),
                    "reference bag extracted from " + side);
        }
        report.setProperty("seed-sample-pipe-protected", "passed");
        var port =
                machine.getCapability(ForgeCapabilities.FLUID_HANDLER, Direction.EAST)
                        .orElseThrow(() -> new AssertionError("missing fluid port"));
        var water = new FluidStack(Fluids.WATER, 1000);
        check(
                port.fill(water, IFluidHandler.FluidAction.SIMULATE) == 1000
                        && port.getFluidInTank(0).getAmount() == 1000,
                "simulated water fill");
        check(
                port.fill(water, IFluidHandler.FluidAction.EXECUTE) == 1000
                        && port.getFluidInTank(0).getAmount() == 2000,
                "committed water fill");
        report.setProperty("seed-water-pipe-transfer", "passed");
    }

    private static IFluidHandler tank(ServerLevel level) {
        return level.getBlockEntity(machine(3))
                .getCapability(ForgeCapabilities.FLUID_HANDLER)
                .orElseThrow(() -> new AssertionError("Missing care fluid handler"));
    }

    private static long energy(ServerLevel level, int row) {
        return ((WorldPowerPort) level.getBlockEntity(machine(row))).feStored();
    }

    private static int age(ServerLevel level, int row) {
        return CropAccess.inspect(level, plant(row)).orElseThrow().age();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
