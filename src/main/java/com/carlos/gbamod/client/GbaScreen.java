package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Action;
import com.carlos.gbamod.core.Bindings;
import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.EmulatorThread;
import com.carlos.gbamod.core.GameList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

public class GbaScreen extends Screen {
    private final Path rom;
    private final ConsoleType type;
    private final BlockPos machine;
    private final ScreenTexture screen = new ScreenTexture();
    private final Bindings bindings = GbaClient.bindings();
    private final Set<Integer> keys = new HashSet<>();
    private Set<Action> before = EnumSet.noneOf(Action.class);
    private EmulatorThread emulator;
    private long comboSince;
    private int slot = 1;

    public GbaScreen(Path rom, BlockPos machine) {
        super(Component.literal(machine == null ? "Game Boy Advance" : "Máquina arcade"));
        this.machine = machine;
        this.rom = rom;
        this.type = ConsoleType.of(rom);
    }

    BlockPos machine() { return machine; }

    @Override
    protected void init() {
        keys.clear();
        if (emulator != null) return; // init() se repite al cambiar el tamaño de la ventana
        emulator = new EmulatorThread(GbaClient.coreFile(type), rom, GbaClient.saves());
        if (machine != null) emulator.enableTap();
        before = actions(Gamepad.pressed()); // lo que ya venía pulsado no cuenta
        slot = GameList.slot(GbaClient.saves(), rom.getFileName().toString());
        emulator.setSlot(slot);
        emulator.start();
    }

    /** Qué acciones están activas ahora mismo, juntando teclado y mando. */
    private Set<Action> actions(Set<Integer> pad) {
        Set<Action> active = EnumSet.noneOf(Action.class);
        for (Action action : Action.values()) {
            if (keys.contains(bindings.get(action, type, false)) || pad.contains(bindings.get(action, type, true))) {
                active.add(action);
            }
        }
        if (pad.contains(Gamepad.STICK_UP)) active.add(Action.UP);
        if (pad.contains(Gamepad.STICK_DOWN)) active.add(Action.DOWN);
        if (pad.contains(Gamepad.STICK_LEFT)) active.add(Action.LEFT);
        if (pad.contains(Gamepad.STICK_RIGHT)) active.add(Action.RIGHT);
        return active;
    }

    /** Devuelve false si se ha pedido salir. */
    private boolean input() {
        Set<Integer> pad = minecraft.isWindowActive() ? Gamepad.pressed() : new HashSet<>();
        Set<Action> now = actions(pad);

        int mask = 0;
        for (Action action : now) {
            if (action.button >= 0) mask |= 1 << action.button;
        }
        emulator.setButtons(mask);
        emulator.setFastForward(now.contains(Action.FAST));
        if (now.contains(Action.SLOT) && !before.contains(Action.SLOT)) {
            slot = slot % 3 + 1;
            emulator.setSlot(slot);
            GameList.setSlot(GbaClient.saves(), rom.getFileName().toString(), slot);
        }
        if (now.contains(Action.SAVE) && !before.contains(Action.SAVE)) emulator.requestSaveState();
        if (now.contains(Action.LOAD) && !before.contains(Action.LOAD)) emulator.requestLoadState();

        // Con el mando también se sale manteniendo Select + Start un segundo
        boolean combo = pad.contains(bindings.get(Action.SELECT, type, true))
                && pad.contains(bindings.get(Action.START, type, true));
        if (!combo) comboSince = 0;
        else if (comboSince == 0) comboSince = System.currentTimeMillis();
        boolean exit = now.contains(Action.EXIT) && !before.contains(Action.EXIT)
                || combo && System.currentTimeMillis() - comboSince > 1000;
        before = now;
        return !exit;
    }

    /** Fondo liso: el desenfoque normal de Minecraft gasta rendimiento en cada fotograma. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xE0101018);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (emulator == null) return;
        if (!input()) {
            onClose();
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        emulator.setVolume(bindings.volume() / 100f * minecraft.options.getSoundSourceVolume(SoundSource.MASTER));

        EmulatorThread.Frame frame = emulator.pollFrame();
        if (frame != null) {
            screen.upload(frame.pixels(), frame.width(), frame.height(), frame.aspect());
            if (machine != null) ArcadeClient.show(machine, frame);
        }
        if (machine != null) {
            short[] block;
            while ((block = emulator.pollAudio()) != null) ArcadeClient.sendAudio(machine, block);
        }

        // Ampliar la pantalla manteniendo la proporción de la consola
        int h = (int) Math.min(height - 40f, (width - 20f) / screen.aspect);
        int w = (int) (h * screen.aspect);
        int left = (width - w) / 2;
        int top = (height - h) / 2 - 8;
        graphics.fill(left - 4, top - 4, left + w + 4, top + h + 4, 0xFF303040);
        if (screen.id() != null) {
            graphics.blit(screen.id(), left, top, w, h, 0, 0,
                    screen.width(), screen.height(), screen.width(), screen.height());
        }

        String error = emulator.error();
        if (error != null) {
            graphics.drawCenteredString(font, "Error: " + error, width / 2, top + h / 2, 0xFF5555);
        }
        graphics.drawCenteredString(font, "Esc o Select+Start (1 s) = volver a la lista",
                width / 2, top + h + 8, 0xAAAAAA);
        graphics.drawString(font, emulator.message(), 4, 4, 0xFFFF55);
        String chosen = "Hueco " + slot + "/3";
        graphics.drawString(font, chosen, width - font.width(chosen) - 4, 4, 0xFFFFFF);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        keys.add(keyCode);
        return super.keyPressed(keyCode, scanCode, modifiers) || true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        keys.remove(keyCode);
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(new RomListScreen(machine));
    }

    /** Se llama siempre que la pantalla se cierra, sea por Esc o por otra causa. */
    @Override
    public void removed() {
        if (emulator != null) {
            emulator.shutdown();
            emulator = null;
            screen.release();
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
