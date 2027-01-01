package com.carlos.gbamod.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Consola de dos pantallas en pixel art (diseño propio). Todo son rectángulos en color ARGB, sobre una
 * rejilla de "píxeles gordos" de 2 unidades.
 */
public final class DsArt {
    public static final int WIDTH = 400, HEIGHT = 424;
    public static final int SCREEN_X = 72, TOP_Y = 8, BOTTOM_Y = 228;
    /** Azul con el que se ilumina lo que se pulsa. */
    public static final int PRESSED = 0xFF35A7FF;

    public record Rect(int x, int y, int w, int h, int color) { }
    /** Zona que se ilumina al pulsar un botón; las redondas se dibujan como círculo. */
    public record Spot(Action action, int x, int y, int w, int h, boolean round) { }
    public record Label(String text, int x, int y, int color) { }

    private static final int OUTLINE = 0xFF080A12, EDGE = 0xFF8D97B5, SHELL_TOP = 0xFF4A5274,
            SHELL_BOTTOM = 0xFF262B42, SHADE = 0xFF171A2A, BEZEL = 0xFF0C0E18, BEZEL_EDGE = 0xFF5D6788,
            KEY_DARK = 0xFF0E1019, KEY = 0xFF232839, KEY_LIGHT = 0xFF4A5372, CYAN = 0xFF4FE3E0,
            CYAN_DARK = 0xFF1F7F86, TEXT = 0xFFE6ECFF;

    public static final List<Rect> RECTS = new ArrayList<>();
    public static final List<Spot> SPOTS = new ArrayList<>();
    public static final List<Label> LABELS = new ArrayList<>();

    static {
        lid();
        hinge();
        base();
        screenFrame(SCREEN_X, TOP_Y);
        screenFrame(SCREEN_X, BOTTOM_Y);
        speaker(12);
        speaker(WIDTH - 52);
        dpad(34, 290);
        face(Action.X, "X", 366, 266, 0xFF5B8CFF);
        face(Action.Y, "Y", 348, 284, 0xFF52D18C);
        face(Action.A, "A", 384, 284, 0xFFFF6B7A);
        face(Action.B, "B", 366, 302, 0xFFFFC857);
        pill(Action.START, "START", 339, 346);
        pill(Action.SELECT, "SELECT", 339, 370);
        shoulder(Action.L, "L", 8);
        shoulder(Action.R, "R", WIDTH - 62);
        // Decoración: stick táctil en su ranura, luces y tornillos
        lamp(14, 394, 0xFF5CFF7A);
        lamp(30, 394, 0xFFFFB547);
        for (int[] screw : new int[][]{{10, 10}, {WIDTH - 16, 10}, {10, 188}, {WIDTH - 16, 188},
                {10, HEIGHT - 16}, {WIDTH - 16, HEIGHT - 16}}) {
            disc(screw[0] + 3, screw[1] + 3, 4, OUTLINE);
            disc(screw[0] + 3, screw[1] + 3, 2, EDGE);
        }
        // Raya de color bajo la pantalla de arriba
        rect(150, 201, 100, 2, CYAN);
        rect(158, 203, 84, 1, CYAN_DARK);
    }

    private DsArt() { }

    /** Los rectángulos que cubren una zona pulsada. */
    public static List<Rect> shape(Spot spot, int color) {
        List<Rect> out = new ArrayList<>();
        if (!spot.round()) {
            out.add(new Rect(spot.x(), spot.y(), spot.w(), spot.h(), color));
            return out;
        }
        int r = spot.w() / 2;
        for (int dy = -r; dy < r; dy += 2) {
            int half = half(r, dy + 1);
            out.add(new Rect(spot.x() + r - half, spot.y() + r + dy, half * 2, 2, color));
        }
        return out;
    }

    private static int half(int r, int dy) {
        return (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)) / 2) * 2;
    }

    private static void rect(int x, int y, int w, int h, int color) {
        RECTS.add(new Rect(x, y, w, h, color));
    }

    private static void disc(int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy += 2) {
            int half = half(r, dy + 1);
            rect(cx - half, cy + dy, half * 2, 2, color);
        }
    }

    private static int mix(int a, int b, float t) {
        int out = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = a >> shift & 255, to = b >> shift & 255;
            out |= (int) (from + (to - from) * t) << shift;
        }
        return out;
    }

    /** Rectángulo de esquinas redondas, fila a fila, con un degradado de arriba abajo. */
    private static void round(int x, int y, int w, int h, int r, int top, int bottom) {
        for (int row = 0; row < h; row += 2) {
            int from = Math.min(row, h - 2 - row);
            int inset = from >= r ? 0 : r - half(r, r - from - 1);
            rect(x + inset, y + row, w - inset * 2, Math.min(2, h - row), mix(top, bottom, row / (float) h));
        }
    }

    private static void plate(int x, int y, int w, int h, int r) {
        round(x, y, w, h, r, OUTLINE, OUTLINE);
        round(x + 2, y + 2, w - 4, h - 4, r - 2, EDGE, SHADE);
        round(x + 4, y + 4, w - 8, h - 8, r - 4, SHELL_TOP, SHELL_BOTTOM);
    }

    private static void lid() {
        plate(0, 0, WIDTH, 208, 24);
        // reflejo en diagonal
        for (int i = 0; i < 26; i++) rect(52 - i * 2, 12 + i * 4, 6, 4, 0x1EFFFFFF);
        // cámara
        disc(36, 40, 8, OUTLINE);
        disc(36, 40, 6, KEY_LIGHT);
        disc(36, 40, 4, BEZEL);
        rect(34, 36, 2, 2, TEXT);
    }

    private static void hinge() {
        round(30, 202, WIDTH - 60, 24, 8, OUTLINE, OUTLINE);
        round(32, 204, WIDTH - 64, 20, 6, EDGE, SHADE);
        for (int x : new int[]{86, WIDTH - 90}) {
            rect(x, 204, 4, 20, OUTLINE);
            rect(x + 4, 204, 2, 20, EDGE);
        }
        for (int x = 180; x <= 216; x += 12) rect(x, 212, 4, 4, OUTLINE); // micrófono
    }

    private static void base() {
        plate(0, 220, WIDTH, HEIGHT - 220, 24);
    }

    private static void screenFrame(int x, int y) {
        round(x - 8, y - 6, DsView.WIDTH + 16, DsView.HEIGHT + 10, 8, OUTLINE, OUTLINE);
        round(x - 6, y - 4, DsView.WIDTH + 12, DsView.HEIGHT + 7, 6, BEZEL_EDGE, SHADE);
        rect(x - 3, y - 2, DsView.WIDTH + 6, DsView.HEIGHT + 4, BEZEL);
    }

    private static void speaker(int x) {
        round(x, 66, 40, 72, 10, SHADE, SHELL_TOP);
        for (int row = 0; row < 7; row++) {
            for (int col = 0; col < 3; col++) {
                int px = x + 8 + col * 10, py = 74 + row * 8;
                rect(px, py, 4, 4, OUTLINE);
                rect(px, py + 4, 4, 2, 0x50FFFFFF);
            }
        }
    }

    private static void dpad(int cx, int cy) {
        disc(cx, cy, 28, SHADE);
        rect(cx - 10, cy - 28, 20, 56, OUTLINE);
        rect(cx - 28, cy - 10, 56, 20, OUTLINE);
        rect(cx - 8, cy - 26, 16, 52, KEY);
        rect(cx - 26, cy - 8, 52, 16, KEY);
        rect(cx - 8, cy - 26, 16, 2, KEY_LIGHT);
        rect(cx - 26, cy - 8, 18, 2, KEY_LIGHT);
        rect(cx + 8, cy - 8, 18, 2, KEY_LIGHT);
        rect(cx - 8, cy + 24, 16, 2, KEY_DARK);
        disc(cx, cy, 6, KEY_DARK);
        // flechas
        for (int i = 0; i < 3; i++) {
            rect(cx - 2 - i * 2, cy - 22 + i * 2, 4 + i * 4, 2, EDGE);
            rect(cx - 2 - i * 2, cy + 20 - i * 2, 4 + i * 4, 2, EDGE);
            rect(cx - 22 + i * 2, cy - 2 - i * 2, 2, 4 + i * 4, EDGE);
            rect(cx + 20 - i * 2, cy - 2 - i * 2, 2, 4 + i * 4, EDGE);
        }
        SPOTS.add(new Spot(Action.UP, cx - 8, cy - 26, 16, 18, false));
        SPOTS.add(new Spot(Action.DOWN, cx - 8, cy + 8, 16, 18, false));
        SPOTS.add(new Spot(Action.LEFT, cx - 26, cy - 8, 18, 16, false));
        SPOTS.add(new Spot(Action.RIGHT, cx + 8, cy - 8, 18, 16, false));
    }

    private static void face(Action action, String text, int cx, int cy, int color) {
        disc(cx, cy, 10, OUTLINE);
        disc(cx, cy, 8, KEY_LIGHT);
        disc(cx, cy + 2, 6, KEY);
        rect(cx - 4, cy - 7, 6, 2, 0x70FFFFFF);
        SPOTS.add(new Spot(action, cx - 10, cy - 10, 20, 20, true));
        LABELS.add(new Label(text, cx - 2, cy - 4, color));
    }

    private static void pill(Action action, String text, int x, int y) {
        disc(x + 8, y + 9, 10, OUTLINE);
        disc(x + 8, y + 8, 8, KEY_LIGHT);
        disc(x + 8, y + 9, 6, KEY);
        SPOTS.add(new Spot(action, x, y, 16, 16, true));
        LABELS.add(new Label(text, x + 19, y + 5, TEXT));
    }

    private static void shoulder(Action action, String text, int x) {
        round(x, 224, 54, 22, 8, OUTLINE, OUTLINE);
        round(x + 2, 226, 50, 18, 6, KEY_LIGHT, KEY_DARK);
        SPOTS.add(new Spot(action, x + 4, 228, 46, 14, false));
        LABELS.add(new Label(text, x + 24, 231, TEXT));
    }

    private static void lamp(int x, int y, int color) {
        disc(x + 4, y + 4, 6, OUTLINE);
        disc(x + 4, y + 4, 4, color);
        rect(x + 2, y + 2, 2, 2, 0xC0FFFFFF);
    }
}
