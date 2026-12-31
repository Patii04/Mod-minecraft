package com.carlos.gbamod.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Marco propio del jugador: dónde van las dos pantallas dentro de su imagen. */
public final class Skin {
    /** Hueco de una pantalla, en píxeles de la imagen. */
    public record Area(float x, float y, float w, float h) {
        /** El mayor rectángulo 4:3 centrado dentro del hueco, para no deformar la imagen. */
        public Area fit() {
            float scale = Math.min(w / DsView.WIDTH, h / DsView.HEIGHT);
            float fw = DsView.WIDTH * scale, fh = DsView.HEIGHT * scale;
            return new Area(x + (w - fw) / 2, y + (h - fh) / 2, fw, fh);
        }
    }

    public record Screens(Area top, Area bottom) { }

    private Skin() { }

    /** Lee el archivo de posiciones; si no existe, lo crea con unas de partida. */
    public static Screens read(Path file, int width, int height) {
        Area top = new Area(width * 0.25f, height * 0.05f, width * 0.5f, height * 0.4f);
        Area bottom = new Area(width * 0.25f, height * 0.55f, width * 0.5f, height * 0.4f);
        Properties values = new Properties();
        try {
            if (Files.exists(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    values.load(in);
                }
            } else {
                Files.writeString(file, "# Hueco de cada pantalla en tu imagen: x,y,ancho,alto (en pixeles)\n"
                        + "arriba=" + text(top) + "\nabajo=" + text(bottom) + "\n");
            }
        } catch (IOException | IllegalArgumentException e) {
            // archivo ilegible: se usan las posiciones de partida
        }
        return new Screens(area(values.getProperty("arriba"), top), area(values.getProperty("abajo"), bottom));
    }

    private static String text(Area a) {
        return Math.round(a.x) + "," + Math.round(a.y) + "," + Math.round(a.w) + "," + Math.round(a.h);
    }

    private static Area area(String text, Area fallback) {
        if (text == null) return fallback;
        String[] parts = text.split(",");
        if (parts.length != 4) return fallback;
        try {
            Area area = new Area(Float.parseFloat(parts[0].trim()), Float.parseFloat(parts[1].trim()),
                    Float.parseFloat(parts[2].trim()), Float.parseFloat(parts[3].trim()));
            return area.w > 0 && area.h > 0 ? area : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
