package com.machinera.mhera.world;

import static com.machinera.mhera.world.ChunkLoaderGrid.*;
import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class ChunkLoaderContractTest {
    @Test
    void everyPixelSelectsItsOwnChunkOnBothButtonProtocols() {
        for (int z = 0; z < 144; z++) {
            for (int x = 0; x < 144; x++) {
                int button = buttonAt(LEFT + x, TOP + z);
                int cell = decodeCell(button);
                assertEquals(100 + x / 16 + 9 * (z / 16), button);
                assertEquals(x / 16 - 4, offsetX(cell));
                assertEquals(z / 16 - 4, offsetZ(cell));
                assertEquals(cell, decodeCell((byte) button));
            }
        }
        for (int invalid : new int[] {-156, -129, -75, -1, 0, TOGGLE, 99, 181, 224, 356})
            assertEquals(-1, decodeCell(invalid));
    }

    @Test
    void mapAndSwitchNeverInterceptInventoryClicks() {
        var kind = WorldMachineBlock.Kind.CHUNK_LOADER;
        var layout = WorldLayout.of(kind);
        int mapPixels = 0, switchPixels = 0;
        for (int x = 0; x < layout.width; x++) {
            for (int y = 0; y < layout.height; y++) {
                int button = buttonAt(x, y);
                if (button < 0) continue;
                assertTrue(y < layout.playerY - 1);
                int slot = kind.batterySlot();
                assertTrue(
                        x < layout.x[slot] - 1
                                || x > layout.x[slot] + 16
                                || y < layout.y[slot] - 1
                                || y > layout.y[slot] + 16);
                if (button == TOGGLE) switchPixels++;
                else mapPixels++;
            }
        }
        assertEquals(144 * 144, mapPixels);
        assertEquals(88 * 22, switchPixels);
        assertEquals(TOGGLE, buttonAt(204, 151));
        assertEquals(240_000, kind.capacity());
    }

    @Test
    void signedMenuWordsPreserveFarNegativeCoordinatesCostAndState() {
        var server = new ChunkLoaderData();
        var client = new ChunkLoaderData();
        assertFalse(client.ready());
        for (var state : WorldMachine.LoaderState.values()) {
            server.measure(new BlockPos(-16_777_217, 100, 29_999_999), 100_000, state);
            for (int i = 0; i < server.getCount(); i++) client.set(i, (short) server.get(i));
            assertTrue(client.ready());
            assertEquals(-1_048_577, client.hostX());
            assertEquals(1_874_999, client.hostZ());
            assertEquals(100_000, client.cost());
            assertEquals(state, client.state());
        }
    }
}
