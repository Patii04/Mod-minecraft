package com.carlos.gbamod.core;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** La letra de recreativa del mueble: una hoja de celdas de 8x8, solo mayúsculas. */
public final class RetroFont {
    /** El orden en que están las letras en las hojas textures/font/retro_*.png. */
    public static final String CHARS = "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ0123456789.,:!?-'&()+/#";
    public static final int SHEET_WIDTH = 128, SHEET_HEIGHT = 32, CELL = 8, COLUMNS = 16;

    private RetroFont() { }

    /** Pasa un texto a lo que la letra sabe escribir: mayúsculas, sin tildes y sin símbolos raros. */
    public static String clean(String text) {
        String upper = text.toUpperCase(Locale.ROOT).replace('Ñ', '\u0001').replace('_', ' ');
        String plain = Normalizer.normalize(upper, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('\u0001', 'Ñ');
        StringBuilder out = new StringBuilder();
        for (char c : plain.toCharArray()) {
            if (c == ' ' || CHARS.indexOf(c) >= 0) out.append(c);
        }
        return out.toString().trim().replaceAll(" +", " ");
    }

    /** El nombre de un juego sin la extensión ni las coletillas "(USA)" o "[!]". */
    public static String game(String file) {
        String name = file.replaceFirst("\\.[A-Za-z0-9]{2,3}$", "");
        String bare = name.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ");
        return clean(clean(bare).isEmpty() ? name : bare);
    }

    /** Los títulos largos van en dos líneas, cortando por el espacio que las deje más parejas. */
    public static List<String> lines(String text, int longest) {
        if (text.length() <= longest) return List.of(text);
        int best = -1;
        for (int i = text.indexOf(' '); i >= 0; i = text.indexOf(' ', i + 1)) {
            if (best < 0 || Math.max(i, text.length() - i - 1) < Math.max(best, text.length() - best - 1)) best = i;
        }
        return best < 0 ? List.of(text) : List.of(text.substring(0, best), text.substring(best + 1));
    }
}
