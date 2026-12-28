package com.carlos.gbamod.client;

import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.EmulatorThread;
import com.carlos.gbamod.core.GbaCore;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;

public class GbaScreen extends Screen {
    private final Path rom;
    private final ConsoleType type;
    private final BlockPos machine;
    private final ScreenTexture screen = new ScreenTexture();
    private EmulatorThread emulator;
    private int buttons;

    public GbaScreen(Path rom, BlockPos machine) {
        super(Component.literal(machine == null ? "Game Boy Advance" : "Máquina arcade"));
        this.machine = machine;
        this.rom = rom;
        this.type = ConsoleType.of(rom);
    }

    BlockPos machine() { return machine; }

    @Override
    protected void init() {
        buttons = 0;
        if (emulator != null) {
            emulator.setButtons(0);
            return; // init() se repite al cambiar el tamaño de la ventana
        }
        emulator = new EmulatorThread(GbaClient.coreFile(type), rom, GbaClient.saves());
        emulator.start();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        emulator.setVolume(minecraft.options.getSoundSourceVolume(SoundSource.MASTER));

        EmulatorThread.Frame frame = emulator.pollFrame();
        if (frame != null) {
            screen.upload(frame.pixels(), frame.width(), frame.height(), frame.aspect());
            if (machine != null) ArcadeClient.show(machine, frame);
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
        graphics.drawCenteredString(font, help(), width / 2, top + h + 8, 0xAAAAAA);
        graphics.drawString(font, emulator.message(), 4, 4, 0xFFFF55);
    }

    private String help() {
        String keys = switch (type) {
            case GB, GBC, NES -> "X=A  Z=B";
            case GBA -> "X=A  Z=B  A=L  S=R";
            case SNES -> "X=A  Z=B  V=X  C=Y  A=L  S=R";
            case VIRTUAL_BOY -> "X=A  Z=B  A=L  S=R  IJKL=cruceta derecha";
        };
        return keys + "  Intro=Start  Borrar=Select  Tab=rápido  F5/F8=estado  Esc=salir";
    }

    private static int buttonFor(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_X -> GbaCore.A;
            case GLFW.GLFW_KEY_Z -> GbaCore.B;
            case GLFW.GLFW_KEY_C -> GbaCore.Y;
            case GLFW.GLFW_KEY_V -> GbaCore.X;
            case GLFW.GLFW_KEY_I -> GbaCore.UP2;
            case GLFW.GLFW_KEY_K -> GbaCore.DOWN2;
            case GLFW.GLFW_KEY_J -> GbaCore.LEFT2;
            case GLFW.GLFW_KEY_L -> GbaCore.RIGHT2;
            case GLFW.GLFW_KEY_A -> GbaCore.L;
            case GLFW.GLFW_KEY_S -> GbaCore.R;
            case GLFW.GLFW_KEY_ENTER -> GbaCore.START;
            case GLFW.GLFW_KEY_BACKSPACE -> GbaCore.SELECT;
            case GLFW.GLFW_KEY_UP -> GbaCore.UP;
            case GLFW.GLFW_KEY_DOWN -> GbaCore.DOWN;
            case GLFW.GLFW_KEY_LEFT -> GbaCore.LEFT;
            case GLFW.GLFW_KEY_RIGHT -> GbaCore.RIGHT;
            default -> -1;
        };
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int button = buttonFor(keyCode);
        if (button >= 0) {
            buttons |= 1 << button;
            emulator.setButtons(buttons);
            return true;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_TAB -> emulator.setFastForward(true);
            case GLFW.GLFW_KEY_F5 -> emulator.requestSaveState();
            case GLFW.GLFW_KEY_F8 -> emulator.requestLoadState();
            default -> { return super.keyPressed(keyCode, scanCode, modifiers); }
        }
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        int button = buttonFor(keyCode);
        if (button >= 0) {
            buttons &= ~(1 << button);
            emulator.setButtons(buttons);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            emulator.setFastForward(false);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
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
