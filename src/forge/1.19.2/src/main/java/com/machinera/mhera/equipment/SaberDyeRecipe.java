package com.machinera.mhera.equipment;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleRecipeSerializer;
import net.minecraft.world.level.Level;

final class SaberDyeRecipe extends CustomRecipe {
    static final RecipeSerializer<SaberDyeRecipe> SERIALIZER =
            new SimpleRecipeSerializer<>(SaberDyeRecipe::new);

    private SaberDyeRecipe(ResourceLocation id) {
        super(id);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public boolean matches(CraftingContainer input, Level level) {
        return !QuantumSaber.dye(input.getContainerSize(), input::getItem).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingContainer input) {
        return QuantumSaber.dye(input.getContainerSize(), input::getItem);
    }

    @Override
    public RecipeSerializer<SaberDyeRecipe> getSerializer() {
        return SERIALIZER;
    }
}
