package com.machinera.mhera.world;

import com.machinera.mhera.content.CropMatronLogic;
import com.machinera.mhera.gui.AuthoredScreen;
import com.machinera.mhera.gui.PanelCanvas;
import com.machinera.mhera.industrial.WorkshopPlatform;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Uses the artist's original atlas and the same physical slots as its native menu. */
final class WorldScreen extends AuthoredScreen<WorldMenu> {
    private final ChunkLoaderPanel loader;
    private final SeedMachinePanel seeds;

    WorldScreen(WorldMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.layout.width, menu.layout.height);
        loader = menu.loader == null ? null : new ChunkLoaderPanel(menu);
        seeds = menu.isSeedMachine() ? new SeedMachinePanel(menu) : null;
    }

    @Override
    public void removed() {
        if (loader != null) loader.release();
        super.removed();
    }

    @Override
    protected void paint(PanelCanvas c) {
        paint(c, -1, -1);
    }

    @Override
    protected void paint(PanelCanvas c, int mouseX, int mouseY) {
        if (seeds != null) {
            seeds.draw(c, title, mouseX, mouseY);
            return;
        }
        if (loader != null) {
            loader.draw(c, title, mouseX, mouseY);
            return;
        }
        var l = menu.layout;
        if (l.texture == null) {
            c.frame(0, 0, l.width, l.height);
            c.inventory(l.playerX, l.playerY, l.hotbarY);
            c.slot(l.x[0], l.y[0]);
            c.slot(l.x[8], l.y[8]);
            c.text(Component.translatable("mhera.world.blueprint"), 53, 23, 0xff303030, false);
        } else c.background(l.texture, l.width, l.height);
        if (menu.kind == WorldMachineBlock.Kind.CROP_HARVESTER) {
            boolean fields = menu.data.get(4) != 0;
            // Cover the seven spare wells on the legacy atlas with the live readout and control.
            int occupied = 0;
            for (int i = 0; i < 8; i++) if (menu.getSlot(i).hasItem()) occupied++;
            c.fill(101, 34, 137, 52, 0xff263940);
            c.fittedText(
                    Component.literal(occupied + "/8"),
                    119,
                    39,
                    32,
                    occupied == 8 ? 0xffffc17b : 0xffbcf2d2);
            c.fill(150, 6, 169, 79, 0xff263940);
            int lit = 53 * menu.storedEnergy() / menu.kind.capacity();
            c.fill(153, 62 - lit, 166, 62, 0xffffd57b);
            c.fittedText(Component.literal("FE"), 159, 66, 15, 0xffe6eef3);
            c.fill(46, 52, 137, 70, 0xff263940);
            c.fill(47, 53, 136, 69, fields ? 0xff397758 : 0xff526976);
            c.fittedText(
                    Component.translatable(
                            fields ? "gui.mhera.seeds.fields_on" : "gui.mhera.seeds.fields_off"),
                    91,
                    57,
                    85,
                    0xffffffff);
        }
        if (menu.kind == WorldMachineBlock.Kind.WEIGHTED_DISTRIBUTOR && menu.data.get(0) == 2) {
            for (int i = 18; i < 24; i++) c.slot(l.x[i], l.y[i]);
            c.slot(l.x[25], l.y[25]);
            String[] sides = {"D", "U", "N", "S", "W", "E"};
            for (int i = 0; i < 6; i++)
                c.text(Component.literal(sides[i]), 130, 14 + 16 * i, 0xff303030, true);
        }
        if (menu.kind == WorldMachineBlock.Kind.CROPMATRON) {
            drawCropmatronTank(
                    c,
                    12,
                    24,
                    12,
                    44,
                    menu.data.get(2),
                    CropMatronLogic.TANK_CAPACITY_MB,
                    WorkshopPlatform.previewFluidId(CropMatronLogic.WATER_ID),
                    0xff4289df,
                    0xff8bceee,
                    0xff3caee0);
            drawCropmatronTank(
                    c,
                    54,
                    24,
                    12,
                    44,
                    menu.data.get(9),
                    CropMatronLogic.TANK_CAPACITY_MB,
                    WorkshopPlatform.previewFluidId(CropMatronLogic.FERTILIZER_SLURRY_ID),
                    0xff6d4e28,
                    0xffe8c67a,
                    0xffc89a4a);
            int hFluid = menu.careFluidId();
            int hFallback =
                    hFluid == WorkshopPlatform.previewFluidId(CropMatronLogic.SODIUM_CHLORATE_ID)
                            ? 0xff8ce3dc
                            : 0xff4f8c36;
            drawCropmatronTank(
                    c,
                    96,
                    24,
                    12,
                    44,
                    menu.data.get(3),
                    CropMatronLogic.TANK_CAPACITY_MB,
                    hFluid,
                    hFallback,
                    0xff8beea9,
                    0xff3ce862);
            int eu = menu.storedEnergy();
            if (eu > 0) {
                int lit =
                        Math.max(
                                1,
                                Math.min(14, (int) Math.round(14.0 * eu / menu.kind.capacity())));
                int dy = 14 - lit;
                c.blit("guicropmatron", 135, 58 + dy, 176, dy, 14, lit);
            }
        }
        if (menu.kind == WorldMachineBlock.Kind.MINER) {
            c.fill(111, 4, 169, 17, 0xff536a7a);
            c.text(
                    Component.translatable(
                            menu.data.get(4) != 0 ? "mhera.world.withdraw" : "mhera.world.mine"),
                    140,
                    6,
                    0xffffffff,
                    true);
        }
        if (menu.kind == WorldMachineBlock.Kind.ADVANCED_MINER) {
            c.text(
                    Component.translatable(
                            menu.data.get(4) != 0
                                    ? "mhera.world.blacklist"
                                    : "mhera.world.whitelist"),
                    87,
                    29,
                    0xffc8e9ed,
                    true);
        }
        if (l.pages > 1) {
            for (int i = 0; i < l.pages; i++) {
                int x = 5 + 15 * i;
                c.fill(x, 4, x + 12, 15, menu.data.get(0) == i ? 0xff536a7a : 0xff303a43);
                c.text(Component.literal(Integer.toString(i + 1)), x + 6, 6, 0xffffffff, true);
            }
            String role =
                    menu.kind == WorldMachineBlock.Kind.WEIGHTED_DISTRIBUTOR
                                    && menu.data.get(0) == 2
                            ? "mhera.world.page.weights"
                            : "mhera.world.page.buffer";
            c.text(Component.translatable(role, menu.data.get(0) + 1), 52, 6, 0xff303030, false);
        } else {
            c.text(
                    Component.translatable("block.mhera." + menu.kind.path),
                    8,
                    6,
                    0xff303030,
                    false);
        }
    }

    @Override
    protected Component tooltipAt(int x, int y) {
        if (seeds != null) return seeds.tooltipAt(x, y);
        if (menu.kind == WorldMachineBlock.Kind.CROP_HARVESTER) {
            if (actionAt(x, y, 0) == SeedMachine.FIELDS)
                return Component.translatable("gui.mhera.seeds.fields_tip");
            if (x >= 150 && x < 169 && y >= 6 && y < 79)
                return Component.translatable(
                        "gui.mhera.workshop.energy", menu.storedEnergy(), menu.kind.capacity());
        }
        if (loader != null) return loader.tooltipAt(x, y);
        if (menu.kind != WorldMachineBlock.Kind.CROPMATRON) return null;
        if (x >= 10 && x < 26 && y >= 22 && y < 70) {
            return tankTip(
                    "gui.mhera.cropmatron.tank_water",
                    WorkshopPlatform.previewFluidId(CropMatronLogic.WATER_ID),
                    menu.data.get(2));
        }
        if (x >= 52 && x < 68 && y >= 22 && y < 70) {
            return tankTip(
                    "gui.mhera.cropmatron.tank_slurry",
                    WorkshopPlatform.previewFluidId(CropMatronLogic.FERTILIZER_SLURRY_ID),
                    menu.data.get(9));
        }
        if (x >= 94 && x < 110 && y >= 22 && y < 70) {
            int amount = menu.data.get(3);
            int id = menu.careFluidId();
            boolean custom =
                    amount > 0
                            && id
                                    != WorkshopPlatform.previewFluidId(
                                            CropMatronLogic.SODIUM_CHLORATE_ID)
                            && id
                                    != WorkshopPlatform.previewFluidId(
                                            CropMatronLogic.ORGANIC_HERBICIDE_ID);
            return tankTip(
                    custom
                            ? "gui.mhera.cropmatron.tank_care"
                            : "gui.mhera.cropmatron.tank_herbicide",
                    id,
                    amount);
        }
        if (x >= 134 && x < 150 && y >= 58 && y < 73) {
            return Component.translatable(
                    "gui.mhera.workshop.energy", menu.storedEnergy(), menu.kind.capacity());
        }
        return null;
    }

    static Component tankTip(String roleKey, int fluidId, int amount) {
        var name =
                amount <= 0 || fluidId == 0
                        ? Component.translatable("gui.mhera.workshop.empty")
                        : WorkshopPlatform.previewFluid(fluidId);
        return Component.translatable(
                "gui.mhera.workshop.detail_tank",
                Component.translatable(roleKey),
                name,
                amount,
                CropMatronLogic.TANK_CAPACITY_MB);
    }

    @Override
    protected int actionAt(int x, int y, int button) {
        if (button != 0) return -1;
        if (seeds != null) return seeds.actionAt(x, y);
        if (menu.kind == WorldMachineBlock.Kind.CROP_HARVESTER
                && x >= 46
                && x < 137
                && y >= 52
                && y < 70) return SeedMachine.FIELDS;
        if (menu.layout.pages > 1 && y >= 4 && y < 15 && x >= 5 && x < 5 + 15 * menu.layout.pages) {
            int page = (x - 5) / 15;
            if ((x - 5) % 15 < 12) return page;
        }
        if (loader != null) return loader.actionAt(x, y);
        if (menu.kind == WorldMachineBlock.Kind.MINER && x >= 111 && x < 169 && y >= 4 && y < 17)
            return 21;
        if (menu.kind == WorldMachineBlock.Kind.ADVANCED_MINER
                && x >= 36
                && x < 120
                && y >= 26
                && y < 42) return 20;
        return -1;
    }

    static void drawCropmatronTank(
            PanelCanvas c,
            int x,
            int y,
            int w,
            int h,
            int amount,
            int max,
            int fluidId,
            int fallbackColor,
            int majorTick,
            int minorTick) {
        if (amount > 0 && max > 0) {
            int filled = Math.max(1, (int) ((long) Math.min(amount, max) * h / max));
            if (fluidId != 0) {
                c.fluid(fluidId, x, y + h - filled, w, filled);
            } else {
                c.fill(x, y + h - filled, x + w, y + h, fallbackColor);
            }
        }
        for (int row = 0; row < 15; row++) {
            int ty = y + 1 + row * 3;
            boolean major = row % 3 == 0;
            c.fill(x + w - (major ? 4 : 2), ty, x + w, ty + 1, major ? majorTick : minorTick);
        }
    }
}
