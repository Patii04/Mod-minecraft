package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Covers;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Carátulas ya cargadas como texturas. Se leen y se bajan en segundo plano, de una en una, para que
 * la lista no dé tirones.
 */
final class CoverCache {
    record Cover(ResourceLocation id, int width, int height) { }

    private static final Map<Path, Cover> loaded = new HashMap<>();
    /** Pedidas en esta sesión: las que no existen no se vuelven a buscar hasta reiniciar. */
    private static final Set<Path> asked = new HashSet<>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "gbamod-caratulas");
        thread.setDaemon(true);
        return thread;
    });
    private static int next;

    private CoverCache() { }

    static Path folder() { return GbaClient.root().resolve("caratulas"); }

    /** null mientras no esté lista (o si no hay). Solo desde el hilo de dibujado. */
    static Cover get(Path rom) {
        Cover cover = loaded.get(rom);
        if (cover == null && asked.add(rom)) worker.execute(() -> load(rom));
        return cover;
    }

    private static void load(Path rom) {
        Path file = Covers.file(folder(), rom);
        try {
            if (!Files.exists(file) && !Covers.download(Covers.urls(rom), file)) return;
            NativeImage image;
            try (InputStream in = Files.newInputStream(file)) {
                image = NativeImage.read(in);
            }
            Minecraft.getInstance().execute(() -> {
                ResourceLocation id = Minecraft.getInstance().getTextureManager()
                        .register("gbamod_cover" + next++, new DynamicTexture(image));
                loaded.put(rom, new Cover(id, image.getWidth(), image.getHeight()));
            });
        } catch (IOException | RuntimeException e) {
            // sin carátula: la lista funciona igual
        }
    }
}
