package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Action;
import com.carlos.gbamod.core.DsArt;
import com.carlos.gbamod.core.DsView;
import com.carlos.gbamod.core.Frames;
import com.carlos.gbamod.core.Skin;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

/** El marco de la vista "Consola": el dibujo del mod o una imagen de la carpeta gbamod/consola. */
final class DsFrame {
    private static int next;

    final int width, height;
    final Skin.Area top, bottom;
    private final ResourceLocation image;
    private final Path file;

    private DsFrame(int width, int height, Skin.Area top, Skin.Area bottom, ResourceLocation image, Path file) {
        this.width = width;
        this.height = height;
        this.top = top;
        this.bottom = bottom;
        this.image = image;
        this.file = file;
    }

    static Path folder() { return GbaClient.root().resolve("consola"); }

    /** Nombre del marco elegido ("" = el del mod). */
    static String chosen() { return Frames.chosen(folder(), GbaClient.bindings()); }

    /** @param name archivo dentro de la carpeta, o "" para el dibujo del mod */
    static DsFrame load(String name) {
        if (!name.isEmpty()) {
            Path file = folder().resolve(name);
            try {
                NativeImage pixels = NativeImage.read(new ByteArrayInputStream(Frames.png(file)));
                int w = pixels.getWidth(), h = pixels.getHeight();
                Skin.Screens screens = Skin.read(Frames.holes(file), w, h);
                DynamicTexture texture = new DynamicTexture(pixels);
                texture.setFilter(true, false); // suavizado: la imagen se ve reducida
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("gbamod", "marco/" + next++);
                Minecraft.getInstance().getTextureManager().register(id, texture);
                return new DsFrame(w, h, screens.top().fit(), screens.bottom().fit(), id, file);
            } catch (IOException | RuntimeException e) {
                // imagen ilegible: se usa la del mod
            }
        }
        return new DsFrame(DsArt.WIDTH, DsArt.HEIGHT,
                new Skin.Area(DsArt.SCREEN_X, DsArt.TOP_Y, DsView.WIDTH, DsView.HEIGHT),
                new Skin.Area(DsArt.SCREEN_X, DsArt.BOTTOM_Y, DsView.WIDTH, DsView.HEIGHT), null, null);
    }

    /** Dibuja el marco en coordenadas propias (el que llama ya ha movido y escalado). */
    void draw(GuiGraphics graphics, Font font, Set<Action> pressed) {
        if (image != null) {
            RenderSystem.enableBlend(); // para PNG con zonas transparentes
            graphics.blit(image, 0, 0, width, height, 0, 0, width, height, width, height);
            RenderSystem.disableBlend();
            return;
        }
        for (DsArt.Rect r : DsArt.RECTS) fill(graphics, r);
        for (DsArt.Spot spot : DsArt.SPOTS) {
            if (!pressed.contains(spot.action())) continue;
            for (DsArt.Rect r : DsArt.shape(spot, DsArt.PRESSED)) fill(graphics, r);
        }
        for (DsArt.Label l : DsArt.LABELS) {
            // sobre el azul, la letra en blanco
            boolean lit = DsArt.SPOTS.stream().anyMatch(s -> pressed.contains(s.action())
                    && l.x() >= s.x() && l.x() < s.x() + s.w() && l.y() >= s.y() && l.y() < s.y() + s.h());
            graphics.drawString(font, l.text(), l.x(), l.y(), lit ? 0xFFFFFFFF : l.color(), false);
        }
    }

    private static void fill(GuiGraphics graphics, DsArt.Rect r) {
        graphics.fill(r.x(), r.y(), r.x() + r.w(), r.y() + r.h(), r.color());
    }

    boolean custom() { return image != null; }

    /** Guarda los huecos marcados sobre la imagen propia (dos esquinas por pantalla). */
    void save(float[] corners) {
        if (file != null) Skin.write(Frames.holes(file), Skin.fromCorners(corners));
    }

    void release() {
        if (image != null) Minecraft.getInstance().getTextureManager().release(image);
    }
}
