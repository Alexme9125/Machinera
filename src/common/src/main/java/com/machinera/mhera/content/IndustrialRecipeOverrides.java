package com.machinera.mhera.content;

import com.machinera.mhera.api.ExtensionRegistration;
import com.machinera.mhera.industrial.WorkshopRecipe;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;

/**
 * Optional addon transformations of shipped defaults. Rules run during catalogue construction,
 * never while matching slots. A rule returns the original recipe, a replacement with the same
 * identity, or null to retire an entry. Server-authored resources always take precedence.
 */
public final class IndustrialRecipeOverrides {
    private record Rules(
            UnaryOperator<ChemicalReactionRecipe> pool,
            BiFunction<String, WorkshopRecipe, WorkshopRecipe> workshop,
            Map<String, String> hints,
            Set<String> retired) {}

    private static final Map<String, Rules> REGISTRATIONS = new LinkedHashMap<>();
    private static volatile Map<String, Rules> active = Map.of();

    private record ServerPolicy(Set<String> explicit, Set<String> disabled) {}

    private static volatile ServerPolicy server = new ServerPolicy(Set.of(), Set.of());

    private IndustrialRecipeOverrides() {}

    /** Registers a named, replaceable set of default transformations during extension setup. */
    public static synchronized void install(
            String owner,
            UnaryOperator<ChemicalReactionRecipe> pool,
            BiFunction<String, WorkshopRecipe, WorkshopRecipe> workshop,
            Map<String, String> hints,
            Set<String> retired) {
        if (owner == null || owner.isBlank())
            throw new IllegalArgumentException("Missing recipe override owner");
        Rules rules =
                new Rules(
                        Objects.requireNonNull(pool),
                        Objects.requireNonNull(workshop),
                        Map.copyOf(hints),
                        Set.copyOf(retired));
        ExtensionRegistration.beforeChange(
                IndustrialRecipeOverrides.class,
                REGISTRATIONS,
                owner,
                v -> v,
                IndustrialRecipeOverrides::publish);
        var old = REGISTRATIONS.put(owner, rules);
        var previous = active;
        try {
            publish();
        } catch (RuntimeException failure) {
            if (old == null) REGISTRATIONS.remove(owner);
            else REGISTRATIONS.put(owner, old);
            active = previous;
            throw failure;
        }
    }

    private static void publish() {
        active = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(REGISTRATIONS));
        ChemicalReactionRecipes.refreshOverrides();
    }

    /** IDs for which a server pack explicitly provided the winning resource, even if identical. */
    public static void serverOverrides(Set<String> ids) {
        serverOverrides(ids, Set.of());
    }

    /** Marks server-authored replacements and intentional deletions in one snapshot. */
    public static void serverOverrides(Set<String> ids, Set<String> disabled) {
        server = new ServerPolicy(Set.copyOf(ids), Set.copyOf(disabled));
    }

    /** Whether any addon has installed a default recipe layer. */
    public static boolean active() {
        return !active.isEmpty();
    }

    /** Whether this ID was retired by an installed addon for this server. */
    public static boolean retired(String id) {
        if (id == null) return false;
        if (server.disabled().contains(id)) return true;
        if (server.explicit().contains(id)) return false;
        for (var rule : active.values()) if (rule.retired().contains(id)) return true;
        return false;
    }

    /** Translation key explaining the new process, or empty for unchanged entries. */
    public static String hint(String id) {
        if (id == null || server.explicit().contains(id)) return "";
        for (var rule : active.values()) {
            var value = rule.hints().get(id);
            if (value != null) return value;
        }
        return "";
    }

    /** Whether a pre-signature save with this ID requires revalidation. */
    public static boolean changed(String id) {
        return !hint(id).isEmpty() || retired(id);
    }

    static ChemicalReactionRecipe apply(ChemicalReactionRecipe original) {
        var policy = server;
        if (policy.disabled().contains(original.id())) return null;
        if (policy.explicit().contains(original.id())) return original;
        ChemicalReactionRecipe result = original;
        for (var rule : active.values()) {
            result = rule.pool().apply(result);
            if (result == null) break;
            if (!original.id().equals(result.id()))
                throw new IllegalArgumentException(original.id());
        }
        return result;
    }

    /** Applies workshop changes before caching the shared machine and viewer list. */
    public static WorkshopRecipe workshop(String machine, WorkshopRecipe original) {
        var policy = server;
        if (policy.disabled().contains(original.id())) return null;
        if (policy.explicit().contains(original.id())) return original;
        WorkshopRecipe result = original;
        for (var rule : active.values()) {
            result = rule.workshop().apply(machine, result);
            if (result == null) break;
            if (!original.id().equals(result.id()))
                throw new IllegalArgumentException(original.id());
        }
        return result;
    }

    static synchronized void resetForTest() {
        REGISTRATIONS.clear();
        serverOverrides(Set.of());
        publish();
    }
}
