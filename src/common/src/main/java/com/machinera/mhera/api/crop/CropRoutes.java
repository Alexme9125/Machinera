package com.machinera.mhera.api.crop;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Compiled unordered parent pairs. Explicit parent roles affect inheritance, never species. */
public final class CropRoutes {
    private CropRoutes() {}

    /** Mode values persisted on a plot. Order is part of the save format. */
    public enum Role {
        PRODUCTION,
        PRIMARY,
        SECONDARY,
        SEED
    }

    /** Optional observations for hosts with sky, canopy, supplies and marked parents. */
    public interface Site {
        /** Parent role at the given horizontal offset. */
        default Role role(int dx, int dz) {
            return Role.PRODUCTION;
        }

        /** Whether the plot has direct daylight. */
        default boolean daylight() {
            return false;
        }

        /** A leaf cover immediately over the lattice or one block higher. */
        default boolean leaves() {
            return false;
        }

        /** A reserved dose of blaze powder. */
        default boolean primed() {
            return false;
        }

        /** Harvest entitlement of this particular old plant. */
        default boolean oldHarvest() {
            return false;
        }

        /** True near a loaded hot block. */
        default boolean heated() {
            return false;
        }

        /** Number of extra ripe cycles accumulated on the plant. */
        default int reserves() {
            return 0;
        }

        /** Number of supports above the plot. */
        default int height() {
            return 0;
        }
    }

    /** A route names its result and a substrate ID or a special sky condition. */
    public record Branch(String condition, String target) {}

    /** The selected parents and known possibilities are shared by the analyzer and breeding. */
    public record Preview(
            String status, List<PlotSnapshot> parents, List<Branch> choices, Branch result) {
        /** Immutable preview detached from temporary world queries. */
        public Preview {
            parents = List.copyOf(parents);
            choices = List.copyOf(choices);
        }
    }

    private static String pair(String a, String b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    static Map<String, List<Branch>> compile(Map<String, CropDefinition> species) {
        Map<String, List<Branch>> routes = new TreeMap<>();
        for (var child : species.values()) {
            if (!child.data().containsKey("cross")) continue;
            var cross = CropData.object(child.data(), "cross");
            var ids = CropData.strings(cross, "parents");
            if (ids.size() != 2 || ids.get(0).equals(ids.get(1)) || ids.contains(child.id()))
                throw CropData.bad(child.id(), "two different parents");
            ids.forEach(CropData::id);
            String condition = CropData.id(CropData.string(cross, "condition", null));
            var choices =
                    routes.computeIfAbsent(pair(ids.get(0), ids.get(1)), k -> new ArrayList<>());
            if (choices.stream().anyMatch(branch -> branch.condition.equals(condition)))
                throw CropData.bad(child.id(), "unambiguous crossing conditions");
            choices.add(new Branch(condition, child.id()));
        }
        routes.replaceAll((key, branches) -> List.copyOf(branches));
        return Map.copyOf(routes);
    }

    private static Preview waiting(String status, List<PlotSnapshot> parents) {
        return new Preview(status, parents, List.of(), null);
    }

    /** Returns a non-random diagnostic before the player commits materials or waits. */
    public static Preview preview(CropContext ctx) {
        if (!ctx.plot().crossed()) return waiting("lattice", List.of());
        var ordinary = new ArrayList<PlotSnapshot>();
        PlotSnapshot primary = null, secondary = null;
        for (int index = 0; index < 4; index++) {
            var neighbor = ctx.cardinal(index);
            if (neighbor == null || neighbor.speciesId() == null || neighbor.speciesId().isEmpty())
                continue;
            var species = ctx.catalog().species(neighbor.speciesId());
            if (species == null
                    || species.weed()
                    || !ctx.catalog().available(species.id(), neighbor.genome())) continue;
            switch (ctx.site().role(CropContext.dx(index), CropContext.dz(index))) {
                case PRIMARY -> {
                    if (primary != null) return waiting("multiple", List.of());
                    primary = neighbor;
                }
                case SECONDARY -> {
                    if (secondary != null) return waiting("multiple", List.of());
                    secondary = neighbor;
                }
                case PRODUCTION -> ordinary.add(neighbor);
                case SEED -> {}
            }
        }
        var parents = new ArrayList<PlotSnapshot>();
        if (primary != null) parents.add(primary);
        if (secondary != null) parents.add(secondary);
        if (parents.size() < 2) {
            if (parents.size() + ordinary.size() > 2) return waiting("multiple", parents);
            if (primary == null) parents.addAll(0, ordinary);
            else parents.addAll(ordinary);
        }
        if (parents.size() != 2) return waiting("missing", parents);
        for (var p : parents)
            if (!CropEngine.ripe(ctx.catalog(), p)) return waiting("unripe", List.of(p));
        List<PlotSnapshot> ordered = List.copyOf(parents);
        for (var modifier : ctx.catalog().modifiers)
            ordered = List.copyOf(modifier.parents(ctx, ordered));
        if (ordered.size() != 2) return waiting("missing", ordered);
        var a = ordered.get(0);
        var b = ordered.get(1);
        if (a.speciesId().equals(b.speciesId())) {
            if (primary == null
                    && (fixed(a, b, CropLineage.FORM)
                                    && CropLineage.form(a.speciesId(), a.genome())
                                            != CropLineage.form(b.speciesId(), b.genome())
                            || ctx.catalog()
                                            .species(a.speciesId())
                                            .traits()
                                            .contains(CropLineage.FLAVOR)
                                    && fixed(a, b, CropLineage.FLAVOR)
                                    && CropLineage.flavor(a.genome())
                                            != CropLineage.flavor(b.genome())))
                return waiting("primary", ordered);
            return new Preview(
                    "selection", ordered, List.of(), new Branch("mhera:selection", a.speciesId()));
        }
        var choices = ctx.catalog().routes.get(pair(a.speciesId(), b.speciesId()));
        if (choices == null) return waiting("incompatible", ordered);
        Branch chosen = null;
        for (var branch : choices) {
            boolean matches =
                    switch (branch.condition) {
                        case "mhera:daylight" -> ctx.site().daylight() && !ctx.site().leaves();
                        case "mhera:leaves" -> ctx.site().leaves();
                        default -> branch.condition.equals(ctx.environment().substrate());
                    };
            if (!matches) continue;
            if (chosen != null) return waiting("multiple", ordered);
            chosen = branch;
        }
        if (chosen == null) return new Preview("condition", ordered, choices, null);
        if (!ctx.catalog().species(chosen.target).available())
            return waiting("unavailable", ordered);
        if ("mhera:blazereed".equals(chosen.target) && !ctx.site().primed())
            return new Preview("powder", ordered, choices, null);
        return new Preview("ready", ordered, choices, chosen);
    }

    private static boolean fixed(PlotSnapshot a, PlotSnapshot b, String locus) {
        return CropLineage.progress(a.genome(), locus) == CropLineage.GENERATIONS
                && CropLineage.progress(b.genome(), locus) == CropLineage.GENERATIONS;
    }

    static BreedingResult directed(CropContext ctx, CropRandom random) {
        if (!ctx.plot().crossed()) return CropEngine.defaultBreeding(ctx, random);
        var preview = preview(ctx);
        if (preview.result == null) return BreedingResult.NONE;
        boolean triggered = true;
        for (var modifier : ctx.catalog().modifiers) triggered = modifier.trigger(ctx, triggered);
        if (!triggered) return BreedingResult.NONE;
        var offspring = CropEngine.offspring(ctx, preview.parents, preview.result.target, random);
        if (offspring.produced()) ctx.selected(preview);
        return offspring;
    }
}
