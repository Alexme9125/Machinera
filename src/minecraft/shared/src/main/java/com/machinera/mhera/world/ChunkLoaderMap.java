package com.machinera.mhera.world;

import static com.machinera.mhera.world.ChunkLoaderGrid.*;

import com.machinera.mhera.gui.PanelCanvas;
import com.machinera.mhera.gui.PanelGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** One pixel per surface block, sampled only from the client's existing chunk cache. */
final class ChunkLoaderMap {
    private static final String TEXTURE = "chunk_loader_map";
    private final boolean[] known = new boolean[SIDE * SIDE];
    private DynamicTexture texture;
    private long nextUpdate;

    boolean known(int cell) {
        return known[cell];
    }

    void draw(PanelCanvas canvas, ChunkLoaderData data) {
        var client = Minecraft.getInstance();
        if (client.level == null || !data.ready()) return;
        if (texture == null) {
            texture = ChunkMapTexture.create(SIZE);
            client.getTextureManager().register(PanelGraphics.texture(TEXTURE), texture);
            nextUpdate = Long.MIN_VALUE;
        }
        long time = client.level.getGameTime();
        if (time >= nextUpdate) {
            refresh(client.level, data.hostX(), data.hostZ());
            nextUpdate = time + 20;
        }
        canvas.blit(TEXTURE, LEFT, TOP, 0, 0, SIZE, SIZE, SIZE, SIZE);
    }

    void release() {
        if (texture == null) return;
        Minecraft.getInstance().getTextureManager().release(PanelGraphics.texture(TEXTURE));
        texture = null;
    }

    private void refresh(ClientLevel level, int centerX, int centerZ) {
        var pixels = texture.getPixels();
        var pos = new BlockPos.MutableBlockPos();
        int bottom = WorldNative.minY(level);
        int[] north = new int[SIZE];
        for (int cell = 0; cell < known.length; cell++) {
            int cx = centerX + offsetX(cell), cz = centerZ + offsetZ(cell);
            var chunk = level.getChunkSource().getChunkNow(cx, cz);
            known[cell] = chunk != null;
            for (int z = 0; z < CELL; z++) {
                int py = cell / SIDE * CELL + z;
                for (int x = 0; x < CELL; x++) {
                    int px = cell % SIDE * CELL + x;
                    if (chunk == null) {
                        int stripe = (x + z) % 8 < 2 ? 0x324252 : 0x243341;
                        ChunkMapTexture.write(pixels, px, py, stripe);
                        north[px] = bottom - 1;
                        continue;
                    }
                    int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                    int rgb = 0;
                    // Skip a thin layer of transparent decorations, without scanning caves.
                    for (int floor = Math.max(bottom, y - 8); y >= floor; y--) {
                        pos.set(cx * CELL + x, y, cz * CELL + z);
                        rgb = chunk.getBlockState(pos).getMapColor(chunk, pos).col;
                        if (rgb != 0) break;
                    }
                    int delta = py == 0 || north[px] < bottom ? 0 : y - north[px];
                    north[px] = y;
                    ChunkMapTexture.write(pixels, px, py, rgb == 0 ? 0x142230 : shade(rgb, delta));
                }
            }
        }
        texture.upload();
    }

    private static int shade(int rgb, int rise) {
        int light = rise > 0 ? 255 : rise < 0 ? 176 : 220;
        return ((rgb >> 16 & 255) * light / 255 << 16)
                | ((rgb >> 8 & 255) * light / 255 << 8)
                | (rgb & 255) * light / 255;
    }
}
