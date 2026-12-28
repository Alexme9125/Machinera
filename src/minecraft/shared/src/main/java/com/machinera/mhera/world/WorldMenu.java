package com.machinera.mhera.world;

import com.machinera.mhera.crop.CropMilestone;
import com.machinera.mhera.gui.DeviceAccessMenu;
import com.machinera.mhera.industrial.PowerSettings;
import com.machinera.mhera.industrial.WorkshopPlatform;
import com.machinera.mhera.power.FeItems;
import com.machinera.mhera.progress.IndustrialProgress;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Server-authoritative machine contents and synchronized panel controls. */
final class WorldMenu extends DeviceAccessMenu {
    final WorldMachineBlock.Kind kind;
    final WorldLayout layout;
    final SimpleContainerData data;
    final ChunkLoaderData loader;
    private final WorldInventory live;
    private final Container contents;
    final int deviceSlots;

    WorldMenu(int id, Inventory player, WorldMachine machine) {
        this(WorldMenus.type(machine.kind), id, player, machine.kind, machine.inventory);
    }

    WorldMenu(
            MenuType<WorldMenu> type,
            int id,
            Inventory player,
            WorldMachineBlock.Kind kind,
            WorldInventory inventory) {
        super(type, id, player, inventory == null ? null : inventory.owner());
        this.kind = kind;
        data = new SimpleContainerData(isSeedMachine() ? 19 : 12);
        loader = kind == WorldMachineBlock.Kind.CHUNK_LOADER ? new ChunkLoaderData() : null;
        live = inventory;
        layout = WorldLayout.of(kind);
        deviceSlots = kind.size();
        contents = live == null ? new SimpleContainer(deviceSlots) : live;
        for (int i = 0; i < deviceSlots; i++) {
            final int index = i;
            addSlot(
                    new Slot(contents, i, layout.x[i], layout.y[i]) {
                        @Override
                        public boolean isActive() {
                            return layout.page[index] == -1 || layout.page[index] == data.get(0);
                        }

                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            if (!isActive()) return false;
                            if (live != null) return live.canPlaceItem(index, stack);
                            if (isSeedMachine()) return WorldInventory.seedSlot(kind, index, stack);
                            return loader == null || FeItems.canDischarge(stack);
                        }

                        @Override
                        public boolean mayPickup(Player player) {
                            return isActive();
                        }

                        @Override
                        public void onTake(Player taker, ItemStack taken) {
                            super.onTake(taker, taken);
                            if (live == null
                                    || kind != WorldMachineBlock.Kind.SEED_PRODUCER
                                    || index < 3
                                    || index >= SeedMachine.EMPTIES
                                    || taken.isEmpty()) return;
                            var seed = CropSeed.read(taken);
                            if (seed != null && seed.available())
                                IndustrialProgress.crops(
                                        taker,
                                        CropMilestone.multiplied(seed.speciesId(), seed.genes()));
                        }
                    });
        }
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlot(
                        new Slot(
                                player,
                                9 + row * 9 + col,
                                layout.playerX + col * 18,
                                layout.playerY + row * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(player, col, layout.playerX + col * 18, layout.hotbarY));
        addDataSlots(data);
        addAccessData();
        if (loader != null) addDataSlots(loader);
        measure();
    }

    boolean isSeedMachine() {
        return kind == WorldMachineBlock.Kind.SEED_SORTER
                || kind == WorldMachineBlock.Kind.SEED_PRODUCER;
    }

    private void measure() {
        if (live == null) return;
        var machine = live.owner();
        int eu = (int) Math.round(machine.storedEnergy());
        data.set(1, eu & 0xffff);
        data.set(8, eu >>> 16);
        data.set(2, machine.water());
        data.set(3, machine.herbicide());
        data.set(9, machine.fertilizerSlurry());
        int fluidId =
                machine.herbicide() > 0 ? WorkshopPlatform.previewFluidId(machine.careFluid()) : 0;
        data.set(10, fluidId & 0xffff);
        data.set(11, fluidId >>> 16);
        data.set(
                4,
                (kind == WorldMachineBlock.Kind.MINER ? machine.withdrawing : machine.blacklist)
                        ? 1
                        : 0);
        if (kind == WorldMachineBlock.Kind.CROP_HARVESTER)
            data.set(4, machine.harvestFields ? 1 : 0);
        if (machine.seeds != null) {
            var filter = machine.seeds.filter;
            data.set(12, machine.seeds.status.ordinal());
            data.set(13, machine.seeds.progress);
            data.set(14, filter.growth());
            data.set(15, filter.gain());
            data.set(16, filter.resistance());
            data.set(17, filter.form());
            data.set(18, filter.stableOnly() ? 1 : 0);
        }
        if (loader != null) {
            data.set(5, machine.ticketX + ChunkLoaderGrid.RADIUS);
            data.set(6, machine.ticketZ + ChunkLoaderGrid.RADIUS);
            data.set(7, machine.chunkEnabled ? 1 : 0);
            loader.measure(
                    machine.getBlockPos(), PowerSettings.chunkLoaderFe(), machine.loaderState);
        }
    }

    int careFluidId() {
        return (data.get(10) & 0xffff) | ((data.get(11) & 0xffff) << 16);
    }

    int storedEnergy() {
        return (data.get(1) & 0xffff) | ((data.get(8) & 0xffff) << 16);
    }

    int targetColumn() {
        return data.get(5);
    }

    int targetRow() {
        return data.get(6);
    }

    boolean loaderEnabled() {
        return data.get(7) != 0;
    }

    @Override
    public void broadcastChanges() {
        measure();
        super.broadcastChanges();
    }

    @Override
    public boolean stillValid(Player player) {
        return contents.stillValid(player);
    }

    @Override
    protected boolean clickDeviceButton(Player player, int id) {
        if (!stillValid(player)) return false;
        if (layout.pages > 1 && id >= 0 && id < layout.pages) {
            data.set(0, id);
            return true;
        }
        if (live == null) return false;
        var machine = live.owner();
        if (kind == WorldMachineBlock.Kind.ADVANCED_MINER && id == 20) {
            machine.blacklist = !machine.blacklist;
            machine.cursor = 0;
            machine.scanDepth = 1;
        } else if (kind == WorldMachineBlock.Kind.MINER && id == 21) {
            machine.withdrawing = !machine.withdrawing;
        } else if (kind == WorldMachineBlock.Kind.CROP_HARVESTER
                && id == SeedMachine.FIELDS
                && canEdit(player)) {
            machine.harvestFields = !machine.harvestFields;
        } else if (kind == WorldMachineBlock.Kind.SEED_SORTER && canEdit(player)) {
            if (!machine.seeds.adjust(id)) return false;
        } else if (loader != null && canEdit(player)) {
            if (id == ChunkLoaderGrid.TOGGLE) {
                machine.chunkEnabled = !machine.chunkEnabled;
            } else {
                int cell = ChunkLoaderGrid.decodeCell(id);
                if (cell < 0) return false;
                machine.ticketX = ChunkLoaderGrid.offsetX(cell);
                machine.ticketZ = ChunkLoaderGrid.offsetZ(cell);
            }
        } else return false;
        machine.setChanged();
        measure();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.isActive() || !slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), prior = stack.copy();
        boolean moved =
                index < deviceSlots
                        ? com.machinera.mhera.gui.MenuTransfer.move(
                                stack,
                                slots,
                                deviceSlots,
                                slots.size(),
                                true,
                                WorldNative::sameStack)
                        : com.machinera.mhera.gui.MenuTransfer.move(
                                stack,
                                slots,
                                0,
                                kind == WorldMachineBlock.Kind.SEED_SORTER
                                                && stack.getItem() instanceof CropSeed
                                        ? SeedMachine.REFERENCE
                                        : deviceSlots,
                                false,
                                WorldNative::sameStack);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        // A successful quick move can leave an empty source. Pass the items actually taken.
        var taken = prior.copy();
        taken.setCount(prior.getCount() - stack.getCount());
        slot.onTake(player, taken);
        return prior;
    }
}
