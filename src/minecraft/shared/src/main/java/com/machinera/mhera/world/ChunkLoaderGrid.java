package com.machinera.mhera.world;

/** North is up. The same row-major cells drive the map, pointer and container buttons. */
final class ChunkLoaderGrid {
    static final int RADIUS = 4;
    static final int SIDE = 2 * RADIUS + 1;
    static final int CELL = 16;
    static final int SIZE = CELL * SIDE;
    static final int LEFT = 9;
    static final int TOP = 18;
    static final int TOGGLE = 22;
    static final int SWITCH_X = 160, SWITCH_Y = 140, SWITCH_WIDTH = 88, SWITCH_HEIGHT = 22;
    private static final int FIRST_CELL = 100;

    private ChunkLoaderGrid() {}

    static int clampOffset(int offset) {
        return Math.max(-RADIUS, Math.min(RADIUS, offset));
    }

    static int cellAt(int x, int y) {
        if (x < LEFT || y < TOP || x >= LEFT + SIZE || y >= TOP + SIZE) return -1;
        return (x - LEFT) / CELL + SIDE * ((y - TOP) / CELL);
    }

    static boolean onSwitch(int x, int y) {
        return x >= SWITCH_X
                && x < SWITCH_X + SWITCH_WIDTH
                && y >= SWITCH_Y
                && y < SWITCH_Y + SWITCH_HEIGHT;
    }

    static int buttonAt(int x, int y) {
        if (onSwitch(x, y)) return TOGGLE;
        int cell = cellAt(x, y);
        return cell < 0 ? -1 : FIRST_CELL + cell;
    }

    static int decodeCell(int button) {
        // Legacy Forge reads the container button as a signed byte.
        if (button >= Byte.MIN_VALUE && button < 0) button += 256;
        return button >= FIRST_CELL && button < FIRST_CELL + SIDE * SIDE ? button - FIRST_CELL : -1;
    }

    static int offsetX(int cell) {
        return cell % SIDE - RADIUS;
    }

    static int offsetZ(int cell) {
        return cell / SIDE - RADIUS;
    }
}
