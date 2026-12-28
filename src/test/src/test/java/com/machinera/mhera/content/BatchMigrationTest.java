package com.machinera.mhera.content;

import static org.junit.jupiter.api.Assertions.*;

import com.machinera.mhera.content.BatchMigration.State;
import com.machinera.mhera.content.ChemicalPoolLogic.ItemView;
import com.machinera.mhera.content.ChemicalPoolLogic.TankView;
import com.machinera.mhera.content.ChemicalReactionRecipe.FluidAmount;
import com.machinera.mhera.content.ChemicalReactionRecipe.ItemIngredient;
import com.machinera.mhera.content.ChemicalReactionRecipe.ItemOutput;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BatchMigrationTest {
    private static ChemicalReactionRecipe reaction(String id, int output, int power) {
        return new ChemicalReactionRecipe(
                id,
                List.of(new FluidAmount("minecraft:water", 1000)),
                List.of(new ItemIngredient("minecraft:sugar", 8)),
                List.of(new FluidAmount("mhera:ethanol", output)),
                List.of(new ItemOutput("mhera:fertilizer", 2)),
                120,
                power,
                List.of(),
                HeatTier.LOW);
    }

    @Test
    void renameKeepsPartialWorkButChangesToPowerOrProductsStartANewBatch() {
        long first = BatchMigration.signature(reaction("demo:old", 160, 32));
        long renamed = BatchMigration.signature(reaction("demo:new", 160, 32));
        long revised = BatchMigration.signature(reaction("demo:old", 161, 32));
        assertEquals(first, renamed);
        assertNotEquals(first, revised);
        assertNotEquals(first, BatchMigration.signature(reaction("demo:old", 160, 33)));
        for (int progress : new int[] {0, 1, 60, 90, 119}) {
            assertEquals(
                    progress,
                    BatchMigration.review(progress, first, renamed, false, false, false)
                            .progress());
            assertEquals(
                    0,
                    BatchMigration.review(progress, first, revised, false, true, false).progress());
            var hold = BatchMigration.review(progress, first, revised, false, true, true);
            assertEquals(progress, hold.progress());
            assertEquals(State.WRONG_INPUT, hold.state());
        }
    }

    @Test
    void legacyProgressCanOnlyContinueWhenItsMeaningIsKnown() {
        assertEquals(90, BatchMigration.review(90, 0, 15, false, true, false).progress());
        assertEquals(0, BatchMigration.review(90, 0, 15, true, false, false).progress());
        assertEquals(State.UNKNOWN, BatchMigration.review(90, 0, 15, false, false, false).state());
        assertEquals(State.READY, BatchMigration.review(0, 0, 15, false, false, false).state());
        assertTrue(State.from(-1).held());
        assertTrue(State.from(999).held());
        for (State state : State.values()) assertSame(state, State.from(state.ordinal()));
    }

    @Test
    void reservationsProtectBothOutputsAndInputsWithoutWritingTheLiveInventory() {
        var recipe = reaction("demo:shared", 160, 32);
        for (int feed : new int[] {1, 2})
            for (int room : new int[] {1, 2}) {
                var intake =
                        new ArrayList<>(
                                List.of(new TankView("minecraft:water", feed * 1000, 8000)));
                var outlets =
                        new ArrayList<>(
                                List.of(new TankView("mhera:ethanol", 8000 - room * 160, 8000)));
                var trays = new ArrayList<>(List.of(new ItemView("minecraft:sugar", feed * 8, 64)));
                var product =
                        new ArrayList<>(
                                List.of(new ItemView("mhera:fertilizer", 64 - room * 2, 64)));
                var first =
                        ChemicalPoolLogic.match(
                                recipe, 1, 1, intake, outlets, trays, product, null, null);
                assertTrue(first.ready());
                BatchMigration.reserve(first, intake, outlets, trays, product);
                var second =
                        ChemicalPoolLogic.match(
                                recipe, 1, 1, intake, outlets, trays, product, null, null);
                assertEquals(feed == 2 && room == 2, second.ready());
                assertEquals((feed - 1) * 1000, intake.get(0).amount());
                assertEquals((feed - 1) * 8, trays.get(0).count());
                assertEquals(8000 - (room - 1) * 160, outlets.get(0).amount());
                assertEquals(64 - (room - 1) * 2, product.get(0).count());
            }
    }
}
