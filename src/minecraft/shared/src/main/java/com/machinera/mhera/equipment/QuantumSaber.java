package com.machinera.mhera.equipment;

import com.machinera.mhera.content.PortableEquipment;
import com.machinera.mhera.content.SaberMesh.Blade;
import com.machinera.mhera.power.FeItems;
import com.machinera.mhera.world.MachineAutomation;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Quantum saber controls. The host's native energy storage and saber handlers own all FE debits.
 */
public interface QuantumSaber {
    int START_FE = 16;
    int HIT_FE = 1600;
    int IDLE_FE = 256;
    int IDLE_TICKS = 16;
    int ENCHANTABILITY = 24;

    /** Read the same synchronized switch used by the nano saber. */
    boolean ignited(ItemStack stack);

    /** Change the switch on the server. */
    void ignited(ItemStack stack, boolean enable);

    /** Capture the visible blade now, including for deferred rendering. */
    static Blade blade(ItemStack stack) {
        if (!(stack.getItem() instanceof QuantumSaber saber) || !saber.ignited(stack))
            return Blade.OFF;
        return SaberDye.red(stack) ? Blade.RED : Blade.BLUE;
    }

    /** Shapeless dyeing changes only the color of a copy, never the input or its FE. */
    static ItemStack dye(int size, IntFunction<ItemStack> slot) {
        ItemStack sword = ItemStack.EMPTY;
        ItemStack dye = ItemStack.EMPTY;
        for (int i = 0; i < size; i++) {
            var item = slot.apply(i);
            if (item.isEmpty()) continue;
            if (sword.isEmpty() && item.getItem() instanceof QuantumSaber && item.getCount() == 1)
                sword = item;
            else if (dye.isEmpty()) dye = item;
            else return ItemStack.EMPTY;
        }
        if (sword.isEmpty() || dye.isEmpty()) return ItemStack.EMPTY;
        boolean red = !SaberDye.red(sword);
        String required = red ? "minecraft:red_dye" : "minecraft:blue_dye";
        if (!required.equals(MachineAutomation.id(dye))) return ItemStack.EMPTY;
        var result = sword.copy();
        SaberDye.setRed(result, red);
        return result;
    }

    /** Toggle a charged blade without consuming durability. */
    default boolean toggle(ItemStack stack, Level level, Player player) {
        if (player.isSpectator()) return false;
        boolean enable = !ignited(stack);
        if (enable && !player.isCreative() && FeItems.stored(stack) < START_FE) {
            if (player instanceof ServerPlayer serverPlayer)
                serverPlayer.sendSystemMessage(
                        Component.translatable("message.mhera.saber.empty"), true);
            return false;
        }
        if (!level.isClientSide()) ignited(stack, enable);
        return true;
    }

    /** Match the nano saber's main-hand damage with the speed of an ordinary sword. */
    default int damage(ItemStack stack) {
        return ignited(stack) && FeItems.stored(stack) >= HIT_FE ? 20 : 4;
    }

    /** Show the stored color even when the blade is off. */
    static void tooltip(ItemStack stack, List<Component> lines) {
        if (!(stack.getItem() instanceof QuantumSaber saber)) return;
        lines.add(
                Component.translatable(
                                "tooltip.mhera.saber.charge",
                                FeItems.stored(stack),
                                PortableEquipment.QUANTUM_SABER.capacity)
                        .withStyle(ChatFormatting.AQUA));
        boolean red = SaberDye.red(stack);
        lines.add(
                Component.translatable(red ? "tooltip.mhera.saber.red" : "tooltip.mhera.saber.blue")
                        .withStyle(red ? ChatFormatting.RED : ChatFormatting.BLUE));
        lines.add(
                Component.translatable(
                                saber.ignited(stack)
                                        ? "tooltip.mhera.saber.on"
                                        : "tooltip.mhera.saber.off")
                        .withStyle(ChatFormatting.GRAY));
    }
}
