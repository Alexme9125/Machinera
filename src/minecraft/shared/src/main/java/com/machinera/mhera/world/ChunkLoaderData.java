package com.machinera.mhera.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.SimpleContainerData;

/**
 * Server readings appended only to loader menus. Container data can be signed 16-bit on the wire.
 */
final class ChunkLoaderData extends SimpleContainerData {
    private static final int HOST_X = 0, HOST_Z = 2, COST = 4, STATE = 6;
    private static final WorldMachine.LoaderState[] STATES = WorldMachine.LoaderState.values();

    ChunkLoaderData() {
        super(7);
    }

    void measure(BlockPos pos, int cost, WorldMachine.LoaderState state) {
        putInt(HOST_X, pos.getX() >> 4);
        putInt(HOST_Z, pos.getZ() >> 4);
        putInt(COST, cost);
        set(STATE, state.ordinal() + 1);
    }

    private void putInt(int index, int value) {
        set(index, value & 0xffff);
        set(index + 1, value >>> 16);
    }

    private int getInt(int index) {
        return (get(index) & 0xffff) | (get(index + 1) << 16);
    }

    int hostX() {
        return getInt(HOST_X);
    }

    int hostZ() {
        return getInt(HOST_Z);
    }

    int cost() {
        return getInt(COST);
    }

    boolean ready() {
        return get(STATE) > 0 && get(STATE) <= STATES.length;
    }

    WorldMachine.LoaderState state() {
        return ready() ? STATES[get(STATE) - 1] : WorldMachine.LoaderState.OFF;
    }
}
