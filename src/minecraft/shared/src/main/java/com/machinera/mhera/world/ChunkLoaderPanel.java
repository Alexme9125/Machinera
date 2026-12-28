package com.machinera.mhera.world;

import static com.machinera.mhera.world.ChunkLoaderGrid.*;

import com.machinera.mhera.gui.DeviceAccessMenu;
import com.machinera.mhera.gui.PanelCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** The selection remains visible even while redstone or insufficient power suspends loading. */
final class ChunkLoaderPanel {
    private static final int INK = 0xff263340, EDGE = 0xff142230, LIGHT = 0xffdce6ee;
    private static final int HOST = 0xff65f4ff, TARGET = 0xffffcf54, WHITE = 0xfff1f8ff;
    private static final int CENTER = SWITCH_X + SWITCH_WIDTH / 2;
    private final WorldMenu menu;
    private final ChunkLoaderMap map = new ChunkLoaderMap();

    ChunkLoaderPanel(WorldMenu menu) {
        this.menu = menu;
    }

    void release() {
        map.release();
    }

    void draw(PanelCanvas c, Component title, int mouseX, int mouseY) {
        var l = menu.layout;
        int hover = cellAt(mouseX, mouseY);
        c.frame(0, 0, l.width, l.height);
        drawMap(c, hover);
        // Keep the pointer's whole neighbourhood visible while comparing target chunks.
        if (hover >= 0 && menu.loader.ready()) {
            int dx = offsetX(hover), dz = offsetZ(hover);
            c.fittedText(
                    label(
                            map.known(hover) ? "cell" : "unknown",
                            menu.loader.hostX() + dx,
                            menu.loader.hostZ() + dz,
                            dx,
                            dz),
                    148,
                    6,
                    196,
                    INK);
        } else {
            c.text(title, l.width / 2, 6, INK, true);
        }
        c.fill(12, 7, 13, 15, INK);
        c.fill(11, 8, 14, 10, INK);
        c.fill(10, 10, 15, 11, INK);
        c.text(Component.translatable("gui.mhera.access.world.north"), 19, 6, INK, false);
        drawReadings(c);
        drawPower(c);
        drawSwitch(c, onSwitch(mouseX, mouseY));
        c.fill(6, 164, l.width - 6, 165, 0xff677789);
        c.fill(6, 165, l.width - 6, 166, LIGHT);
        c.inventory(l.playerX, l.playerY, l.hotbarY);
    }

    private void drawMap(PanelCanvas c, int hover) {
        c.fill(LEFT - 2, TOP - 2, LEFT + SIZE + 2, TOP + SIZE + 2, LIGHT);
        c.fill(LEFT - 2, TOP - 2, LEFT + SIZE + 1, TOP + SIZE + 1, 0xff526173);
        c.fill(LEFT - 1, TOP - 1, LEFT + SIZE + 1, TOP + SIZE + 1, EDGE);
        map.draw(c, menu.loader);
        for (int i = CELL; i < SIZE; i += CELL) {
            c.fill(LEFT + i, TOP, LEFT + i + 1, TOP + SIZE, 0x86091420);
            c.fill(LEFT, TOP + i, LEFT + SIZE, TOP + i + 1, 0x86091420);
        }
        if (!menu.loader.ready()) return;
        if (hover >= 0) {
            int x = LEFT + hover % SIDE * CELL, y = TOP + hover / SIDE * CELL;
            c.fill(x, y, x + CELL, y + CELL, 0x40ffffff);
            outline(c, x, y, CELL, WHITE);
        }
        int x = LEFT + menu.targetColumn() * CELL, y = TOP + menu.targetRow() * CELL;
        outline(c, x, y, CELL, EDGE);
        outline(c, x + 1, y + 1, CELL - 2, TARGET);
        outline(c, x + 2, y + 2, CELL - 4, TARGET);
        hostMark(c, LEFT + SIZE / 2, TOP + SIZE / 2);
    }

    private static void outline(PanelCanvas c, int x, int y, int size, int color) {
        c.fill(x, y, x + size, y + 1, color);
        c.fill(x, y + size - 1, x + size, y + size, color);
        c.fill(x, y, x + 1, y + size, color);
        c.fill(x + size - 1, y, x + size, y + size, color);
    }

    private static void hostMark(PanelCanvas c, int x, int y) {
        c.fill(x - 5, y - 2, x + 5, y + 2, EDGE);
        c.fill(x - 2, y - 5, x + 2, y + 5, EDGE);
        c.fill(x - 4, y - 1, x + 4, y + 1, HOST);
        c.fill(x - 1, y - 4, x + 1, y + 4, HOST);
    }

    private void drawReadings(PanelCanvas c) {
        var data = menu.loader;
        c.fill(159, 17, 249, 110, LIGHT);
        c.fill(159, 17, 248, 109, 0xff465669);
        c.fill(160, 18, 248, 109, 0xff101c28);
        if (!data.ready()) return;
        int x = data.hostX(), z = data.hostZ();
        hostMark(c, 169, 27);
        coordinates(c, "host", 23, x, z, HOST);
        c.fill(164, 46, 244, 47, 0xff364c60);
        outline(c, 165, 53, 8, TARGET);
        coordinates(
                c,
                "target",
                53,
                x + menu.targetColumn() - RADIUS,
                z + menu.targetRow() - RADIUS,
                TARGET);
        c.fill(164, 76, 244, 77, 0xff364c60);
        var state = data.state();
        int color =
                switch (state) {
                    case RUNNING -> 0xff87f6a5;
                    case REDSTONE -> 0xffff9987;
                    case NO_POWER -> 0xffffc178;
                    case OFF -> 0xffadbdcb;
                };
        c.fill(166, 84, 172, 90, color);
        c.fill(167, 85, 171, 86, WHITE);
        c.fittedText(label(state.name().toLowerCase(java.util.Locale.ROOT)), 209, 83, 68, color);
        int draw = state == WorldMachine.LoaderState.RUNNING ? data.cost() : 0;
        c.fittedText(Component.literal(draw + " FE/t"), CENTER, 96, 82, LIGHT);
    }

    private static void coordinates(PanelCanvas c, String name, int y, int x, int z, int color) {
        c.fittedText(label(name), 209, y, 68, color);
        c.fittedText(Component.literal("X " + x + "   Z " + z), CENTER, y + 12, 82, WHITE);
    }

    private void drawPower(PanelCanvas c) {
        int slot = menu.kind.batterySlot();
        int x = menu.layout.x[slot], y = menu.layout.y[slot];
        c.slot(x, y);
        c.blit("common", x + 2, y + 1, 100, 64, 12, 14);
        int energy = menu.storedEnergy();
        c.fittedText(Component.literal(energy + " FE"), 215, 115, 66, INK);
        c.fill(182, 126, 248, 133, EDGE);
        int width = Math.min(64, (int) Math.ceil(64.0 * energy / menu.kind.capacity()));
        if (width > 0) {
            c.fill(183, 127, 183 + width, 132, 0xff18afca);
            c.fill(183, 127, 183 + width, 128, HOST);
        }
        for (int i = 8; i < 64; i += 8) c.fill(182 + i, 127, 183 + i, 132, EDGE);
    }

    private void drawSwitch(PanelCanvas c, boolean hot) {
        boolean on = menu.loaderEnabled();
        c.blit(
                "side_access",
                SWITCH_X,
                SWITCH_Y,
                on ? 88 : 0,
                96,
                SWITCH_WIDTH,
                SWITCH_HEIGHT,
                256,
                128);
        if (hot && editable()) c.fill(161, 141, 247, 161, 0x30ffffff);
        c.fittedText(label(on ? "enabled" : "disabled"), 193, 147, 58, on ? WHITE : INK);
        c.fill(225, 146, 242, 156, EDGE);
        int left = on ? 234 : 226;
        c.fill(left, 147, left + 7, 155, on ? HOST : LIGHT);
        if (!editable()) c.fill(160, 140, 248, 162, 0x80253543);
    }

    private boolean editable() {
        return menu.loader.ready() && DeviceAccessMenu.accessEditable(menu.accessData());
    }

    int actionAt(int x, int y) {
        if (!editable() || !menu.getCarried().isEmpty()) return -1;
        int action = buttonAt(x, y);
        if (action >= 0)
            Minecraft.getInstance()
                    .getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return action;
    }

    Component tooltipAt(int x, int y) {
        if (!menu.loader.ready()) return null;
        if (onSwitch(x, y)) {
            if (!editable()) return label("readonly");
            return label(menu.loaderEnabled() ? "disable" : "enable");
        }
        if (x >= 160 && x < 248 && y >= 77 && y < 109) return label("cost", menu.loader.cost());
        if (y >= 114 && y < 134) {
            if (x >= 160 && x < 178)
                return Component.translatable("gui.mhera.workshop.slot.discharge");
            if (x >= 182 && x < 248)
                return Component.translatable(
                        "gui.mhera.workshop.energy", menu.storedEnergy(), menu.kind.capacity());
        }
        return null;
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("gui.mhera.chunk_loader." + key, args);
    }
}
