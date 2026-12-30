package com.carlos.gbamod.core;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Consolas admitidas: extensiones de ROM y núcleo libretro que las ejecuta. */
public enum ConsoleType {
    GB("Game Boy", "mgba", ".gb"),
    GBC("Game Boy Color", "mgba", ".gbc"),
    GBA("Game Boy Advance", "mgba", ".gba"),
    NES("NES", "nestopia", ".nes"),
    SNES("Super Nintendo", "snes9x", ".sfc", ".smc"),
    VIRTUAL_BOY("Virtual Boy", "mednafen_vb", ".vb", ".vboy"),
    DS("Nintendo DS", "desmume", ".nds");

    public final String label;
    public final String core;
    private final List<String> extensions;

    ConsoleType(String label, String core, String... extensions) {
        this.label = label;
        this.core = core;
        this.extensions = List.of(extensions);
    }

    /** Devuelve null si la extensión no es de ninguna consola admitida. */
    public static ConsoleType of(Path rom) {
        String name = rom.getFileName().toString().toLowerCase(Locale.ROOT);
        for (ConsoleType type : values()) {
            for (String extension : type.extensions) {
                if (name.endsWith(extension)) return type;
            }
        }
        return null;
    }
}
