package com.machinera.mhera.industrial;

import com.machinera.mhera.content.BatchMigration.State;
import com.machinera.mhera.content.IndustrialRecipeOverrides;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntUnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Compact controller status. Old IDs are delivered even if the current registry cannot index them.
 */
final class BatchNotice {
    private BatchNotice() {}

    static final int WIDTH = 65;

    static int field(int offset, State reason, String key) {
        if (offset == 0) return reason.ordinal();
        if (!reason.held()) return 0;
        int p = (offset - 1) * 2;
        if (p >= key.length()) return 0;
        int a = key.charAt(p) & 127;
        return p + 1 < key.length() ? a | (key.charAt(p + 1) & 127) << 8 : a;
    }

    static String storedKey(IntUnaryOperator reader) {
        StringBuilder out = new StringBuilder();
        for (int i = 1; i < WIDTH; i++) {
            int pair = reader.applyAsInt(i);
            if (pair == 0) break;
            out.append((char) (pair & 127));
            if ((pair & 0x7f00) == 0) break;
            out.append((char) ((pair >>> 8) & 127));
        }
        return out.toString();
    }

    static Component shortText(State state) {
        String key = state.held() ? "halted" : state.name().toLowerCase(Locale.ROOT);
        return Component.translatable("gui.mhera.migration." + key);
    }

    static List<Component> details(State state, String old, boolean workshop, int gas) {
        if (state == State.READY) return List.of();
        var lines = new ArrayList<Component>();
        lines.add(
                Component.translatable(
                                "gui.mhera.migration.detail."
                                        + state.name().toLowerCase(Locale.ROOT))
                        .withStyle(state.held() ? ChatFormatting.RED : ChatFormatting.GOLD));
        if (state.held()) {
            if (!old.isBlank()) {
                lines.add(
                        Component.translatable("gui.mhera.migration.original", old)
                                .withStyle(ChatFormatting.GRAY));
                String tip = IndustrialRecipeOverrides.hint(old);
                if (!tip.isEmpty())
                    lines.add(Component.translatable(tip).withStyle(ChatFormatting.AQUA));
                else if (old.equals("mhera:chemical_reaction/steel_pickling"))
                    lines.add(Component.translatable("gui.mhera.migration.steel"));
            }
            if (gas > 0) lines.add(Component.translatable("gui.mhera.migration.spent", gas));
            lines.add(
                    Component.translatable(
                            "gui.mhera.migration."
                                    + (workshop ? "release_workshop" : "release_pool")));
        }
        return lines;
    }
}
