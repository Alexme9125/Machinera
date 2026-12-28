package com.machinera.mhera.equipment;

import com.mojang.serialization.Codec;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** NeoForge stores the dye independently of the switch so a discharged blade keeps its color. */
public final class SaberDye {
    private static Supplier<DataComponentType<Boolean>> red;

    private SaberDye() {}

    /** Register the synchronized color component and native crafting recipe. */
    public static void install(
            IEventBus modBus, DeferredRegister<DataComponentType<?>> components) {
        red =
                components.register(
                        "saber_red",
                        () ->
                                DataComponentType.<Boolean>builder()
                                        .persistent(Codec.BOOL)
                                        .networkSynchronized(ByteBufCodecs.BOOL)
                                        .build());
        DeferredRegister<RecipeSerializer<?>> recipes =
                DeferredRegister.create(Registries.RECIPE_SERIALIZER, "mhera");
        recipes.register("quantum_saber_dye", () -> SaberDyeRecipe.SERIALIZER);
        recipes.register(modBus);
    }

    static boolean red(ItemStack stack) {
        return stack.getOrDefault(red.get(), false);
    }

    static void setRed(ItemStack stack, boolean enabled) {
        if (enabled) stack.set(red.get(), true);
        else stack.remove(red.get());
    }
}
