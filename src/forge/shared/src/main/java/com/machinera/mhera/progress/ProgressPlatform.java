package com.machinera.mhera.progress;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** Resolves the currently loaded native advancement, including after datapack reloads. */
final class ProgressPlatform {
    private ProgressPlatform() {}

    static void poweredToolHit(ServerPlayer player, ItemStack tool) {
        var item = ForgeRegistries.ITEMS.getKey(tool.getItem());
        if (item == null || !item.getNamespace().equals("mhera")) return;
        award(player, "industry/tools/powered_hit", "hit_" + item.getPath());
    }

    static void award(ServerPlayer player, String path, String criterion) {
        var server = player.getServer();
        if (server == null) return;
        var advancement =
                server.getAdvancements().getAdvancement(new ResourceLocation("mhera", path));
        if (advancement == null) return;
        if (advancement.getCriteria().containsKey(criterion)) {
            player.getAdvancements().award(advancement, criterion);
        }
    }
}
