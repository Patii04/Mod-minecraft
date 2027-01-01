package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Action;
import com.carlos.gbamod.core.Bindings;
import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.PadArt;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Cambiar los botones del teclado y del mando, y el volumen del emulador. */
public class ControlsScreen extends PadMenuScreen {
    private final Screen parent;
    private final Bindings bindings = GbaClient.bindings();
    private boolean pad;
    private ConsoleType profile;
    private Action waiting;
    private Set<Integer> before = new HashSet<>();
    private final Set<Integer> keys = new LinkedHashSet<>();
    private final Map<Action, Button> shown = new EnumMap<>(Action.class);

    ControlsScreen(Screen parent, BlockPos machine) {
        super(Component.literal("Controles"), machine);
        this.parent = parent;
    }

    /** Mientras espera un botón, el mando no mueve el menú. */
    @Override
    protected boolean padNavigation() { return waiting == null; }

    private String codeName(int code) {
        if (pad) return Gamepad.name(code);
        return code < 0 ? "-" : InputConstants.Type.KEYSYM.getOrCreate(code).getDisplayName().getString();
    }

    private Button add(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, w, 18).build());
    }

    @Override
    protected void init() {
        int x = width / 2 - 180;
        add("Teclado", x, 24, 60, () -> { pad = false; waiting = null; rebuildWidgets(); }).active = pad;
        add("Mando", x + 62, 24, 60, () -> {
            waiting = null;
            if (!Gamepad.nonStandard()) {
                minecraft.setScreen(new PadScreen(this, machine));
                return;
            }
            pad = true; // mando raro: se configura con la lista
            rebuildWidgets();
        }).active = !pad;
        add("Consola: " + (profile == null ? "Todas" : profile.label), x + 124, 24, 146, () -> {
            int next = profile == null ? 0 : profile.ordinal() + 1;
            profile = next < ConsoleType.values().length ? ConsoleType.values()[next] : null;
            waiting = null;
            rebuildWidgets();
        });

        boolean fast = !"no".equals(bindings.option("ds.rapida", "si"));
        add("DS rápida: " + (fast ? "Sí" : "No"), x + 272, 24, 88, () -> { // se aplica al reiniciar Minecraft
            bindings.setOption("ds.rapida", fast ? "no" : "si");
            rebuildWidgets();
        });

        Action[] actions = Action.values();
        shown.clear();
        for (int i = 0; i < actions.length; i++) {
            Action action = actions[i];
            String value = action == waiting ? "..." : codeName(bindings.get(action, profile, pad));
            if (!pad && action == Action.EXIT) value = "Esc";
            Button button = add(action.label + ": " + value, x + (i % 3) * 121, 46 + (i / 3) * 19, 119, () -> {
                waiting = action;
                before = Gamepad.pressed();
                rebuildWidgets();
            });
            button.active = pad || action != Action.EXIT;
            shown.put(action, button);
        }

        int bottom = height - 22;
        add("Restaurar por defecto", x, bottom, 130, () -> { bindings.reset(profile, pad); rebuildWidgets(); });
        add("Vol -", x + 134, bottom, 40, () -> bindings.setVolume(bindings.volume() - 10));
        add("Vol +", x + 236, bottom, 40, () -> bindings.setVolume(bindings.volume() + 10));
        add("Volver", x + 280, bottom, 80, this::onClose);
    }

    private void assign(int code) {
        bindings.set(waiting, profile, pad, code);
        waiting = null;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        if (waiting == null) return;
        Set<Integer> now = Gamepad.pressed();
        for (int code : now) {
            if (before.contains(code)) continue;
            if (pad) {
                assign(code);
                return;
            }
            if (code == (Gamepad.style() == PadArt.Style.SWITCH_PRO ? 0 : 1)) { // cancelar con el mando
                waiting = null;
                rebuildWidgets();
                return;
            }
        }
        before = now;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        keys.add(keyCode);
        if (waiting != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                waiting = null;
                rebuildWidgets();
            } else if (!pad) {
                assign(keyCode);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        keys.remove(keyCode);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        // En azul lo que se está pulsando ahora, para probar que todo responde
        Set<Integer> down = pad ? Gamepad.pressed() : keys;
        shown.forEach((action, button) -> {
            if (!down.contains(bindings.get(action, profile, pad))) return;
            graphics.fill(button.getX(), button.getY(), button.getX() + button.getWidth(),
                    button.getY() + button.getHeight(), 0x8035A7FF);
            graphics.renderOutline(button.getX(), button.getY(), button.getWidth(), button.getHeight(), 0xFF35A7FF);
        });
        String now = (pad ? Gamepad.pressed() : keys).stream().map(this::codeName).collect(Collectors.joining(", "));
        graphics.drawCenteredString(font, "Pulsando: " + (now.isEmpty() ? "-" : now), width / 2, height - 36, 0xFFFF55);
        graphics.drawCenteredString(font, bindings.volume() + "%", width / 2 + 25, height - 17, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
