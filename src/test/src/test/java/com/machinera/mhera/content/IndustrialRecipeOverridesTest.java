package com.machinera.mhera.content;

import static org.junit.jupiter.api.Assertions.*;

import com.machinera.mhera.industrial.WorkshopRecipe;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class IndustrialRecipeOverridesTest {
    private static final String ACID = "mhera:chemical_reaction/steel_pickling";
    private static final String SUGAR = "mhera:chemical_reaction/sugar_fermentation";
    private static final String OVEN = "blast_furnace/iron_ingot_air_to_steel_ingot";

    @AfterEach
    void restore() {
        ChemicalReactionRecipes.clearRemote();
        IndustrialRecipeOverrides.resetForTest();
        ChemicalReactionRecipes.clearAddons();
        ChemicalReactionRecipes.resetToBuiltin();
    }

    private static void register() {
        IndustrialRecipeOverrides.install(
                "test",
                r -> {
                    if (ACID.equals(r.id())) return null;
                    if (!SUGAR.equals(r.id())) return r;
                    return new ChemicalReactionRecipe(
                            r.id(),
                            r.fluidInputs(),
                            r.itemInputs(),
                            r.fluidOutputs(),
                            r.itemOutputs(),
                            725,
                            r.energyPerTick(),
                            r.requiredMods(),
                            r.heatTier());
                },
                (machine, r) -> r.id().equals(OVEN) ? null : r,
                Map.of(ACID, "hint.rolling", SUGAR, "hint.fermentation"),
                Set.of(ACID, OVEN));
    }

    @Test
    void explicitlySuppliedDefaultsWinEvenWhenByteIdentical() {
        var original = ChemicalReactionRecipes.all();
        var acid = ChemicalReactionRecipes.byId(ACID);
        var sugar = ChemicalReactionRecipes.byId(SUGAR);
        var oven = new WorkshopRecipe(OVEN, List.of(), List.of());
        assertNotNull(sugar);
        assertNotNull(acid);
        assertFalse(IndustrialRecipeOverrides.active());
        register();
        assertEquals(original.size() - 1, ChemicalReactionRecipes.all().size());
        assertEquals(-1, ChemicalReactionRecipes.indexOf(ACID));
        assertEquals("hint.rolling", IndustrialRecipeOverrides.hint(ACID));
        assertNull(IndustrialRecipeOverrides.workshop("blast_furnace", oven));
        assertEquals(725, ChemicalReactionRecipes.byId(SUGAR).duration());
        var sig = ChemicalReactionRecipes.revision();
        ChemicalReactionRecipes.applyDatapack(original);
        assertEquals(sig, ChemicalReactionRecipes.revision());
        IndustrialRecipeOverrides.serverOverrides(Set.of(ACID, OVEN, SUGAR));
        ChemicalReactionRecipes.applyDatapack(List.of(acid, sugar));
        assertEquals(original, ChemicalReactionRecipes.all());
        assertFalse(IndustrialRecipeOverrides.changed(ACID));
        assertSame(oven, IndustrialRecipeOverrides.workshop("blast_furnace", oven));
        IndustrialRecipeOverrides.serverOverrides(Set.of(SUGAR), Set.of(SUGAR));
        ChemicalReactionRecipes.applyDatapack(List.of());
        assertNull(ChemicalReactionRecipes.byId(SUGAR));
        assertTrue(IndustrialRecipeOverrides.retired(SUGAR));
        assertNull(ChemicalReactionRecipes.byId(ACID));
        restore();
        assertEquals(original, ChemicalReactionRecipes.all());
    }

    @Test
    void invalidRuleLeavesThePreviousSnapshotIntact() {
        register();
        var before = ChemicalReactionRecipes.all();
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        IndustrialRecipeOverrides.install(
                                "broken",
                                x -> ChemicalReactionRecipes.byId(SUGAR),
                                (m, r) -> r,
                                Map.of(),
                                Set.of()));
        assertSame(before, ChemicalReactionRecipes.all());
        ChemicalReactionRecipes.applyDatapack(List.of());
        assertEquals(before, ChemicalReactionRecipes.all());
        assertTrue(IndustrialRecipeOverrides.retired(ACID));
    }

    @Test
    void remoteConnectionIsAtomicAndCanBeDiscarded() {
        var before = ChemicalReactionRecipes.all();
        var original = ChemicalReactionRecipes.revision();
        var remote = List.of(before.get(1), before.get(0));
        ChemicalReactionRecipes.useRemote(remote);
        assertEquals(remote, ChemicalReactionRecipes.all());
        assertEquals(0, ChemicalReactionRecipes.indexOf(before.get(1).id()));
        assertSame(before.get(0), ChemicalReactionRecipes.at(1));
        assertNotEquals(original, ChemicalReactionRecipes.revision());
        assertNotEquals(
                ChemicalReactionRecipes.revision(before.subList(0, 2)),
                ChemicalReactionRecipes.revision());
        assertThrows(
                IllegalArgumentException.class,
                () -> ChemicalReactionRecipes.useRemote(List.of(before.get(0), before.get(0))));
        assertEquals(remote, ChemicalReactionRecipes.all());
        ChemicalReactionRecipes.clearRemote();
        assertSame(before, ChemicalReactionRecipes.all());
        assertEquals(original, ChemicalReactionRecipes.revision());
    }
}
