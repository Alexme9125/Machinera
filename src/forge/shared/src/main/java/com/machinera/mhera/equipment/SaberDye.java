package com.machinera.mhera.equipment;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Forge keeps the optional color flag beside the saber's power switch. */
public final class SaberDye {
    private static final String RED = "mhera_saber_red";

    private SaberDye() {}

    /** Register the native crafting recipe for both Forge versions. */
    public static void install(IEventBus modBus) {
        DeferredRegister<RecipeSerializer<?>> recipes =
                DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, "mhera");
        recipes.register("quantum_saber_dye", () -> SaberDyeRecipe.SERIALIZER);
        recipes.register(modBus);
    }

    static boolean red(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(RED);
    }

    static void setRed(ItemStack stack, boolean red) {
        if (red) stack.getOrCreateTag().putBoolean(RED, true);
        else stack.removeTagKey(RED);
    }
}
