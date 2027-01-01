package com.carlos.gbamod.core;

/** Recoloca las dos pantallas de DS. El emulador las entrega una encima de otra. */
public final class DsView {
    public static final int WIDTH = 256, HEIGHT = 192;

    public enum Layout {
        STACKED("Encima"), SIDE("Al lado"), CONSOLE("Consola");
        public final String label;
        Layout(String label) { this.label = label; }
    }

    /** Qué ven los demás. */
    public enum Share {
        TOP("Solo arriba"), BOTTOM("Solo abajo"), BOTH("Las dos");
        public final String label;
        Share(String label) { this.label = label; }
    }

    public record Picture(int width, int height, int[] pixels) { }

    private DsView() { }

    /** source mide 256x384. */
    public static Picture show(int[] source, Share what, Layout layout) {
        return show(source, what, layout, null);
    }

    /** Igual, pero aprovechando la memoria de la vez anterior (60 veces por segundo se nota). */
    public static Picture show(int[] source, Share what, Layout layout, int[] reuse) {
        int screen = WIDTH * HEIGHT;
        if (what != Share.BOTH) {
            int from = what == Share.TOP ? 0 : screen;
            int[] one = reuse != null && reuse.length == screen ? reuse : new int[screen];
            System.arraycopy(source, from, one, 0, screen);
            return new Picture(WIDTH, HEIGHT, one);
        }
        if (layout != Layout.SIDE) return new Picture(WIDTH, HEIGHT * 2, source);
        int[] out = reuse != null && reuse.length == screen * 2 && reuse != source ? reuse : new int[screen * 2];
        for (int y = 0; y < HEIGHT; y++) {
            System.arraycopy(source, y * WIDTH, out, y * WIDTH * 2, WIDTH);
            System.arraycopy(source, screen + y * WIDTH, out, y * WIDTH * 2 + WIDTH, WIDTH);
        }
        return new Picture(WIDTH * 2, HEIGHT, out);
    }

    /** Coordenada de libretro (sobre la imagen 256x384) de un punto de la pantalla de abajo. */
    public static int pointerX(float x) {
        return Math.round((clamp(x, WIDTH) / (WIDTH - 1) * 2 - 1) * 32767);
    }

    public static int pointerY(float y) {
        return Math.round(((HEIGHT + clamp(y, HEIGHT)) / (HEIGHT * 2 - 1) * 2 - 1) * 32767);
    }

    private static float clamp(float value, int size) {
        return Math.max(0, Math.min(size - 1, value));
    }
}
