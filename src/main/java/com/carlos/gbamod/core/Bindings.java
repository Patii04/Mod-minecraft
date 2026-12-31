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
        int fallback = pad ? action.padDefault : action.keyboardDefault;
        // En DS el gatillo derecho toca la pantalla en vez de acelerar
        if (pad && profile == ConsoleType.DS && action == Action.TOUCH) fallback = 111;
        if (pad && profile == ConsoleType.DS && action == Action.FAST) fallback = -1;
        int general = number(key(action, null, pad), fallback);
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

    /** Pone la acción en ese botón. Lo que hubiera allí pasa al botón que tenía la acción. */
    public void assign(Action action, ConsoleType profile, boolean pad, int code) {
        int old = get(action, profile, pad);
        for (Action other : Action.values()) {
            if (other != action && get(other, profile, pad) == code) set(other, profile, pad, old);
        }
        set(action, profile, pad, code);
    }

    /** Deja ese botón sin ninguna acción. */
    public void clear(ConsoleType profile, boolean pad, int code) {
        for (Action action : Action.values()) {
            if (get(action, profile, pad) == code) set(action, profile, pad, -1);
        }
    }

    /** Diseño de mando elegido a mano, o null para detectarlo solo. */
    public PadArt.Style style() {
        try {
            return PadArt.Style.valueOf(values.getProperty("diseno", ""));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setStyle(PadArt.Style style) {
        values.setProperty("diseno", style.name());
        save();
    }

    /** Opciones sueltas (cómo se ve la imagen, pantallas de DS...). */
    public String option(String name, String fallback) {
        return values.getProperty(name, fallback);
    }

    public void setOption(String name, String value) {
        values.setProperty(name, value);
        save();
    }

    public DsView.Layout dsLayout() {
        try {
            return DsView.Layout.valueOf(option("ds.pantallas", "STACKED"));
        } catch (IllegalArgumentException e) {
            return DsView.Layout.STACKED;
        }
    }

    public DsView.Share dsShare() {
        try {
            return DsView.Share.valueOf(option("ds.ven", "TOP"));
        } catch (IllegalArgumentException e) {
            return DsView.Share.TOP;
        }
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
