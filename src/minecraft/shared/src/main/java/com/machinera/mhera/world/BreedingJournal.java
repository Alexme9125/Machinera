package com.machinera.mhera.world;

import com.machinera.mhera.api.crop.CropLineage;
import com.machinera.mhera.api.crop.CropRoutes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Personal server-side discoveries. A seed scan alone never grants an entry. */
public final class BreedingJournal {
    private static final String PREFIX = "mhera.breeding/";

    private BreedingJournal() {}

    /** Keep both frame and field discoveries through death and the return from the End. */
    static void copy(Player original, Player replacement) {
        if (!(replacement instanceof ServerPlayer) || original == replacement) return;
        var data = replacement.getPersistentData();
        for (String key : WorldNative.journalKeys(original)) {
            if (key.startsWith(PREFIX)) data.putBoolean(key, true);
        }
    }

    /** Persist a completed route on the responsible player's profile. */
    public static void record(
            Player player, String motherId, String pollenId, String condition, String childId) {
        if (player == null || motherId.equals(pollenId)) return;
        String entry = String.join("|", motherId, pollenId, condition, childId);
        if (known(player, childId) || entry.length() > 512) return;
        player.getPersistentData().putBoolean(PREFIX + entry, true);
        show(player, entry);
    }

    private static boolean known(Player player, String target) {
        return WorldNative.journalKeys(player).stream()
                .anyMatch(key -> key.startsWith(PREFIX) && key.endsWith("|" + target));
    }

    private static Component condition(String id) {
        if (id.equals("mhera:daylight") || id.equals("mhera:leaves"))
            return Component.translatable("crop.mhera.condition." + id.substring(6));
        if (id.startsWith("minecraft:") || id.startsWith("mhera:"))
            return Component.translatable("block." + id.replace(':', '.'));
        if (id.startsWith("cvera:"))
            return Component.translatable("crop.cvera.condition." + id.substring(6));
        return Component.translatable(id);
    }

    private static void show(Player player, String entry) {
        var fields = entry.split("[|]", -1);
        if (fields.length != 4) return;
        player.sendSystemMessage(
                Component.translatable(
                        "crop.mhera.discovery",
                        CropDisplay.name(fields[0]),
                        CropDisplay.name(fields[1]),
                        condition(fields[2]),
                        CropDisplay.name(fields[3])));
    }

    static void open(Player player) {
        var entries =
                WorldNative.journalKeys(player).stream()
                        .filter(key -> key.startsWith(PREFIX))
                        .sorted()
                        .toList();
        player.sendSystemMessage(Component.translatable("crop.mhera.journal", entries.size()));
        for (var entry : entries) show(player, entry.substring(PREFIX.length()));
    }

    static void inspect(ServerLevel level, CropPlot plot, Player player) {
        if (plot.species() != null) {
            if (player.isShiftKeyDown() && !plot.species().weed()) {
                if (plot.role == CropRoutes.Role.SECONDARY
                        && !CropLineage.stable(plot.speciesId(), plot.genes)) {
                    plot.role = CropRoutes.Role.PRODUCTION;
                    player.sendSystemMessage(Component.translatable("crop.mhera.not_stable"));
                } else
                    plot.role =
                            CropRoutes.Role.values()[
                                    (plot.role.ordinal() + 1) % CropRoutes.Role.values().length];
                plot.syncRole(level);
            }
            player.sendSystemMessage(
                    Component.translatable(
                            "crop.mhera.status",
                            CropDisplay.name(plot.speciesId()),
                            plot.age(),
                            plot.species().maxAge(),
                            Component.translatable("crop.mhera.role." + plot.role.ordinal())));
            if (plot.speciesId().endsWith("_mushroom"))
                player.sendSystemMessage(
                        Component.translatable(
                                "crop.mhera.hint.mushroom",
                                plot.context(level).environment().light()));
            if (plot.oldHarvest)
                player.sendSystemMessage(Component.translatable("crop.mhera.legacy"));
            if (plot.speciesId().equals("mhera:diareed"))
                player.sendSystemMessage(
                        Component.translatable(
                                "crop.mhera.crystal", plot.hydration, plot.nutrients));
            if (plot.reserves > 0)
                player.sendSystemMessage(
                        Component.translatable("crop.mhera.reserves", plot.reserves));
            return;
        }
        var view = CropRoutes.preview(plot.context(level));
        var parents = view.parents();
        var name =
                parents.isEmpty()
                        ? Component.empty()
                        : CropDisplay.name(parents.get(0).speciesId());
        player.sendSystemMessage(
                Component.translatable("crop.mhera.preview." + view.status(), name));
        if (parents.size() == 2)
            player.sendSystemMessage(
                    Component.translatable(
                            "crop.mhera.pair", name, CropDisplay.name(parents.get(1).speciesId())));
        if (view.status().equals("unripe")
                && !parents.isEmpty()
                && parents.get(0).speciesId().endsWith("_mushroom"))
            player.sendSystemMessage(Component.translatable("crop.mhera.hint.shade"));
        if (view.choices().isEmpty()) return;
        if (view.status().equals("condition")) {
            String hint =
                    view.choices().stream().anyMatch(b -> b.condition().equals("mhera:daylight"))
                            ? "cover"
                            : view.choices().size() == 5 ? "metal" : "soil";
            player.sendSystemMessage(Component.translatable("crop.mhera.hint." + hint));
        }
        boolean expanded = player.isShiftKeyDown();
        for (var choice : view.choices()) {
            if (known(player, choice.target())) {
                player.sendSystemMessage(
                        Component.translatable(
                                "crop.mhera.known",
                                condition(choice.condition()),
                                CropDisplay.name(choice.target())));
            } else if (expanded) {
                player.sendSystemMessage(
                        Component.translatable(
                                "crop.mhera.hint.exact", condition(choice.condition())));
                expanded = false;
            }
        }
    }
}
