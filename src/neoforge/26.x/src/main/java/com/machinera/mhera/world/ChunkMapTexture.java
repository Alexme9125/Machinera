package com.machinera.mhera.world;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** The 26.x NativeImage writer takes packed ARGB. */
final class ChunkMapTexture {
    private ChunkMapTexture() {}

    static DynamicTexture create(int size) {
        return new DynamicTexture("Machinera chunk loader map", size, size, false);
    }

    static void write(NativeImage image, int x, int y, int rgb) {
        image.setPixel(x, y, 0xff000000 | rgb);
    }
}
