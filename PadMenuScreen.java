package com.carlos.gbamod.client;

import com.carlos.gbamod.core.PadArt;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;

/** Menú que se puede manejar entero con el mando: moverse, aceptar y volver. */
abstract class PadMenuScreen extends Screen {
    protected final BlockPos machine;
    private Set<Integer> held;
    private int direction = -1;
    private long repeatAt, backSince;
    private boolean padUsed;
    private int focusX, focusY;

    protected PadMenuScreen(Component title, BlockPos machine) {
        super(title);
        this.machine = machine;
    }

    BlockPos machine() { return machine; }

    /** false mientras la pantalla está esperando a que se pulse un botón cualquiera. */
    protected boolean padNavigation() { return true; }

    /** Milisegundos que hay que mantener el botón de volver (0 = basta pulsarlo). */
    protected long backHold() { return 0; }

    /** Botones que la pantalla quiera usar para algo más. */
    protected void onPad(int code) { }

    @Override
    public void tick() {
        Set<Integer> now = minecraft.isWindowActive() ? Gamepad.pressed() : new HashSet<>();
        if (held == null || !padNavigation()) {
            held = now; // lo que ya venía pulsado no cuenta
            direction = -1;
            backSince = 0;
            return;
        }
        Set<Integer> before = held;
        held = now;

        if (padUsed && getFocused() == null) focusNearest();

        int wanted = now.contains(11) || now.contains(Gamepad.STICK_UP) ? 0
                : now.contains(12) || now.contains(Gamepad.STICK_RIGHT) ? 1
                : now.contains(13) || now.contains(Gamepad.STICK_DOWN) ? 2
                : now.contains(14) || now.contains(Gamepad.STICK_LEFT) ? 3 : -1;
        long time = System.currentTimeMillis();
        if (wanted != direction) {
            direction = wanted;
            repeatAt = time + 400;
            if (wanted >= 0) move(wanted);
        } else if (wanted >= 0 && time >= repeatAt) {
            repeatAt = time + 120;
            move(wanted);
        }

        // En los mandos de Nintendo aceptar es el botón de la derecha
        boolean nintendo = Gamepad.style() == PadArt.Style.SWITCH_PRO;
        int accept = nintendo ? 1 : 0, back = nintendo ? 0 : 1;

        if (now.contains(back)) {
            if (backHold() == 0) {
                if (!before.contains(back)) onClose();
            } else if (!before.contains(back)) {
                backSince = time;
            } else if (backSince > 0 && time - backSince >= backHold()) {
                backSince = 0;
                onClose();
            }
        } else {
            backSince = 0;
        }
        if (minecraft.screen != this) return;

        if (now.contains(accept) && !before.contains(accept)
                && getFocused() instanceof AbstractButton button && button.active && button.visible) {
            padUsed = true;
            button.playDownSound(minecraft.getSoundManager());
            button.onPress();
        }
        if (minecraft.screen != this) return;
        for (int code : now) {
            if (!before.contains(code)) onPad(code);
        }
    }

    private static boolean usable(GuiEventListener child) {
        return child instanceof AbstractButton button && button.visible && button.active;
    }

    private void focus(AbstractWidget widget) {
        setFocused(widget);
        focusX = widget.getX() + widget.getWidth() / 2;
        focusY = widget.getY() + widget.getHeight() / 2;
    }

    private void focusNearest() {
        AbstractWidget best = null;
        long bestScore = Long.MAX_VALUE;
        for (GuiEventListener child : children()) {
            if (!usable(child)) continue;
            AbstractWidget widget = (AbstractWidget) child;
            long dx = widget.getX() + widget.getWidth() / 2 - focusX;
            long dy = widget.getY() + widget.getHeight() / 2 - focusY;
            if (dx * dx + dy * dy < bestScore) {
                bestScore = dx * dx + dy * dy;
                best = widget;
            }
        }
        if (best != null) focus(best);
    }

    /** 0 arriba, 1 derecha, 2 abajo, 3 izquierda: salta al botón más cercano en esa dirección. */
    private void move(int way) {
        padUsed = true;
        if (!(getFocused() instanceof AbstractWidget from) || !usable(from)) {
            for (GuiEventListener child : children()) {
                if (usable(child)) {
                    focus((AbstractWidget) child);
                    return;
                }
            }
            return;
        }
        boolean vertical = way == 0 || way == 2;
        int sign = way == 1 || way == 2 ? 1 : -1;
        AbstractWidget best = null;
        double bestScore = Double.MAX_VALUE;
        for (GuiEventListener child : children()) {
            if (child == from || !usable(child)) continue;
            AbstractWidget to = (AbstractWidget) child;
            int dx = to.getX() * 2 + to.getWidth() - from.getX() * 2 - from.getWidth();
            int dy = to.getY() * 2 + to.getHeight() - from.getY() * 2 - from.getHeight();
            int along = (vertical ? dy : dx) * sign;
            if (along <= 0) continue;
            int gap = vertical
                    ? Math.max(0, Math.max(to.getX() - from.getX() - from.getWidth(), from.getX() - to.getX() - to.getWidth()))
                    : Math.max(0, Math.max(to.getY() - from.getY() - from.getHeight(), from.getY() - to.getY() - to.getHeight()));
            // moviéndose en horizontal solo se salta dentro de la misma zona
            double score = along + gap * (vertical ? 4 : 12) + Math.abs(vertical ? dx : dy) * 0.1;
            if (score < bestScore) {
                bestScore = score;
                best = to;
            }
        }
        if (best != null) focus(best);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
