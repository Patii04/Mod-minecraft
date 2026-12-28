package com.carlos.gbamod.client;

import com.carlos.gbamod.core.CoreDownloader;
import com.sun.jna.Platform;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public class RomListScreen extends Screen {
    private static final int PER_PAGE = 6;
    private List<Path> roms = List.of();
    private int page;
    private boolean downloading;
    private String status = "";

    public RomListScreen() {
        super(Component.literal("Game Boy Advance"));
    }

    @Override
    protected void init() {
        try (Stream<Path> files = Files.list(GbaClient.roms())) {
            roms = files.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".gba")).sorted().toList();
        } catch (IOException e) {
            roms = List.of();
        }

        int x = width / 2 - 100;
        boolean hasCore = Files.exists(GbaClient.coreFile());
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < roms.size(); i++) {
            Path rom = roms.get(page * PER_PAGE + i);
            Button button = Button.builder(Component.literal(rom.getFileName().toString()),
                    b -> minecraft.setScreen(new GbaScreen(rom))).bounds(x, 50 + i * 22, 200, 20).build();
            button.active = hasCore;
            addRenderableWidget(button);
        }
        if (roms.size() > PER_PAGE) {
            addRenderableWidget(Button.builder(Component.literal("Más >"), b -> {
                page = (page + 1) % ((roms.size() + PER_PAGE - 1) / PER_PAGE);
                rebuildWidgets();
            }).bounds(x, 50 + PER_PAGE * 22, 200, 20).build());
        }
        if (!hasCore && Platform.isWindows() && Platform.is64Bit()) {
            Button download = Button.builder(Component.literal("Descargar mGBA"), b -> downloadCore())
                    .bounds(x, height - 76, 200, 20).build();
            download.active = !downloading;
            addRenderableWidget(download);
        }
        addRenderableWidget(Button.builder(Component.literal("Abrir carpeta"),
                b -> Util.getPlatform().openUri(GbaClient.root().toUri())).bounds(x, height - 52, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Actualizar"),
                b -> rebuildWidgets()).bounds(x + 102, height - 52, 98, 20).build());
    }

    private void downloadCore() {
        downloading = true;
        status = "Descargando de buildbot.libretro.com...";
        rebuildWidgets();
        CompletableFuture.runAsync(() -> {
            String result;
            try {
                CoreDownloader.download(CoreDownloader.WINDOWS_X64, GbaClient.coreFile());
                result = "";
            } catch (IOException e) {
                result = "Error al descargar: " + e.getMessage();
            }
            String message = result;
            minecraft.execute(() -> {
                downloading = false;
                status = message;
                if (minecraft.screen == this) rebuildWidgets();
            });
        });
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 20, 0xFFFFFF);
        if (!status.isEmpty()) {
            graphics.drawCenteredString(font, status, width / 2, 34, 0xFFFF55);
        } else if (!Files.exists(GbaClient.coreFile())) {
            graphics.drawCenteredString(font, "Falta " + GbaClient.coreFile().getFileName() + " en gbamod/core",
                    width / 2, 34, 0xFF5555);
        } else if (roms.isEmpty()) {
            graphics.drawCenteredString(font, "Copia tus juegos .gba en gbamod/roms", width / 2, 34, 0xAAAAAA);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
