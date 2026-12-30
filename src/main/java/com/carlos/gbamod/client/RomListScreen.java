package com.carlos.gbamod.client;

import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.CoreDownloader;
import com.carlos.gbamod.core.GameList;
import com.sun.jna.Platform;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public class RomListScreen extends PadMenuScreen {
    /** El filtro de consola se recuerda al volver de un juego. */
    private static ConsoleType console;

    private final boolean onlyGba;
    private final List<Button> rows = new ArrayList<>();
    private List<Path> roms = List.of(), shown = List.of();
    private List<String> recent = List.of();
    private Button previous, next;
    private String search = "";
    private int page, pages = 1;
    private boolean downloading;
    private String status = "";

    public RomListScreen(BlockPos machine) {
        super(Component.literal(machine == null ? "Game Boy Advance" : "Máquina arcade"), machine);
        this.onlyGba = machine == null;
    }

    private static Path recentFile() { return GbaClient.root().resolve("recientes.txt"); }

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

    private Button add(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        try (Stream<Path> files = Files.list(GbaClient.roms())) {
            roms = files.filter(this::accepts).toList();
        } catch (IOException e) {
            roms = List.of();
        }
        recent = GameList.recent(recentFile());

        int x = width / 2 - 125;
        int searchX = x;
        if (!onlyGba) {
            add(console == null ? "Todas" : console.label, x, 42, 110, () -> {
                int value = console == null ? 0 : console.ordinal() + 1;
                console = value < ConsoleType.values().length ? ConsoleType.values()[value] : null;
                page = 0;
                rebuildWidgets();
            });
            searchX = x + 114;
        }
        EditBox box = new EditBox(font, searchX, 43, x + 250 - searchX, 18, Component.literal("Buscar"));
        box.setHint(Component.literal("Buscar..."));
        box.setValue(search);
        box.setResponder(value -> {
            search = value;
            page = 0;
            refresh();
        });
        addRenderableWidget(box);

        // "Continuar": el último juego, justo donde se dejó
        Path last = recent.isEmpty() ? null : roms.stream()
                .filter(rom -> rom.getFileName().toString().equals(recent.get(0))).findFirst().orElse(null);
        int listTop = 66;
        if (last != null) {
            add("▶ Continuar: " + last.getFileName(), x, 66, 250, () -> play(last, true))
                    .active = Files.exists(GbaClient.coreFile(ConsoleType.of(last)));
            listTop = 90;
        }
        int perPage = Math.max(1, (height - listTop - 80) / 22);
        rows.clear();
        for (int i = 0; i < perPage; i++) {
            int row = i;
            rows.add(add("", x, listTop + i * 22, 250, () -> open(page * rows.size() + row)));
        }
        previous = add("< Anterior", x, height - 74, 80, () -> turn(-1));
        next = add("Siguiente >", x + 170, height - 74, 80, () -> turn(1));

        add("Abrir carpeta", x, height - 50, 123, () -> Util.getPlatform().openUri(GbaClient.root().toUri()));
        add("Actualizar", x + 127, height - 50, 123, () -> rebuildWidgets());
        boolean canDownload = !missingCores().isEmpty() && Platform.isWindows() && Platform.is64Bit();
        add("Controles y volumen", x, height - 26, canDownload ? 123 : 250,
                () -> minecraft.setScreen(new ControlsScreen(this, machine)));
        if (canDownload) add("Bajar emuladores", x + 127, height - 26, 123, this::downloadCores).active = !downloading;
        refresh();
    }

    /** Actualiza las filas sin rehacer la pantalla, para no perder lo que se está escribiendo. */
    private void refresh() {
        shown = GameList.filter(roms, console, search, recent);
        pages = Math.max(1, (shown.size() + rows.size() - 1) / rows.size());
        page = Math.min(page, pages - 1);
        for (int i = 0; i < rows.size(); i++) {
            Button row = rows.get(i);
            int index = page * rows.size() + i;
            row.visible = index < shown.size();
            if (!row.visible) continue;
            Path rom = shown.get(index);
            ConsoleType type = ConsoleType.of(rom);
            String name = rom.getFileName().toString();
            String mark = recent.contains(name) ? "★ " : "";
            row.setMessage(Component.literal(mark + (console == null && !onlyGba ? "[" + type.label + "] " : "") + name));
            row.active = Files.exists(GbaClient.coreFile(type));
        }
        previous.visible = next.visible = pages > 1;
    }

    private void turn(int way) {
        page = Math.floorMod(page + way, pages);
        refresh();
    }

    private void open(int index) {
        if (index < shown.size()) play(shown.get(index), false);
    }

    private void play(Path rom, boolean resume) {
        GameList.played(recentFile(), rom.getFileName().toString());
        minecraft.setScreen(new GbaScreen(rom, machine, resume));
    }

    /** LB/RB (L1/R1) pasan de página. */
    @Override
    protected void onPad(int code) {
        if (pages > 1 && code == 4) turn(-1);
        if (pages > 1 && code == 5) turn(1);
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
        graphics.drawCenteredString(font, title, width / 2, 16, 0xFFFFFF);
        if (!status.isEmpty()) {
            graphics.drawCenteredString(font, status, width / 2, 30, 0xFFFF55);
        } else if (!missingCores().isEmpty()) {
            graphics.drawCenteredString(font, "Faltan emuladores en gbamod/core", width / 2, 30, 0xFF5555);
        } else if (roms.isEmpty()) {
            graphics.drawCenteredString(font, "Copia tus juegos en gbamod/roms", width / 2, 30, 0xAAAAAA);
        } else if (shown.isEmpty()) {
            graphics.drawCenteredString(font, "No hay juegos con ese filtro", width / 2, 30, 0xAAAAAA);
        }
        if (pages > 1) {
            graphics.drawCenteredString(font, (page + 1) + " / " + pages, width / 2, height - 68, 0xFFFFFF);
        }
    }
}
