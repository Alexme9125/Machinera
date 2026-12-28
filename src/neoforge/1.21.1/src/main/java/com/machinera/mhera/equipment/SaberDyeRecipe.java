package com.machinera.mhera.equipment;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;

final class SaberDyeRecipe extends CustomRecipe {
    static final RecipeSerializer<SaberDyeRecipe> SERIALIZER =
            new SimpleCraftingRecipeSerializer<>(SaberDyeRecipe::new);

    private SaberDyeRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !QuantumSaber.dye(input.size(), input::getItem).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider lookup) {
        return QuantumSaber.dye(input.size(), input::getItem);
    }

    @Override
    public RecipeSerializer<SaberDyeRecipe> getSerializer() {
        return SERIALIZER;
    }
}
