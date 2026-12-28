package com.machinera.mhera.world;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** The 1.x NativeImage writer takes packed ABGR. */
final class ChunkMapTexture {
    private ChunkMapTexture() {}

    static DynamicTexture create(int size) {
        return new DynamicTexture(size, size, false);
    }

    static void write(NativeImage image, int x, int y, int rgb) {
        image.setPixelRGBA(
                x, y, 0xff000000 | (rgb & 255) << 16 | (rgb & 0xff00) | (rgb >> 16 & 255));
    }
}
