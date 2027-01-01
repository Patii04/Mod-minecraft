package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Action;
import com.carlos.gbamod.core.Bindings;
import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.PadArt;
import com.carlos.gbamod.core.PadLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Controles del mando sobre un dibujo: el botón pulsado se ilumina y se cambia pinchándolo. */
class PadScreen extends PadMenuScreen {
    private final Screen parent;
    private final Bindings bindings = GbaClient.bindings();
    private final ScreenTexture art = new ScreenTexture();
    private ConsoleType profile;
    private Integer picking;
    private List<PadArt.Spot> spots = List.of();
    private Set<Integer> drawnPressed;
    private PadArt.Style drawnStyle;
    private int left, top;
    private final Set<Integer> keys = new HashSet<>();

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        keys.add(keyCode);
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        keys.remove(keyCode);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    PadScreen(Screen parent, BlockPos machine) {
        super(Component.literal("Controles del mando"), machine);
        this.parent = parent;
    }

    /** Se mantiene para volver, así se puede pulsar B para verlo iluminarse. */
    @Override
    protected long backHold() { return picking == null ? 700 : 0; }

    private Button add(String label, int x, int y, int w, int h, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left + x, top + y, w, h).build());
    }

    @Override
    protected void init() {
        left = (width - PadLayout.WIDTH) / 2;
        top = (height - PadLayout.HEIGHT) / 2;
        if (picking != null) {
            initPicker();
            return;
        }
        PadArt.Style style = Gamepad.style();
        int tab = 132;
        for (PadArt.Style each : PadArt.Style.values()) {
            add(each.label, tab, 4, 66, 16, () -> {
                bindings.setStyle(each);
                rebuildWidgets();
            }).active = each != style;
            tab += 68;
        }
        for (PadLayout.Label label : PadLayout.labels(style, profile)) {
            String text = PadLayout.text(style, label.code(), bindings, profile);
            int w = font.width(text) + 8;
            int x = switch (label.anchor()) {
                case LEFT -> label.x();
                case RIGHT -> label.x() - w;
                case CENTER -> label.x() - w / 2;
            };
            Button button = add(text, x, label.y(), w, 14, () -> pick(label.code()));
            button.active = label.code() >= 0 && label.code() != 11;
        }
        add("Consola: " + (profile == null ? "Todas" : profile.label), 8, 188, 150, 18, () -> {
            int next = profile == null ? 0 : profile.ordinal() + 1;
            profile = next < ConsoleType.values().length ? ConsoleType.values()[next] : null;
            rebuildWidgets();
        });
        add("Por defecto", 164, 188, 90, 18, () -> {
            bindings.reset(profile, true);
            rebuildWidgets();
        });
        add("Volver", 260, 188, 72, 18, this::onClose);
    }

    private void initPicker() {
        int i = 0;
        for (Action action : Action.values()) {
            add(action.label, 10 + (i % 4) * 81, 27 + (i / 4) * 19, 79, 18, () -> {
                bindings.assign(action, profile, true, picking);
                closePicker();
            });
            i++;
        }
        add("Nada", 10 + (i % 4) * 81, 27 + (i / 4) * 19, 79, 18, () -> {
            bindings.clear(profile, true, picking);
            closePicker();
        });
        add("Cancelar", 228, 188, 104, 18, this::closePicker);
    }

    private void pick(int code) {
        picking = code;
        rebuildWidgets();
    }

    private void closePicker() {
        picking = null;
        rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (picking != null || button != 0) return false;
        double x = mouseX - left - PadLayout.ART_X, y = mouseY - top - PadLayout.ART_Y;
        for (PadArt.Spot spot : spots) {
            if (spot.contains(x, y)) {
                pick(spot.code());
                return true;
            }
        }
        return false;
    }

    private void updateArt() {
        Set<Integer> pressed = new HashSet<>(minecraft.isWindowActive() ? Gamepad.pressed() : Set.of());
        // Probar también el teclado: se ilumina el botón del mando que hace lo mismo
        for (Action action : Action.values()) {
            if (keys.contains(bindings.get(action, profile, false))) {
                int code = bindings.get(action, profile, true);
                if (code >= 0) pressed.add(code);
            }
        }
        PadArt.Style style = Gamepad.style();
        if (art.id() != null && style == drawnStyle && pressed.equals(drawnPressed)) return;
        drawnStyle = style;
        drawnPressed = pressed;
        PadArt.Image image = PadArt.draw(style, pressed);
        spots = image.spots();
        int[] pixels = image.pixels().clone();
        for (int i = 0; i < pixels.length; i++) { // la textura quiere rojo y azul al revés
            int c = pixels[i];
            pixels[i] = c & 0xFF00FF00 | (c >> 16) & 0xFF | (c & 0xFF) << 16;
        }
        art.upload(pixels, PadArt.WIDTH, PadArt.HEIGHT, (float) PadArt.WIDTH / PadArt.HEIGHT);
    }

    private static void bevel(GuiGraphics g, int x, int y, int w, int h, int fill, int light, int dark) {
        g.fill(x, y, x + w, y + h, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, light);
        g.fill(x + 2, y + 2, x + w - 1, y + h - 1, dark);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, fill);
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int x = x0 + Math.round((x1 - x0) * (float) i / steps);
            int y = y0 + Math.round((y1 - y0) * (float) i / steps);
            g.fill(x, y, x + 1, y + 1, 0xFF3C3C3C);
        }
    }

    /** Panel como el del inventario, con el mando y las líneas debajo de las etiquetas. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xC0101018);
        bevel(graphics, left, top, PadLayout.WIDTH, PadLayout.HEIGHT, 0xFFC6C6C6, 0xFFFFFFFF, 0xFF555555);
        bevel(graphics, left + 8, top + 24, PadLayout.WIDTH - 16, 160, PadArt.BACKGROUND, 0xFF373737, 0xFFFFFFFF);
        if (picking != null) return;

        updateArt();
        graphics.blit(art.id(), left + PadLayout.ART_X, top + PadLayout.ART_Y, PadArt.WIDTH, PadArt.HEIGHT,
                0, 0, PadArt.WIDTH, PadArt.HEIGHT, PadArt.WIDTH, PadArt.HEIGHT);
        for (PadLayout.Label label : PadLayout.labels(drawnStyle, profile)) {
            int w = font.width(PadLayout.text(drawnStyle, label.code(), bindings, profile)) + 8;
            int x = switch (label.anchor()) {
                case LEFT -> left + label.x() + w;
                case RIGHT -> left + label.x() - w;
                case CENTER -> left + label.x();
            };
            int y = top + label.y() + (label.anchor() == PadLayout.Anchor.CENTER ? 13 : 7);
            int[] path = label.path();
            for (int i = 0; i < path.length; i += 2) {
                line(graphics, x, y, left + path[i], top + path[i + 1]);
                x = left + path[i];
                y = top + path[i + 1];
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        PadArt.Style style = Gamepad.style();
        if (picking == null) {
            graphics.drawString(font, title, left + 9, top + 9, 0x404040, false);
            String hint = "Mantén " + PadLayout.buttonName(style, style == PadArt.Style.SWITCH_PRO ? 0 : 1) + " para volver";
            graphics.drawString(font, hint, left + (PadLayout.WIDTH - font.width(hint)) / 2, top + 173, 0x303030, false);
        } else {
            graphics.drawString(font, "¿Qué hace " + PadLayout.buttonName(style, picking) + "?",
                    left + 9, top + 9, 0x404040, false);
        }
    }

    @Override
    public void removed() {
        art.release();
    }

    @Override
    public void onClose() {
        if (picking != null) closePicker();
        else minecraft.setScreen(parent);
    }
}
