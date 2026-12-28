package com.machinera.mhera.mixin;

import com.machinera.mhera.equipment.ArmorEffects;
import com.machinera.mhera.equipment.QuantumLightmapColor;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adjusts only the local rendered lightmap; no effect is added to the wearer. */
@Mixin(value = LightTexture.class, remap = false)
abstract class QuantumLightmapMixin {
    @Shadow(aliases = "f_109871_", remap = false)
    @Final
    private NativeImage lightPixels;

    @Shadow(aliases = "f_109873_", remap = false)
    private boolean updateLightTexture;

    @Unique private boolean mhera$active;
    @Unique private boolean mhera$paint;

    @Inject(
            method = {"updateLightTexture(F)V", "m_109881_(F)V"},
            at = @At("HEAD"),
            remap = false)
    private void mhera$begin(float partialTick, CallbackInfo callback) {
        var client = Minecraft.getInstance();
        boolean active = ArmorEffects.nightVision(client.player, client.level);
        if (active != mhera$active) updateLightTexture = true;
        mhera$active = active;
        mhera$paint = active && updateLightTexture;
    }

    @Inject(
            method = {"updateLightTexture(F)V", "m_109881_(F)V"},
            // Apply the color before the vanilla upload. Epic Fight makes the DynamicTexture
            // field public, which prevents alias-based shadow resolution in production.
            at = {
                @At(
                        value = "INVOKE",
                        target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"),
                @At(
                        value = "INVOKE",
                        target =
                                "Lnet/minecraft/client/renderer/texture/DynamicTexture;m_117985_()V")
            },
            require = 1,
            allow = 1,
            remap = false)
    private void mhera$render(float partialTick, CallbackInfo callback) {
        if (!mhera$paint) return;
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                lightPixels.setPixelRGBA(
                        x, y, QuantumLightmapColor.brighten(lightPixels.getPixelRGBA(x, y)));
            }
        }
    }
}
