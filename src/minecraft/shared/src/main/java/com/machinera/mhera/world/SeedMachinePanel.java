package com.machinera.mhera.world;

import com.machinera.mhera.content.CropMatronLogic;
import com.machinera.mhera.content.SeedMachineLogic;
import com.machinera.mhera.content.SeedMachineLogic.Status;
import com.machinera.mhera.gui.PanelCanvas;
import com.machinera.mhera.industrial.WorkshopPlatform;
import java.util.Locale;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/** Seed-machine controls use native panel pixels and the same viewport as their inventory. */
final class SeedMachinePanel {
    private static final int INK = 0xff303a43;
    private static final int SCREEN = 0xff213337;
    private static final int GREEN = 0xffa2e397;
    private static final int GOLD = 0xffffd57b;
    private static final String[] TRAITS = {"growth", "gain", "resistance"};
    private static final String[] LANES = {"selected", "reserve", "novel"};
    private static final int[] COLORS = {0xff378356, 0xff547389, 0xffb77830};
    private final WorldMenu menu;
    private final boolean sorter;

    SeedMachinePanel(WorldMenu menu) {
        this.menu = menu;
        sorter = menu.kind == WorldMachineBlock.Kind.SEED_SORTER;
    }

    private static Component label(String key, Object... values) {
        return Component.translatable("gui.mhera.seeds." + key, values);
    }

    void draw(PanelCanvas c, Component title, int mouseX, int mouseY) {
        var layout = menu.layout;
        c.frame(0, 0, layout.width, layout.height);
        c.inventory(layout.playerX, layout.playerY, layout.hotbarY);
        c.fittedText(title, 59, 8, 104, INK);
        c.fill(114, 6, 195, 23, SCREEN);
        c.fittedText(Component.literal(menu.storedEnergy() + " FE"), 154, 8, 76, GOLD);
        int charge = 77 * menu.storedEnergy() / menu.kind.capacity();
        c.fill(116, 19, 116 + charge, 21, GOLD);
        if (sorter) drawSorter(c, actionAt(mouseX, mouseY));
        else drawProducer(c);
        for (int i = 0; i < menu.deviceSlots; i++) c.slot(layout.x[i], layout.y[i]);
    }

    private void drawSorter(PanelCanvas c, int hover) {
        c.fittedText(label("input"), 45, 22, 70, INK);
        c.fittedText(label("reference"), 105, 22, 41, INK);
        for (int i = 0; i < 3; i++) {
            int y = 26 + i * 16;
            c.fittedText(label(TRAITS[i]), 144, y + 3, 44, INK);
            button(c, 168, y, 13, Component.literal("-"), hover == SeedMachine.LOWER + i);
            c.text(
                    Component.literal(Integer.toString(menu.data.get(14 + i))),
                    191,
                    y + 3,
                    INK,
                    true);
            button(c, 202, y, 13, Component.literal("+"), hover == SeedMachine.RAISE + i);
        }
        button(c, 9, 56, 57, formName(), hover == SeedMachine.FORM);
        button(
                c,
                68,
                56,
                49,
                label(menu.data.get(18) != 0 ? "stable" : "any_stability"),
                hover == SeedMachine.STABLE);
        c.fill(8, 74, 216, 75, 0xff879596);
        for (int i = 0; i < 3; i++) {
            int y = 79 + i * 18;
            c.fill(138, y, 141, y + 16, COLORS[i]);
            c.fittedText(label(LANES[i]), 110, y + 4, 51, INK);
        }
        display(c, 9, 78, 72, SeedMachineLogic.SORT_TICKS, Status.SORTING);
        c.fittedText(label("sort_cost", SeedMachineLogic.SORT_FE), 45, 118, 72, INK);
    }

    private Component formName() {
        int form = menu.data.get(17);
        if (form == 0) return label("any_form");
        var sample = CropSeed.read(menu.getSlot(SeedMachine.REFERENCE).getItem());
        if (sample == null || sample.scan() == 0) return label("form", form);
        String key = "crop." + sample.speciesId().replace(':', '.') + ".form." + form;
        return Language.getInstance().has(key) ? Component.translatable(key) : label("form", form);
    }

    private void drawProducer(PanelCanvas c) {
        c.fittedText(label("sample"), 24, 29, 36, INK);
        c.fittedText(label("batch", SeedMachineLogic.BAGS), 112, 29, 54, INK);
        c.fittedText(label("empties"), 112, 75, 55, INK);
        c.fill(37, 46, 73, 56, SCREEN);
        c.fill(39, 48, 39 + 32 * menu.data.get(13) / SeedMachineLogic.TICKS, 54, GREEN);
        for (int i = 0; i < 6; i++) c.fill(73 + i, 45 + i, 74 + i, 57 - i, SCREEN);
        display(c, 9, 70, 74, SeedMachineLogic.TICKS, Status.PRODUCING);
        tank(c, 159, "water", menu.data.get(2), CropMatronLogic.WATER_ID, 0xff639de2);
        tank(c, 194, "slurry", menu.data.get(9), CropMatronLogic.FERTILIZER_SLURRY_ID, 0xffc89a4a);
        c.fittedText(
                label(
                        "cost",
                        SeedMachineLogic.FE_PER_TICK,
                        SeedMachineLogic.WATER_MB,
                        SeedMachineLogic.SLURRY_MB),
                112,
                112,
                203,
                INK);
    }

    private void display(PanelCanvas c, int x, int y, int width, int ticks, Status running) {
        Status status = Status.values()[menu.data.get(12)];
        c.fill(x, y, x + width, y + 35, SCREEN);
        c.fittedText(
                statusName(status),
                x + width / 2,
                y + 5,
                width - 6,
                status == running ? GREEN : GOLD);
        int progress = status == running || !sorter ? menu.data.get(13) : 0;
        c.fittedText(
                Component.literal(progress + " / " + ticks + " t"),
                x + width / 2,
                y + 17,
                width - 6,
                0xffd0e6ed);
        c.fill(x + 3, y + 29, x + width - 3, y + 32, 0xff53696b);
        c.fill(x + 3, y + 29, x + 3 + (width - 6) * progress / ticks, y + 32, GREEN);
    }

    private static Component statusName(Status status) {
        return label("status." + status.name().toLowerCase(Locale.ROOT));
    }

    private static void tank(
            PanelCanvas c, int x, String role, int amount, String fluid, int color) {
        c.fittedText(label(role), x + 6, 28, 32, INK);
        c.fill(x - 1, 38, x + 13, 84, SCREEN);
        WorldScreen.drawCropmatronTank(
                c,
                x,
                39,
                12,
                44,
                amount,
                CropMatronLogic.TANK_CAPACITY_MB,
                WorkshopPlatform.previewFluidId(fluid),
                color,
                0xffd3eef9,
                0xff91b4ba);
    }

    private static void button(
            PanelCanvas c, int x, int y, int width, Component text, boolean hover) {
        c.fill(x, y, x + width, y + 14, INK);
        c.fill(x + 1, y + 1, x + width - 1, y + 13, hover ? 0xff397758 : 0xff526976);
        c.fittedText(text, x + width / 2, y + 3, width - 4, 0xffffffff);
    }

    int actionAt(int x, int y) {
        if (!sorter) return -1;
        if (y >= 56 && y < 70) {
            if (x >= 9 && x < 66) return SeedMachine.FORM;
            if (x >= 68 && x < 117) return SeedMachine.STABLE;
        }
        if (y < 26 || y >= 72 || (y - 26) % 16 >= 14) return -1;
        int row = (y - 26) / 16;
        if (x >= 168 && x < 181) return SeedMachine.LOWER + row;
        if (x >= 202 && x < 215) return SeedMachine.RAISE + row;
        return -1;
    }

    Component tooltipAt(int x, int y) {
        if (x >= 114 && x < 195 && y >= 6 && y < 23)
            return Component.translatable(
                    "gui.mhera.workshop.energy", menu.storedEnergy(), menu.kind.capacity());
        if (x >= 9 && x < 81 && y >= (sorter ? 78 : 70) && y < (sorter ? 113 : 105))
            return statusName(Status.values()[menu.data.get(12)]);
        if (sorter) {
            if (x >= 85 && x < 122 && y >= 19 && y < 35) return label("reference_tip");
            if (x >= 122 && x < 215 && y >= 26 && y < 72) return label("minimum_tip");
            if (actionAt(x, y) == SeedMachine.FORM) return label("form_tip");
            if (actionAt(x, y) == SeedMachine.STABLE) return label("stable_tip");
            if (x >= 84 && x < 142 && y >= 79 && y < 133)
                return label(LANES[(y - 79) / 18] + "_tip");
        } else {
            if (x >= 8 && x < 42 && y >= 25 && y < 43) return label("sample_tip");
            if (y >= 26 && y < 85) {
                if (x >= 151 && x < 180)
                    return WorldScreen.tankTip(
                            "gui.mhera.cropmatron.tank_water",
                            WorkshopPlatform.previewFluidId(CropMatronLogic.WATER_ID),
                            menu.data.get(2));
                if (x >= 186 && x < 216)
                    return WorldScreen.tankTip(
                            "gui.mhera.cropmatron.tank_slurry",
                            WorkshopPlatform.previewFluidId(CropMatronLogic.FERTILIZER_SLURRY_ID),
                            menu.data.get(9));
            }
        }
        return null;
    }
}
