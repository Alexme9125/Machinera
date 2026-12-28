package com.machinera.mhera.api.crop.minecraft;

import com.machinera.mhera.world.BreedingJournal;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Optional ordinary field integration. Providers only preview loaded crops and commit once. */
public final class FieldAccess {
    private FieldAccess() {}

    /** Non-destructive preview for an ordinary field, including replanting costs. */
    @FunctionalInterface
    public interface Handler {
        /** Returns an empty result for protected, unripe or unsupported fields. */
        Optional<CropAccess.Plan> harvest(ServerLevel level, BlockPos pos);
    }

    private static volatile Handler handler;

    /** Optional decorator for a new produce stack from a crop stick, including machine harvests. */
    @FunctionalInterface
    public interface FlavorHandler {
        /** Add the species' selected flavor in place without changing the item or count. */
        void apply(String speciesId, int flavor, ItemStack stack);
    }

    private static volatile FlavorHandler flavorHandler;

    /** Connects the optional harvest decorator during common initialization. */
    public static void registerFlavor(FlavorHandler provider) {
        flavorHandler = Objects.requireNonNull(provider);
    }

    /** Passes only the selected flavor to a freshly created stack, never the entire genome. */
    public static void applyFlavor(String speciesId, int flavor, ItemStack stack) {
        var provider = flavorHandler;
        if (provider != null && (flavor == 1 || flavor == 2))
            provider.apply(speciesId, flavor, stack);
    }

    /** Connects the optional field provider during common initialization. */
    public static void register(Handler provider) {
        handler = Objects.requireNonNull(provider);
    }

    /** Caller must reserve all outputs and power before committing. */
    public static Optional<CropAccess.Plan> planHarvest(ServerLevel level, BlockPos pos) {
        Handler provider = handler;
        if (provider == null || !level.getServer().isSameThread() || !level.hasChunkAt(pos))
            return Optional.empty();
        return provider.harvest(level, pos);
    }

    /** Records the completed pollination and its environment for the observing player. */
    public static void record(
            Player player, String motherId, String pollenId, String condition, String childId) {
        BreedingJournal.record(player, motherId, pollenId, condition, childId);
    }
}
