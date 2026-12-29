package com.carlos.gbamod.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Controles y volumen del jugador, guardados en un archivo. profile null = todas las consolas. */
public final class Bindings {
    private final Path file;
    private final Properties values = new Properties();

    public Bindings(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                values.load(reader);
            } catch (IOException | IllegalArgumentException e) {
                values.clear(); // archivo dañado: valores por defecto
            }
        }
    }

    private static String key(Action action, ConsoleType profile, boolean pad) {
        return (profile == null ? "todas" : profile.name()) + (pad ? ".mando." : ".teclado.") + action.name();
    }

    private int number(String key, int fallback) {
        try {
            return Integer.parseInt(values.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public int get(Action action, ConsoleType profile, boolean pad) {
        int general = number(key(action, null, pad), pad ? action.padDefault : action.keyboardDefault);
        return profile == null ? general : number(key(action, profile, pad), general);
    }

    public void set(Action action, ConsoleType profile, boolean pad, int code) {
        values.setProperty(key(action, profile, pad), Integer.toString(code));
        save();
    }

    public void reset(ConsoleType profile, boolean pad) {
        for (Action action : Action.values()) values.remove(key(action, profile, pad));
        save();
    }

    /** Volumen del emulador, de 0 a 100. */
    public int volume() {
        return Math.max(0, Math.min(100, number("volumen", 100)));
    }

    public void setVolume(int volume) {
        values.setProperty("volumen", Integer.toString(Math.max(0, Math.min(100, volume))));
        save();
    }

    private void save() {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                values.store(writer, "Controles de gbamod");
            }
        } catch (IOException e) {
            // no se pudo guardar: los cambios valen solo para esta sesión
        }
    }
}
