package com.carlos.gbamod.client;

import com.carlos.gbamod.core.EmulatorThread;
import com.carlos.gbamod.core.GbaCore;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;

public class GbaScreen extends Screen {
    private final Path rom;
    private final int[] pixels = new int[GbaCore.WIDTH * GbaCore.HEIGHT];
    private EmulatorThread emulator;
    private DynamicTexture texture;
    private ResourceLocation textureId;
    private int buttons;

    public GbaScreen(Path rom) {
        super(Component.literal("GBA"));
        this.rom = rom;
    }

    @Override
    protected void init() {
        buttons = 0;
        if (emulator != null) {
            emulator.setButtons(0);
            return; // init() se repite al cambiar el tamaño de la ventana
        }
        texture = new DynamicTexture(new NativeImage(GbaCore.WIDTH, GbaCore.HEIGHT, true));
        textureId = minecraft.getTextureManager().register("gbamod_screen", texture);
        emulator = new EmulatorThread(GbaClient.coreFile(), rom, GbaClient.saves());
        emulator.start();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        emulator.setVolume(minecraft.options.getSoundSourceVolume(SoundSource.MASTER));

        NativeImage image = texture.getPixels();
        if (image != null && emulator.copyFrame(pixels)) {
            for (int y = 0; y < GbaCore.HEIGHT; y++) {
                for (int x = 0; x < GbaCore.WIDTH; x++) {
                    image.setPixelRGBA(x, y, pixels[y * GbaCore.WIDTH + x]);
                }
            }
            texture.upload();
        }

        // Ampliar la pantalla manteniendo la proporción 3:2
        float scale = Math.min((width - 20f) / GbaCore.WIDTH, (height - 40f) / GbaCore.HEIGHT);
        int w = (int) (GbaCore.WIDTH * scale);
        int h = (int) (GbaCore.HEIGHT * scale);
        int left = (width - w) / 2;
        int top = (height - h) / 2 - 8;
        graphics.fill(left - 4, top - 4, left + w + 4, top + h + 4, 0xFF303040);
        graphics.blit(textureId, left, top, w, h, 0, 0,
                GbaCore.WIDTH, GbaCore.HEIGHT, GbaCore.WIDTH, GbaCore.HEIGHT);

        String error = emulator.error();
        if (error != null) {
            graphics.drawCenteredString(font, "Error: " + error, width / 2, top + h / 2, 0xFF5555);
        }
        graphics.drawCenteredString(font,
                "X=A  Z=B  A=L  S=R  Intro=Start  Borrar=Select  Tab=rápido  F5/F8=estado  Esc=salir",
                width / 2, top + h + 8, 0xAAAAAA);
        graphics.drawString(font, emulator.message(), 4, 4, 0xFFFF55);
    }

    private static int buttonFor(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_X -> GbaCore.A;
            case GLFW.GLFW_KEY_Z -> GbaCore.B;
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
            minecraft.getTextureManager().release(textureId);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
