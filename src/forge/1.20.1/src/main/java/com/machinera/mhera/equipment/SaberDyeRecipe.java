package com.machinera.mhera.equipment;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;

final class SaberDyeRecipe extends CustomRecipe {
    static final RecipeSerializer<SaberDyeRecipe> SERIALIZER =
            new SimpleCraftingRecipeSerializer<>(SaberDyeRecipe::new);

    private SaberDyeRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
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
    public ItemStack assemble(CraftingContainer input, RegistryAccess access) {
        return QuantumSaber.dye(input.getContainerSize(), input::getItem);
    }

    @Override
    public RecipeSerializer<SaberDyeRecipe> getSerializer() {
        return SERIALIZER;
    }
}
