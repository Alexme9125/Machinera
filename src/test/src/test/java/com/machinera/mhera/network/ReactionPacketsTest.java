package com.machinera.mhera.network;

import static org.junit.jupiter.api.Assertions.*;

import com.machinera.mhera.content.ChemicalReactionRecipe;
import com.machinera.mhera.content.ChemicalReactionRecipes;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ReactionPacketsTest {
    private static List<ChemicalReactionRecipe> fixture() {
        var seed = ChemicalReactionRecipes.builtin();
        return IntStream.range(0, 700)
                .mapToObj(
                        i -> {
                            var row = seed.get(i % seed.size());
                            return new ChemicalReactionRecipe(
                                    "demo:pool/" + i,
                                    row.fluidInputs(),
                                    row.itemInputs(),
                                    row.fluidOutputs(),
                                    row.itemOutputs(),
                                    row.duration(),
                                    row.energyPerTick(),
                                    List.of("demo"),
                                    row.heatTier());
                        })
                .toList();
    }

    private static ReactionPackets.Fragment packet(byte[] bytes) {
        return ReactionPackets.CATALOG.codec().decode(ByteBuffer.wrap(bytes));
    }

    @Test
    void reassemblesLargeCatalogOnlyAfterTheLastFrame() {
        var all = fixture();
        var revision = ChemicalReactionRecipes.revision(all);
        var frames = ReactionPackets.encode(revision, all);
        assertTrue(frames.size() > 1);
        var receiver = new ReactionPackets.Receiver();
        for (int i = 0; i < frames.size(); i++) {
            byte[] frame = frames.get(i);
            assertTrue(frame.length <= ReactionPackets.CATALOG.maxFrameBytes());
            var current = packet(frame);
            var result = receiver.receive(current);
            if (i + 1 < frames.size()) assertNull(result);
            else {
                assertEquals(all, result);
                assertEquals(revision, ChemicalReactionRecipes.revision(result));
            }
        }
        assertNotEquals(revision, ChemicalReactionRecipes.revision(all.subList(1, all.size())));
    }

    @Test
    void dropOutOfOrderTruncatedDuplicatedAndOverBudgetUpdates() {
        var entries = fixture();
        var frames = ReactionPackets.encode(1234L, entries);
        var receiver = new ReactionPackets.Receiver();
        assertThrows(IllegalArgumentException.class, () -> receiver.receive(packet(frames.get(1))));
        assertNull(receiver.receive(packet(frames.get(0))));
        var mismatched = ReactionPackets.encode(4321L, entries);
        assertThrows(
                IllegalArgumentException.class, () -> receiver.receive(packet(mismatched.get(1))));
        assertThrows(IllegalArgumentException.class, () -> packet(new byte[10]));
        assertThrows(IllegalArgumentException.class, () -> packet(new byte[65536]));
        var dup = ReactionPackets.encode(1L, List.of(entries.get(0), entries.get(0)));
        assertThrows(IllegalArgumentException.class, () -> receiver.receive(packet(dup.get(0))));
        var one = ReactionPackets.encode(2L, List.of(entries.get(0))).get(0);
        assertThrows(
                IllegalArgumentException.class,
                () -> receiver.receive(packet(java.util.Arrays.copyOf(one, one.length - 1))));
        assertEquals(List.of(entries.get(0)), receiver.receive(packet(one)));
    }

    @Test
    void namedSelectionIsBoundToTheContainerLaneAndSnapshot() {
        var codec = ReactionPackets.SELECT.codec();
        for (String id : List.of("", "mhera:chemical_reaction/steel_pickling")) {
            var choice = new ReactionPackets.Choice(-1L, 99, 1, id);
            assertEquals(choice, codec.decode(ByteBuffer.wrap(codec.encode(choice))));
        }
        assertThrows(
                IllegalArgumentException.class, () -> new ReactionPackets.Choice(0L, -1, 0, ""));
        assertThrows(
                IllegalArgumentException.class, () -> new ReactionPackets.Choice(0L, 3, 2, ""));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ReactionPackets.Choice(0L, 3, 1, "not a registry key"));
        assertThrows(
                IllegalArgumentException.class, () -> codec.decode(ByteBuffer.wrap(new byte[16])));
    }
}
