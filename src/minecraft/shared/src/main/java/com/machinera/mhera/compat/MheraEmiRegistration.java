package com.machinera.mhera.compat;

import com.machinera.mhera.compat.MheraEmiPlugin.MheraMachineEmiRecipe;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.stack.EmiStack;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;

/** Client-only lifecycle shared by the loader-specific EMI drawing adapters. */
final class MheraEmiRegistration {
    private MheraEmiRegistration() {}

    static void register(EmiRegistry registry) {
        // EMI registers plugins on a worker. The live item registry can be rebound during
        // disconnect, and EMI's tag lookup also consults Minecraft.level. Read both together
        // on the client thread, then let EMI consume only prepared entries on its own thread.
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null) return;
        var snapshot =
                client.isSameThread()
                        ? prepare()
                        : client.submit(() -> client.level == level ? prepare() : null)
                                .orTimeout(10, TimeUnit.SECONDS)
                                .join();
        if (snapshot == null || client.level != level) return;
        registry.addGenericExclusionArea(new DeviceEmiAreas());
        // EMI reconstructs this registry on reload. Evaluate the live tag snapshot in the filter.
        registry.removeEmiStacks(
                stack ->
                        stack.getId() != null
                                && !com.machinera.mhera.content.CompatMaterialVisibility.current()
                                        .visible(stack.getId().toString()));
        for (var group : snapshot.groups()) {
            registry.addCategory(group.category());
            for (var station : group.stations()) registry.addWorkstation(group.category(), station);
            for (var recipe : group.recipes()) registry.addRecipe(recipe);
        }
        for (var station : snapshot.furnaces())
            registry.addWorkstation(VanillaEmiRecipeCategories.SMELTING, station);
    }

    private record Section(
            EmiRecipeCategory category,
            List<EmiStack> stations,
            List<MheraMachineEmiRecipe> recipes) {}

    private record Snapshot(List<Section> groups, List<EmiStack> furnaces) {}

    private static Snapshot prepare() {
        var all = MheraRecipeCatalog.buildAll();
        var groups = new ArrayList<Section>();
        for (var spec : MheraRecipeCatalog.CATEGORIES) {
            var category = MheraEmiPlugin.createCategory(spec);
            var stations = MheraRecipeCatalog.catalysts(spec).stream().map(EmiStack::of).toList();
            var recipes =
                    all.getOrDefault(spec, List.of()).stream()
                            .map(row -> new MheraMachineEmiRecipe(category, row))
                            .toList();
            groups.add(new Section(category, stations, recipes));
        }
        return new Snapshot(
                List.copyOf(groups),
                MheraRecipeCatalog.smeltingCatalysts().stream().map(EmiStack::of).toList());
    }
}
