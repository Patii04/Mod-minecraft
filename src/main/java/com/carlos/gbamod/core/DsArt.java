package com.carlos.gbamod.core;

import java.util.ArrayList;
import java.util.List;

/** Consola de dos pantallas en pixel art (diseño propio). Todo son rectángulos en color ARGB. */
public final class DsArt {
    public static final int WIDTH = 400, HEIGHT = 424;
    public static final int SCREEN_X = 72, TOP_Y = 8, BOTTOM_Y = 228;

    public record Rect(int x, int y, int w, int h, int color) { }
    /** Botón que se ilumina al pulsarlo. */
    public record Spot(Action action, int x, int y, int w, int h) { }
    public record Label(String text, int x, int y, int color) { }

    private static final int OUTLINE = 0xFF100C1C, SHELL = 0xFF4B3F7A, SHINE = 0xFF6B5DA6, SHADE = 0xFF342B58,
            BEZEL = 0xFF17131F, KEY = 0xFF221D30, KEY_SHINE = 0xFF3D3553, TEXT = 0xFFE8E4F4;

    public static final List<Rect> RECTS = new ArrayList<>();
    public static final List<Spot> SPOTS = new ArrayList<>();
    public static final List<Label> LABELS = new ArrayList<>();

    static {
        // Tapa, bisagra y base
        panel(0, 0, WIDTH, 206);
        rect(24, 204, WIDTH - 48, 20, OUTLINE);
        rect(26, 206, WIDTH - 52, 16, SHADE);
        rect(26, 208, WIDTH - 52, 3, SHINE);
        panel(0, 222, WIDTH, HEIGHT - 222);
        // Marcos de las pantallas
        rect(SCREEN_X - 6, TOP_Y - 5, DsView.WIDTH + 12, DsView.HEIGHT + 10, BEZEL);
        rect(SCREEN_X - 6, BOTTOM_Y - 4, DsView.WIDTH + 12, DsView.HEIGHT + 6, BEZEL);
        // Altavoces: cuadraditos
        for (int side : new int[]{18, WIDTH - 46}) {
            for (int row = 0; row < 4; row++) {
                for (int col = 0; col < 4; col++) rect(side + col * 8, 84 + row * 8, 4, 4, OUTLINE);
            }
        }
        // Cruceta
        rect(24, 262, 20, 56, OUTLINE);
        rect(6, 280, 56, 20, OUTLINE);
        rect(26, 264, 16, 52, KEY);
        rect(8, 282, 52, 16, KEY);
        spot(Action.UP, 26, 264, 16, 18);
        spot(Action.DOWN, 26, 298, 16, 18);
        spot(Action.LEFT, 8, 282, 18, 16);
        spot(Action.RIGHT, 42, 282, 18, 16);
        // Botones de acción
        round(Action.X, "X", 353, 252, 0xFF3F7FD9);
        round(Action.Y, "Y", 332, 273, 0xFF3FA45B);
        round(Action.A, "A", 374, 273, 0xFFD24B4B);
        round(Action.B, "B", 353, 294, 0xFFD9A62F);
        small(Action.START, "START", 336, 342);
        small(Action.SELECT, "SELECT", 336, 364);
        shoulder(Action.L, "L", 30);
        shoulder(Action.R, "R", WIDTH - 66);
        // Luz de encendido
        rect(20, 394, 8, 8, OUTLINE);
        rect(22, 396, 4, 4, 0xFF5CFF7A);
    }

    private DsArt() { }

    private static void rect(int x, int y, int w, int h, int color) {
        RECTS.add(new Rect(x, y, w, h, color));
    }

    /** Placa con las esquinas recortadas, brillo arriba y sombra abajo. */
    private static void panel(int x, int y, int w, int h) {
        rect(x + 6, y, w - 12, h, OUTLINE);
        rect(x + 2, y + 2, w - 4, h - 4, OUTLINE);
        rect(x, y + 6, w, h - 12, OUTLINE);
        rect(x + 8, y + 2, w - 16, h - 4, SHELL);
        rect(x + 4, y + 4, w - 8, h - 8, SHELL);
        rect(x + 2, y + 8, w - 4, h - 16, SHELL);
        rect(x + 8, y + 2, w - 16, 3, SHINE);
        rect(x + 8, y + h - 6, w - 16, 4, SHADE);
    }

    private static void spot(Action action, int x, int y, int w, int h) {
        SPOTS.add(new Spot(action, x, y, w, h));
    }

    private static void round(Action action, String text, int x, int y, int color) {
        rect(x + 4, y - 1, 12, 22, OUTLINE);
        rect(x - 1, y + 4, 22, 12, OUTLINE);
        rect(x + 1, y + 1, 18, 18, OUTLINE);
        rect(x + 4, y + 1, 12, 18, color);
        rect(x + 1, y + 4, 18, 12, color);
        rect(x + 2, y + 2, 16, 16, color);
        spot(action, x + 2, y + 2, 16, 16);
        LABELS.add(new Label(text, x + 7, y + 6, 0xFFFFFFFF));
    }

    private static void small(Action action, String text, int x, int y) {
        rect(x, y, 14, 14, OUTLINE);
        rect(x + 2, y + 2, 10, 10, KEY_SHINE);
        spot(action, x + 2, y + 2, 10, 10);
        LABELS.add(new Label(text, x + 18, y + 3, TEXT));
    }

    private static void shoulder(Action action, String text, int x) {
        rect(x, 228, 36, 16, OUTLINE);
        rect(x + 2, 230, 32, 12, KEY);
        spot(action, x + 2, 230, 32, 12);
        LABELS.add(new Label(text, x + 15, 232, TEXT));
    }
}
