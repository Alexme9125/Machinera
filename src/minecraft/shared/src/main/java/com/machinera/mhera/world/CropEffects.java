package com.machinera.mhera.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Short, local checks for mature functional plants. Production crops never start a timer. */
final class CropEffects {
    private CropEffects() {}

    static void touch(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!state.getValue(CropBlock.ACTIVE)) return;
        var id = ((CropBlock) state.getBlock()).legacySpecies();
        if (id.equals("mhera:slime_plant")) {
            entity.fallDistance = 0;
            var velocity = entity.getDeltaMovement();
            if (velocity.y < -0.15) entity.setDeltaMovement(velocity.x, -0.12, velocity.z);
        } else if (id.equals("mhera:blackthorn") || id.equals("mhera:spidernip")) {
            entity.makeStuckInBlock(
                    state,
                    id.equals("mhera:blackthorn")
                            ? new Vec3(0.18, 0.7, 0.18)
                            : new Vec3(0.28, 0.15, 0.28));
        }
    }

    static void refresh(ServerLevel level, CropPlot plot) {
        if (!plot.available() || plot.species() == null) return;
        String id = plot.speciesId();
        boolean ripe = plot.ripe() && !plot.oldHarvest;
        boolean second = ripe && plot.form() == 2;
        boolean signal = false;
        int facing = 0;
        int interval = 0;
        var pos = plot.getBlockPos();
        switch (id) {
            case "mhera:sticky_reed", "mhera:cyazint" -> signal = second;
            case "mhera:diareed" -> signal = ripe && plot.form() == 1;
            case "mhera:red_wheat", "mhera:slime_plant", "mhera:blackthorn", "mhera:spidernip" ->
                    signal = second;
            case "mhera:drought_flower", "mhera:field_bell" -> {
                if (ripe) {
                    interval = 40;
                    boolean bell = id.equals("mhera:field_bell");
                    facing = detect(level, pos, bell, second ? 4 : 2);
                    signal = facing > 0;
                    if (!bell) facing = 0;
                }
            }
            case "mhera:creeper_weed" -> {
                if (second) {
                    interval = 10;
                    signal =
                            !level.getEntities(
                                            (Entity) null,
                                            new AABB(pos).inflate(6, 3, 6),
                                            e ->
                                                    e.isAlive()
                                                            && "entity.minecraft.creeper"
                                                                    .equals(
                                                                            e.getType()
                                                                                    .getDescriptionId()))
                                    .isEmpty();
                }
            }
            case "mhera:shining" -> {
                if (second) {
                    interval = 80;
                    boolean light = new CropSite(level, plot).daylight();
                    if (light && !plot.charged) {
                        plot.charged = true;
                        plot.setChanged();
                    }
                    if (level.getSkyDarken() >= 6 && plot.charged) signal = true;
                    else if (level.getSkyDarken() < 6
                            && !light
                            && plot.charged
                            && plot.getBlockState().getValue(CropBlock.ACTIVE)) {
                        plot.charged = false;
                        plot.setChanged();
                    }
                } else plot.charged = false;
            }
            case "mhera:eating_plant" -> {
                if (second) {
                    interval = 40;
                    for (var side : Direction.Plane.HORIZONTAL) {
                        BlockPos target = pos.relative(side);
                        if (level.hasChunkAt(target)
                                && level.getBlockEntity(target) instanceof CropPlot other
                                && other.species() != null
                                && other.species().weed()
                                && other.clearWeed(level)) {
                            plot.growthPoints = 0;
                            plot.setStage(level, 1);
                            return;
                        }
                    }
                }
            }
            default -> {
                return;
            }
        }
        var state = plot.getBlockState();
        var next = state.setValue(CropBlock.ACTIVE, signal);
        if (plot.usesCarrier()) next = next.setValue(CropBlock.AGE, facing);
        if (next != state) level.setBlockAndUpdate(pos, next);
        if (interval > 0) level.scheduleTick(pos, next.getBlock(), interval);
    }

    // Return compass index 1..4, or 0 when no affected plot is present.
    private static int detect(ServerLevel level, BlockPos pos, boolean weed, int range) {
        int nearest = Integer.MAX_VALUE, direction = 0;
        for (int x = -range; x <= range; x++)
            for (int z = -range; z <= range; z++) {
                int distance = x * x + z * z;
                if (distance >= nearest) continue;
                var p = pos.offset(x, weed ? 0 : -1, z);
                if (!level.hasChunkAt(p)) continue;
                if (weed) {
                    if (!(level.getBlockEntity(p) instanceof CropPlot candidate)
                            || candidate.species() == null
                            || !candidate.species().weed()) continue;
                } else {
                    var soil = level.getBlockState(p);
                    if (!soil.is(Blocks.FARMLAND)
                            || soil.getValue(BlockStateProperties.MOISTURE) > 0) continue;
                }
                nearest = distance;
                direction = Math.abs(x) > Math.abs(z) ? (x > 0 ? 2 : 4) : (z > 0 ? 3 : 1);
            }
        return direction;
    }
}
