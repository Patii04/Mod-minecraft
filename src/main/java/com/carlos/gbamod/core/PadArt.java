package com.carlos.gbamod.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Mando en pixel art plano (ARGB). Los códigos son los de los botones del mando. */
public final class PadArt {
    public static final int WIDTH = 200, HEIGHT = 144;
    /** Color del recuadro sobre el que se dibuja. */
    public static final int BACKGROUND = 0xFFA0A0A0;

    public enum Style {
        XBOX("Xbox"), DUALSENSE("DualSense"), SWITCH_PRO("Switch Pro");
        public final String label;
        Style(String label) { this.label = label; }
    }

    /** Zona de un botón dentro del dibujo, para pinchar. */
    public record Spot(int code, int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    public record Image(int[] pixels, List<Spot> spots) { }

    private static final int OUTLINE = 0xFF0C0C10, LIT = 0xFFFFE14D, LIT_DARK = 0xFFC7A21C;
    private static final double[][] BODY = {{70, 23.5}, {132, 23.5}, {160, 29.5}, {179, 44}, {188, 75},
            {198, 125}, {197, 135}, {189, 139}, {169, 137}, {146, 103}, {55, 103}, {31, 137}, {13, 139},
            {4.5, 127}, {11, 78}, {22, 44}, {42, 29.5}};

    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final List<Spot> spots = new ArrayList<>();
    private final Set<Integer> pressed;

    private PadArt(Set<Integer> pressed) {
        this.pressed = pressed;
    }

    public static Image draw(Style style, Set<Integer> pressed) {
        PadArt art = new PadArt(pressed);
        art.paint(style);
        return new Image(art.pixels, art.spots);
    }

    private void paint(Style style) {
        java.util.Arrays.fill(pixels, BACKGROUND);
        boolean sony = style == Style.DUALSENSE;
        int body = sony ? 0xFFE6E7EC : style == Style.SWITCH_PRO ? 0xFF2D2E36 : 0xFF353740;
        int trigger = sony ? 0xFFAEB1BC : 0xFF1E1F26;
        int bumper = sony ? 0xFF3C3F4C : style == Style.SWITCH_PRO ? 0xFF50525C : 0xFF484B55;

        button(109, 42, 2, 23, 12, trigger);
        button(111, 136, 2, 23, 12, trigger);
        button(4, 36, 16, 35, 11, bumper);
        button(5, 130, 16, 35, 11, bumper);

        boolean[] inside = new boolean[WIDTH * HEIGHT];
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) inside[y * WIDTH + x] = inBody(x + 0.5, y + 0.5);
        }
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                if (!at(inside, x, y)) continue;
                int color = body;
                boolean grip = y > 68 + Math.max(0, 40 - Math.min(x, WIDTH - x)) / 3
                        && Math.min(x, WIDTH - x) < 45 - Math.max(0, 100 - y) / 2;
                if (grip && sony) color = 0xFF2E303A;
                if (grip && style == Style.SWITCH_PRO) color = 0xFF41434D;
                if (!at(inside, x - 1, y) || !at(inside, x + 1, y) || !at(inside, x, y - 1) || !at(inside, x, y + 1)) color = OUTLINE;
                else if (!at(inside, x, y - 4) || !at(inside, x - 4, y)) color = shade(color, 34);
                else if (!at(inside, x, y + 4) || !at(inside, x + 4, y)) color = shade(color, -30);
                set(x, y, color);
            }
        }

        if (sony) {
            rect(72, 32, 57, 31, OUTLINE);
            rect(73, 33, 55, 29, 0xFFCDD0DA);
            rect(73, 33, 55, 1, 0xFF4F86E0);
            dpad(46, 56);
            stick(9, 101, 57, 84);
            stick(10, 105, 144, 84);
            button(6, 64, 34, 5, 11, 0xFF484B58);
            button(7, 132, 34, 5, 11, 0xFF484B58);
            round(8, 100, 85, 6, 0xFF757A8A);
        } else {
            stick(9, 101, 47, 56);
            stick(10, 105, 130, 84);
            dpad(70, 84);
            round(6, 83, 55, 5, 0xFF62656F);
            rect(81, 55, 5, 1, 0xFFFFFFFF);
            round(7, 118, 55, 5, 0xFF62656F);
            if (style == Style.SWITCH_PRO) {
                rect(116, 55, 5, 1, 0xFFFFFFFF);
                rect(118, 53, 1, 5, 0xFFFFFFFF);
            } else {
                for (int i = -2; i <= 2; i += 2) rect(116, 55 + i, 5, 1, 0xFFFFFFFF);
            }
            round(8, 100, 40, 6, 0xFF757A8A);
        }

        // Botones de acción: 0 abajo, 1 derecha, 2 izquierda, 3 arriba
        int[][] place = {{155, 68}, {168, 55}, {141, 55}, {155, 41}};
        String[] names = style == Style.XBOX ? new String[]{"A", "B", "X", "Y"}
                : style == Style.SWITCH_PRO ? new String[]{"B", "A", "Y", "X"}
                : new String[]{"cross", "circle", "square", "triangle"};
        int[] colors = style == Style.XBOX ? new int[]{0xFF4FC456, 0xFFE8555A, 0xFF4585EC, 0xFFF4C62B}
                : style == Style.SWITCH_PRO ? new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF}
                : new int[]{0xFF5C7FD8, 0xFFD85E6A, 0xFFC86BB4, 0xFF35A88A};
        for (int i = 0; i < 4; i++) {
            int x = place[i][0], y = place[i][1];
            boolean on = round(i, x, y, 7, sony ? 0xFFF8F9FC : 0xFF23242B);
            glyph(names[i], x, y + (on ? 1 : 0), on ? OUTLINE : colors[i]);
        }
    }

    private static boolean inBody(double px, double py) {
        boolean in = false;
        for (int i = 0, j = BODY.length - 1; i < BODY.length; j = i++) {
            double[] a = BODY[i], b = BODY[j];
            if (a[1] > py != b[1] > py && px < (b[0] - a[0]) * (py - a[1]) / (b[1] - a[1]) + a[0]) in = !in;
        }
        return in;
    }

    private void button(int code, int x, int y, int w, int h, int color) {
        boolean on = pressed.contains(code);
        int top = on ? y + 1 : y;
        rect(x, top, w, h, OUTLINE);
        rect(x + 1, top + 1, w - 2, h - 2, on ? LIT : color);
        spots.add(new Spot(code, x, y, w, h));
    }

    /** push: código del clic del stick; base: código de "stick a la derecha". */
    private void stick(int push, int base, int cx, int cy) {
        int dx = pressed.contains(base - 1) ? -4 : pressed.contains(base) ? 4 : 0;
        int dy = pressed.contains(base + 1) ? -4 : pressed.contains(base + 2) ? 4 : 0;
        boolean on = pressed.contains(push) || dx != 0 || dy != 0;
        circle(cx, cy, 15, OUTLINE);
        circle(cx, cy, 13, 0xFF1D1E24);
        circle(cx + dx, cy + dy + 2, 10, 0xFF101014);
        circle(cx + dx, cy + dy, 9, on ? LIT : 0xFF50535E);
        circle(cx + dx, cy + dy, 6, on ? LIT_DARK : 0xFF71747F);
        circle(cx + dx, cy + dy, 5, on ? LIT : 0xFF4A4D57);
        spots.add(new Spot(push, cx - 13, cy - 13, 26, 26));
    }

    private void dpad(int cx, int cy) {
        rect(cx - 5, cy - 13, 10, 27, OUTLINE);
        rect(cx - 13, cy - 5, 27, 10, OUTLINE);
        rect(cx - 4, cy - 12, 8, 25, 0xFF2A2C34);
        rect(cx - 12, cy - 4, 25, 8, 0xFF2A2C34);
        int[][] arms = {{11, 0, -1}, {12, 1, 0}, {13, 0, 1}, {14, -1, 0}};
        for (int[] arm : arms) {
            boolean on = pressed.contains(arm[0]);
            int x = cx + arm[1] * 9, y = cy + arm[2] * 9;
            if (on) rect(x - 4, y - 4, 8, 8, LIT);
            rect(x - 1, y - 1, 3, 3, on ? OUTLINE : 0xFF9598A4);
            spots.add(new Spot(arm[0], x - 4, y - 4, 9, 9));
        }
    }

    private boolean round(int code, int cx, int cy, int r, int color) {
        boolean on = pressed.contains(code);
        if (on) {
            circle(cx, cy, r + 3, 0xFFFFF3A0);
            circle(cx, cy, r + 2, OUTLINE);
        }
        circle(cx, cy + 1, r, OUTLINE);
        circle(cx, cy, r, OUTLINE);
        circle(cx, cy, r - 1, on ? LIT : color);
        spots.add(new Spot(code, cx - r, cy - r, r * 2, r * 2));
        return on;
    }

    private void glyph(String name, int cx, int cy, int color) {
        String bits = switch (name) {
            case "A" -> "01110 10001 11111 10001 10001";
            case "B" -> "11110 10001 11110 10001 11110";
            case "X" -> "10001 01010 00100 01010 10001";
            case "Y" -> "10001 01010 00100 00100 00100";
            case "cross" -> "10001 01010 00100 01010 10001";
            case "circle" -> "01110 10001 10001 10001 01110";
            case "square" -> "11111 10001 10001 10001 11111";
            default -> "00100 01010 01010 10001 11111";
        };
        String[] rows = bits.split(" ");
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                if (rows[y].charAt(x) == '1') set(cx - 2 + x, cy - 2 + y, color);
            }
        }
    }

    private static boolean at(boolean[] shape, int x, int y) {
        return x >= 0 && y >= 0 && x < WIDTH && y < HEIGHT && shape[y * WIDTH + x];
    }

    private static int shade(int c, int d) {
        int r = Math.max(0, Math.min(255, ((c >> 16) & 255) + d));
        int g = Math.max(0, Math.min(255, ((c >> 8) & 255) + d));
        int b = Math.max(0, Math.min(255, (c & 255) + d));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void set(int x, int y, int color) {
        if (x >= 0 && y >= 0 && x < WIDTH && y < HEIGHT) pixels[y * WIDTH + x] = color;
    }

    private void rect(int x, int y, int w, int h, int color) {
        for (int j = y; j < y + h; j++) {
            for (int i = x; i < x + w; i++) set(i, j, color);
        }
    }

    private void circle(int cx, int cy, int r, int color) {
        for (int y = -r; y <= r; y++) {
            for (int x = -r; x <= r; x++) {
                if (x * x + y * y <= r * r + r / 2) set(cx + x, cy + y, color);
            }
        }
    }
}
