package com.machinera.mhera.content;

import static com.machinera.mhera.content.SeedMachineLogic.productionStatus;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.machinera.mhera.api.crop.CropGenome;
import com.machinera.mhera.content.SeedMachineLogic.Filter;
import com.machinera.mhera.content.SeedMachineLogic.Lane;
import com.machinera.mhera.content.SeedMachineLogic.Status;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SeedMachineLogicTest {
    private static final String GRAPE = "cvera:grape";

    private static CropGenome specimen(int growth, int gain, int form, int steps) {
        return new CropGenome(
                Map.of(
                        "mhera:growth",
                        Integer.toString(growth),
                        "mhera:gain",
                        Integer.toString(gain),
                        "mhera:resistance",
                        "7",
                        "mhera:form",
                        Integer.toString(form),
                        "mhera:growth_steps",
                        "3",
                        "mhera:gain_steps",
                        "3",
                        "mhera:resistance_steps",
                        "3",
                        "mhera:form_steps",
                        Integer.toString(steps)));
    }

    @Test
    void allFourBagsRemainAvailableAndTheReferenceControlsSpecies() {
        var filter = new Filter(3, 4, 7, 1, true);
        var bags =
                List.of(
                        specimen(3, 4, 1, 3),
                        specimen(4, 5, 1, 3),
                        specimen(4, 5, 2, 3),
                        specimen(4, 5, 1, 1));
        assertEquals(
                List.of(Lane.SELECTED, Lane.SELECTED, Lane.RESERVE, Lane.NOVEL),
                bags.stream().map(g -> filter.classify(GRAPE, GRAPE, g)).toList());
        assertEquals(Lane.RESERVE, filter.classify(GRAPE, "mhera:sticky_reed", bags.get(0)));
        assertEquals(Lane.SELECTED, filter.classify("", "mhera:sticky_reed", bags.get(0)));
        assertEquals(Lane.RESERVE, filter.classify("", GRAPE, specimen(2, 7, 1, 3)));
        assertEquals(Lane.RESERVE, filter.classify("", GRAPE, specimen(4, 3, 1, 3)));
        assertEquals(Lane.RESERVE, filter.classify("", GRAPE, specimen(4, 4, 1, 2)));
    }

    @Test
    void explicitSpecializationCanSelectEvenTheFirstOccurrence() {
        var first = specimen(4, 4, 2, 1);
        assertEquals(Lane.NOVEL, new Filter(0, 0, 0, 0, false).classify("", GRAPE, first));
        assertEquals(Lane.SELECTED, new Filter(0, 0, 0, 2, false).classify("", GRAPE, first));
        assertEquals(new Filter(31, 0, 31, 2, true), new Filter(32, -19, 96, 27, true));
    }

    @Test
    void productionRequiresStableSpecializationAndTheEntireFluidBatch() {
        var stable = specimen(8, 6, 1, 3);
        assertEquals(
                Status.UNSTABLE,
                productionStatus(GRAPE, specimen(8, 6, 1, 2), 1000, 400, true, true));
        assertEquals(Status.FULL, productionStatus(GRAPE, stable, 1000, 400, true, false));
        assertEquals(Status.NO_WATER, productionStatus(GRAPE, stable, 999, 400, true, true));
        assertEquals(Status.NO_SLURRY, productionStatus(GRAPE, stable, 1000, 399, true, true));
        assertEquals(Status.NO_POWER, productionStatus(GRAPE, stable, 1000, 400, false, true));
        assertEquals(Status.PRODUCING, productionStatus(GRAPE, stable, 1000, 400, true, true));
        assertEquals(16384, SeedMachineLogic.FE_PER_TICK * SeedMachineLogic.TICKS);
        assertEquals(
                CreativeCategory.forItem("crop_harvester"),
                CreativeCategory.forItem("seed_sorter"));
        assertEquals(
                CreativeCategory.forItem("cropmatron"), CreativeCategory.forItem("seed_producer"));
    }
}
