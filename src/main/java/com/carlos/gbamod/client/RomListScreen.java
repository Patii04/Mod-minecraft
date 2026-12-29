package com.carlos.gbamod.client;

import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.CoreDownloader;
import com.sun.jna.Platform;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public class RomListScreen extends Screen {
    private final BlockPos machine;
    private final boolean onlyGba;
    private List<Path> roms = List.of();
    private int page;
    private boolean downloading;
    private String status = "";

    public RomListScreen(BlockPos machine) {
        super(Component.literal(machine == null ? "Game Boy Advance" : "Máquina arcade"));
        this.machine = machine;
        this.onlyGba = machine == null;
    }

    BlockPos machine() { return machine; }

    private boolean accepts(Path file) {
        ConsoleType type = ConsoleType.of(file);
        return type != null && (!onlyGba || type == ConsoleType.GBA);
    }

    private List<ConsoleType> missingCores() {
        return Stream.of(ConsoleType.values())
                .filter(type -> !onlyGba || type == ConsoleType.GBA)
                .filter(type -> !Files.exists(GbaClient.coreFile(type)))
                .toList();
    }

    @Override
    protected void init() {
        try (Stream<Path> files = Files.list(GbaClient.roms())) {
            roms = files.filter(this::accepts).sorted().toList();
        } catch (IOException e) {
            roms = List.of();
        }

        int x = width / 2 - 125;
        int perPage = Math.max(1, (height - 156) / 22);
        int pages = Math.max(1, (roms.size() + perPage - 1) / perPage);
        if (page >= pages) page = 0;
        for (int i = 0; i < perPage && page * perPage + i < roms.size(); i++) {
            Path rom = roms.get(page * perPage + i);
            ConsoleType type = ConsoleType.of(rom);
            String label = "[" + type.label + "] " + rom.getFileName();
            Button button = Button.builder(Component.literal(label),
                    b -> minecraft.setScreen(new GbaScreen(rom, machine))).bounds(x, 50 + i * 22, 250, 20).build();
            button.active = Files.exists(GbaClient.coreFile(type));
            addRenderableWidget(button);
        }
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("Más > (" + (page + 1) + "/" + pages + ")"), b -> {
                page = (page + 1) % pages;
                rebuildWidgets();
            }).bounds(x, height - 100, 250, 20).build());
        }
        if (!missingCores().isEmpty() && Platform.isWindows() && Platform.is64Bit()) {
            Button download = Button.builder(Component.literal("Descargar emuladores"), b -> downloadCores())
                    .bounds(x, height - 76, 250, 20).build();
            download.active = !downloading;
            addRenderableWidget(download);
        }
        addRenderableWidget(Button.builder(Component.literal("Abrir carpeta"),
                b -> Util.getPlatform().openUri(GbaClient.root().toUri())).bounds(x, height - 52, 123, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Actualizar"),
                b -> rebuildWidgets()).bounds(x + 127, height - 52, 123, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Controles y volumen"),
                b -> minecraft.setScreen(new ControlsScreen(this, machine))).bounds(x, height - 28, 250, 20).build());
    }

    private void downloadCores() {
        List<Path> targets = missingCores().stream().map(GbaClient::coreFile).distinct().toList();
        downloading = true;
        status = "Descargando de buildbot.libretro.com...";
        rebuildWidgets();
        CompletableFuture.runAsync(() -> {
            String result = "";
            for (Path target : targets) {
                try {
                    CoreDownloader.download(CoreDownloader.WINDOWS_X64 + target.getFileName() + ".zip", target);
                } catch (IOException e) {
                    result = "Error al descargar " + target.getFileName() + ": " + e.getMessage();
                }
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
        } else if (!missingCores().isEmpty()) {
            graphics.drawCenteredString(font, "Faltan emuladores en gbamod/core", width / 2, 34, 0xFF5555);
        } else if (roms.isEmpty()) {
            graphics.drawCenteredString(font, "Copia tus juegos en gbamod/roms", width / 2, 34, 0xAAAAAA);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
