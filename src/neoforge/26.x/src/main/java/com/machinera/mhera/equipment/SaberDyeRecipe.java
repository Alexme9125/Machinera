package com.machinera.mhera.equipment;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

final class SaberDyeRecipe extends CustomRecipe {
    private static final SaberDyeRecipe INSTANCE = new SaberDyeRecipe();
    static final RecipeSerializer<SaberDyeRecipe> SERIALIZER =
            new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !QuantumSaber.dye(input.size(), input::getItem).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        return QuantumSaber.dye(input.size(), input::getItem);
    }

    @Override
    public RecipeSerializer<SaberDyeRecipe> getSerializer() {
        return SERIALIZER;
    }
}
