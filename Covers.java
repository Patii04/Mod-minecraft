package com.carlos.gbamod.core;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Carátulas: las del jugador o las de la colección de miniaturas de libretro. */
public final class Covers {
    private static final String SERVER = "https://thumbnails.libretro.com/";
    private static final int MAX_BYTES = 8 << 20;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};

    private Covers() { }

    private static String system(ConsoleType type) {
        return switch (type) {
            case GB -> "Nintendo - Game Boy";
            case GBC -> "Nintendo - Game Boy Color";
            case GBA -> "Nintendo - Game Boy Advance";
            case NES -> "Nintendo - Nintendo Entertainment System";
            case SNES -> "Nintendo - Super Nintendo Entertainment System";
            case VIRTUAL_BOY -> "Nintendo - Virtual Boy";
            case DS -> "Nintendo - Nintendo DS";
        };
    }

    /** Dónde se guarda (o dónde pone el jugador) la carátula de un juego. */
    public static Path file(Path folder, Path rom) {
        return folder.resolve(rom.getFileName().toString().replaceFirst("\\.[^.]+$", "") + ".png");
    }

    /** Direcciones que probar: el nombre tal cual y, si no lleva región, con las más habituales. */
    public static List<String> urls(Path rom) {
        ConsoleType type = ConsoleType.of(rom);
        String name = rom.getFileName().toString().replaceFirst("\\.[^.]+$", "").replaceAll("[&*/:`<>?\\\\|\"]", "_");
        List<String> names = new ArrayList<>(List.of(name));
        if (!name.contains("(")) {
            for (String region : new String[]{" (Europe)", " (Spain)", " (USA)", " (USA, Europe)"}) {
                names.add(name + region);
            }
        }
        return names.stream()
                .map(n -> SERVER + encode(system(type)) + "/Named_Boxarts/" + encode(n) + ".png").toList();
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Baja la primera que exista. Devuelve false si no hay ninguna con ese nombre. */
    public static boolean download(List<String> urls, Path target) throws IOException {
        for (String url : urls) {
            HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setConnectTimeout(8_000);
            connection.setReadTimeout(15_000);
            if (connection.getResponseCode() != 200) continue;
            byte[] data;
            try (InputStream in = connection.getInputStream()) {
                data = in.readNBytes(MAX_BYTES);
            }
            if (data.length < 8 || data.length >= MAX_BYTES || !Arrays.equals(data, 0, 4, PNG, 0, 4)) continue;
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.write(temp, data);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            return true;
        }
        return false;
    }
}
