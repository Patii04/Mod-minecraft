package com.carlos.gbamod.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Textura que se actualiza con la imagen del emulador. Solo en el hilo de dibujado. */
final class ScreenTexture {
    private DynamicTexture texture;
    private ResourceLocation id;
    private int width, height;
    float aspect = 1.5f;
    long updated;

    void upload(int[] pixels, int w, int h, float aspectRatio) {
        if (texture == null || w != width || h != height) {
            release();
            width = w;
            height = h;
            texture = new DynamicTexture(new NativeImage(w, h, true));
            id = Minecraft.getInstance().getTextureManager().register("gbamod_screen", texture);
        }
        NativeImage image = texture.getPixels();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) image.setPixelRGBA(x, y, pixels[y * w + x]);
        }
        texture.upload();
        aspect = aspectRatio > 0.2f && aspectRatio < 5f ? aspectRatio : (float) w / h;
        updated = System.currentTimeMillis();
    }

    ResourceLocation id() { return id; }
    int width() { return width; }
    int height() { return height; }

    void release() {
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            texture = null;
            id = null;
        }
    }
}
