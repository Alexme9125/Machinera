package com.machinera.mhera.api.crop;

import java.util.ArrayList;
import java.util.List;

/** Cultivar effects only apply to plants that declare the specialization trait. */
final class CropProduction {
    private CropProduction() {}

    static boolean eligible(CropContext ctx, boolean normal, boolean support) {
        var p = ctx.plot();
        int form = CropLineage.form(p.speciesId(), p.genome());
        return switch (p.speciesId()) {
            case "mhera:corpse_plant" ->
                    normal || form == 2 && support && ctx.environment().light() < 9;
            case "mhera:diareed" -> normal && (form == 1 || p.hydration() > 0 && p.nutrients() > 0);
            case "mhera:aurelia" ->
                    normal
                            && (form != 2
                                    || p.age() < ctx.catalog().species(p.speciesId()).maxAge() - 1
                                    || ctx.site().daylight() && !ctx.environment().raining());
            default -> normal;
        };
    }

    static int threshold(CropContext ctx, int base) {
        var p = ctx.plot();
        int form = CropLineage.form(p.speciesId(), p.genome());
        return switch (p.speciesId()) {
            case "mhera:diareed" -> base * (form == 1 ? 3 : 24);
            case "mhera:blazereed" -> ctx.site().heated() ? base / 2 : base;
            case "mhera:oil_berries" -> form == 2 ? base * 3 / 4 : base;
            case "mhera:meat_rose", "mhera:plumbiscus", "mhera:bobs_yer_uncle_ranks_berries" ->
                    form == 2 ? base * 2 : form == 1 ? base * 2 / 3 : base;
            case "mhera:ender_blossom" ->
                    ctx.neighbors().stream().anyMatch(n -> p.speciesId().equals(n.speciesId()))
                            ? base / 2
                            : base;
            default ->
                    form == 1
                                    && p.speciesId().startsWith("mhera:")
                                    && !ctx.catalog().species(p.speciesId()).seeds().isEmpty()
                            ? base * 3 / 4
                            : base;
        };
    }

    static HarvestResult harvest(CropContext ctx, HarvestResult ordinary) {
        var plot = ctx.plot();
        String id = plot.speciesId();
        int form = CropLineage.form(id, plot.genome());
        var crop = ctx.catalog().species(id);
        var plant = ctx.catalog().plants.get(id);
        if (ordinary.outputs().isEmpty()
                || !crop.traits().contains(CropLineage.FORM)
                || ctx.site().oldHarvest()) return ordinary;
        if ((form < 1 || form > 2) && !id.equals("mhera:diareed")) return ordinary;
        int age = ordinary.regrowStage();
        int last = Math.max(0, crop.maxAge() - 1);
        var batch = new ArrayList<>(ordinary.outputs());
        var first = batch.get(0);
        String item = first.item();
        int count = first.count();
        boolean second = form == 2;
        int gain = plot.genome().integer("mhera:gain", 1);
        int small = 1 + Math.max(0, Math.min(2, gain / 12));
        if (!plant.products.isEmpty() && form > 0 && form <= plant.products.size()) {
            item = plant.products.get(form - 1);
            if (plant.lateForm == form) {
                if (ctx.site().reserves() == 0) item = first.item();
                else count = Math.max(1, count - 1);
            }
        }
        if (form > 0 && form == plant.prolificForm) count++;
        switch (id) {
            case "mhera:diareed" -> {
                item = form == 1 ? "mhera:small_diamond_dust" : "minecraft:diamond";
                count = 1;
                age = 0;
            }
            case "mhera:sticky_reed" -> {
                if (!second) age = last;
            }
            case "mhera:flax", "mhera:filter_cotton", "mhera:resin_grass" -> {
                if (!second) count += 2;
                else if (!id.equals("mhera:flax")) age = last;
            }
            case "mhera:cyazint" -> {
                if (second) item = "minecraft:magenta_dye";
            }
            case "mhera:venomilia" -> {
                if (second) {
                    item = "mhera:potent_pollen";
                    count = small;
                }
            }
            case "mhera:red_wheat",
                    "mhera:shining",
                    "mhera:oil_berries",
                    "mhera:corpse_plant",
                    "mhera:creeper_weed",
                    "mhera:slime_plant",
                    "mhera:spidernip",
                    "mhera:blackthorn",
                    "mhera:eating_plant" -> {
                if (!second) count += 2;
            }
            case "mhera:terra_wart" -> {
                if (second) age = last;
                else count++;
            }
            case "mhera:milk_wart" -> {
                if (second) count += 2;
                else age = last;
            }
            case "mhera:bobs_yer_uncle_ranks_berries" -> count = second ? small * 3 : small;
            case "mhera:egg_plant" -> {
                if (second) count += 2;
                else {
                    age = last;
                    count = 1;
                }
            }
            case "mhera:meat_rose" -> {
                if (second) count *= 3;
            }
            case "mhera:corium" -> {
                int height = ctx.site().height();
                if (height > 0) {
                    age = last;
                    count = small + (second ? height : 1);
                } else if (!second) count++;
            }
            case "mhera:cyprium", "mhera:stagnium", "mhera:ferru" -> {
                count = small;
                if (second && !id.equals("mhera:ferru")) age = last;
                else if (!second) count++;
            }
            case "mhera:plumbiscus" -> count = second ? small * 3 : small;
            case "mhera:aurelia" -> count = second ? small * 2 : small;
            case "mhera:blazereed", "mhera:ender_blossom" -> {
                count = small;
                if (second) age = 1;
                else count++;
            }
            case "mhera:withereed" -> {
                if (second) item = "minecraft:charcoal";
            }
            case "mhera:tearstalks" -> count = second ? 1 + ctx.site().reserves() : 2;
            case "mhera:drought_flower", "mhera:field_bell" -> {
                if (!second) age = last;
            }
            default -> {
                if (second && id.startsWith("mhera:")) count++;
            }
        }
        batch.set(0, new HarvestResult.Output(item, Math.min(4096, count)));
        return new HarvestResult(List.copyOf(batch), age, ordinary.dropSeed());
    }
}
