package com.carlos.gbamod.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Filtrado y orden de la lista de juegos, con los últimos jugados arriba. */
public final class GameList {
    private static final int MAX_RECENT = 8;

    private GameList() { }

    public static List<String> recent(Path file) {
        try {
            return new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new ArrayList<>();
        }
    }

    public static void played(Path file, String game) {
        List<String> list = recent(file);
        list.remove(game);
        list.add(0, game);
        try {
            Files.write(file, list.subList(0, Math.min(MAX_RECENT, list.size())), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // sin historial: no pasa nada
        }
    }

    /** Marca o desmarca un favorito (un nombre de archivo por línea). */
    public static void toggle(Path file, String game) {
        List<String> list = recent(file);
        if (!list.remove(game)) list.add(game);
        try {
            Files.write(file, list, StandardCharsets.UTF_8);
        } catch (IOException e) {
            // no se recordará: no pasa nada
        }
    }

    /** Hueco de guardado elegido para un juego (1 a 3). */
    public static int slot(Path saveDir, String game) {
        try {
            int value = Integer.parseInt(Files.readString(saveDir.resolve(game + ".hueco")).trim());
            return value >= 1 && value <= 3 ? value : 1;
        } catch (IOException | NumberFormatException e) {
            return 1;
        }
    }

    public static void setSlot(Path saveDir, String game, int slot) {
        try {
            Files.writeString(saveDir.resolve(game + ".hueco"), Integer.toString(slot));
        } catch (IOException e) {
            // no se recordará: no pasa nada
        }
    }

    /** Fecha del guardado de un hueco, o "vacío". */
    public static String slotTime(Path saveDir, Path rom, int slot) {
        try {
            return DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())
                    .format(Files.getLastModifiedTime(GbaCore.stateFile(saveDir, rom, slot)).toInstant());
        } catch (IOException e) {
            return "vacío";
        }
    }

    /** console null = todas. */
    public static List<Path> filter(List<Path> games, ConsoleType console, String search, List<String> recent) {
        String wanted = search.trim().toLowerCase(Locale.ROOT);
        Comparator<Path> order = Comparator.comparingInt((Path game) -> {
            int index = recent.indexOf(game.getFileName().toString());
            return index < 0 ? Integer.MAX_VALUE : index;
        }).thenComparing(game -> game.getFileName().toString().toLowerCase(Locale.ROOT));
        return games.stream()
                .filter(game -> ConsoleType.of(game) != null && (console == null || ConsoleType.of(game) == console))
                .filter(game -> game.getFileName().toString().toLowerCase(Locale.ROOT).contains(wanted))
                .sorted(order).toList();
    }
}
