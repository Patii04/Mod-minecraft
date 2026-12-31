package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Action;
import com.carlos.gbamod.core.DsArt;
import com.carlos.gbamod.core.DsView;
import com.carlos.gbamod.core.Skin;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/** El marco de la vista "Consola": el dibujo del mod o la imagen que ponga el jugador en gbamod/consola. */
final class DsFrame {
    final int width, height;
    final Skin.Area top, bottom;
    private final ResourceLocation image;

    private DsFrame(int width, int height, Skin.Area top, Skin.Area bottom, ResourceLocation image) {
        this.width = width;
        this.height = height;
        this.top = top;
        this.bottom = bottom;
        this.image = image;
    }

    static DsFrame load() {
        Path folder = GbaClient.root().resolve("consola");
        Path png = folder.resolve("consola.png");
        if (Files.exists(png)) {
            try (InputStream in = Files.newInputStream(png)) {
                NativeImage pixels = NativeImage.read(in);
                int w = pixels.getWidth(), h = pixels.getHeight();
                Skin.Screens screens = Skin.read(folder.resolve("consola.txt"), w, h);
                ResourceLocation id = Minecraft.getInstance().getTextureManager()
                        .register("gbamod_skin", new DynamicTexture(pixels));
                return new DsFrame(w, h, screens.top().fit(), screens.bottom().fit(), id);
            } catch (IOException | RuntimeException e) {
                // imagen ilegible (tiene que ser PNG): se usa la del mod
            }
        }
        return new DsFrame(DsArt.WIDTH, DsArt.HEIGHT,
                new Skin.Area(DsArt.SCREEN_X, DsArt.TOP_Y, DsView.WIDTH, DsView.HEIGHT),
                new Skin.Area(DsArt.SCREEN_X, DsArt.BOTTOM_Y, DsView.WIDTH, DsView.HEIGHT), null);
    }

    /** Dibuja el marco en coordenadas propias (el que llama ya ha movido y escalado). */
    void draw(GuiGraphics graphics, Font font, Set<Action> pressed) {
        if (image != null) {
            graphics.blit(image, 0, 0, width, height, 0, 0, width, height, width, height);
            return;
        }
        for (DsArt.Rect r : DsArt.RECTS) graphics.fill(r.x(), r.y(), r.x() + r.w(), r.y() + r.h(), r.color());
        for (DsArt.Spot s : DsArt.SPOTS) {
            if (pressed.contains(s.action())) graphics.fill(s.x(), s.y(), s.x() + s.w(), s.y() + s.h(), 0xC0FFE14D);
        }
        for (DsArt.Label l : DsArt.LABELS) graphics.drawString(font, l.text(), l.x(), l.y(), l.color(), false);
    }

    void release() {
        if (image != null) Minecraft.getInstance().getTextureManager().release(image);
    }
}
