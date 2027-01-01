package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Frames;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Elegir el marco de la vista Consola de la DS, viendo cómo es cada uno. */
class FrameScreen extends PadMenuScreen {
    private static final int PER_PAGE = 4, CELL = 92;

    private final Screen parent;
    private final List<DsFrame> shown = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private int page;

    FrameScreen(Screen parent, BlockPos machine) {
        super(Component.literal("Marco de la DS"), machine);
        this.parent = parent;
    }

    private Button add(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, w, 18).build());
    }

    @Override
    protected void init() {
        release();
        try {
            Files.createDirectories(DsFrame.folder());
        } catch (IOException e) {
            // sin carpeta solo queda el marco del mod
        }
        List<String> all = new ArrayList<>(List.of(""));
        all.addAll(Frames.list(DsFrame.folder()));
        int pages = (all.size() + PER_PAGE - 1) / PER_PAGE;
        page = Math.min(page, pages - 1);
        String chosen = DsFrame.chosen();
        int x = width / 2 - PER_PAGE * CELL / 2;
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < all.size(); i++) {
            String name = all.get(page * PER_PAGE + i);
            names.add(name);
            shown.add(DsFrame.load(name));
            String label = name.isEmpty() ? "Del mod" : name.replaceFirst("\\.[^.]+$", "");
            if (font.width(label) > CELL - 20) label = font.plainSubstrByWidth(label, CELL - 26) + "..";
            add((name.equals(chosen) ? "✔ " : "") + label, x + i * CELL + 2, 140, CELL - 4, () -> {
                GbaClient.bindings().setOption("ds.marco", name);
                rebuildWidgets();
            });
        }
        int left = width / 2 - 154;
        add("<", left, height - 26, 20, () -> { page--; rebuildWidgets(); }).active = page > 0;
        add(">", left + 24, height - 26, 20, () -> { page++; rebuildWidgets(); }).active = page < pages - 1;
        add("Abrir carpeta", left + 48, height - 26, 100, () -> Util.getPlatform().openUri(DsFrame.folder().toUri()));
        add("Actualizar", left + 152, height - 26, 76, this::rebuildWidgets);
        add("Volver", left + 232, height - 26, 76, this::onClose);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        int x = width / 2 - PER_PAGE * CELL / 2;
        for (int i = 0; i < shown.size(); i++) {
            DsFrame frame = shown.get(i);
            float scale = Math.min((CELL - 8f) / frame.width, 108f / frame.height);
            graphics.pose().pushPose();
            graphics.pose().translate(x + i * CELL + (CELL - frame.width * scale) / 2,
                    28 + (108 - frame.height * scale) / 2, 0);
            graphics.pose().scale(scale, scale, 1);
            frame.draw(graphics, font, java.util.Set.of());
            graphics.pose().popPose();
        }
        String[] help = {
                "Pon tus imágenes (PNG o JPG) en la carpeta y pulsa Actualizar.",
                "Elige una, abre un juego de DS en vista Consola",
                "y pulsa \"Ajustar marco\": cuatro clics y listo."};
        for (int i = 0; i < help.length; i++) {
            graphics.drawCenteredString(font, help[i], width / 2, 166 + i * 11, 0xAAAAAA);
        }
    }

    private void release() {
        shown.forEach(DsFrame::release);
        shown.clear();
        names.clear();
    }

    @Override
    public void removed() {
        release();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
