package com.machinera.mhera.world;

import com.machinera.mhera.api.crop.CropRoutes;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;

/** Local, lazy observations. Never request a chunk in order to check a neighbor. */
record CropSite(ServerLevel level, CropPlot plot) implements CropRoutes.Site {
    @Override
    public CropRoutes.Role role(int dx, int dz) {
        var pos = plot.getBlockPos().offset(dx, 0, dz);
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof CropPlot other
                ? other.role
                : CropRoutes.Role.PRODUCTION;
    }

    @Override
    public boolean daylight() {
        var pos = plot.getBlockPos();
        return level.getHeight(
                                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                                pos.getX(),
                                pos.getZ())
                        <= pos.getY() + 1
                && level.canSeeSky(pos)
                && level.getBrightness(LightLayer.SKY, pos) - level.getSkyDarken() >= 12;
    }

    @Override
    public boolean leaves() {
        for (int i = 1; i <= 2; i++) {
            var state = level.getBlockState(plot.getBlockPos().above(i));
            if (WorldNative.blockTagged(state, "minecraft:leaves")) return true;
            if (!state.isAir()) break;
        }
        return false;
    }

    @Override
    public boolean primed() {
        return plot.primed;
    }

    @Override
    public boolean oldHarvest() {
        return plot.oldHarvest;
    }

    @Override
    public int reserves() {
        return plot.reserves;
    }

    @Override
    public boolean heated() {
        var pos = plot.getBlockPos();
        if (level.getBlockState(pos.below(2)).is(Blocks.MAGMA_BLOCK)) return true;
        for (var face : Direction.Plane.HORIZONTAL) {
            var next = pos.relative(face);
            if (!level.hasChunkAt(next)) continue;
            var block = level.getBlockState(next);
            if (block.is(Blocks.LAVA) || block.is(Blocks.MAGMA_BLOCK) || block.is(Blocks.FIRE))
                return true;
        }
        return false;
    }

    @Override
    public int height() {
        for (int i = 1; i <= 3; i++) {
            var block = level.getBlockState(plot.getBlockPos().above(i));
            if (!WorldNative.blockTagged(block, "minecraft:fences") && !block.is(Blocks.IRON_BARS))
                return i - 1;
        }
        return 3;
    }
}
