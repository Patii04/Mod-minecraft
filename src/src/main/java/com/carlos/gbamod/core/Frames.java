package com.carlos.gbamod.core;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Las imágenes de marco que ha puesto el jugador. */
public final class Frames {
    private Frames() { }

    private static boolean image(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    public static List<String> list(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(Files::isRegularFile).filter(Frames::image)
                    .map(f -> f.getFileName().toString()).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** "" es el dibujo del mod. Quien ya tenía su consola.png la sigue viendo sin tocar nada. */
    public static String chosen(Path folder, Bindings bindings) {
        List<String> all = list(folder);
        String name = bindings.option("ds.marco", all.contains("consola.png") ? "consola.png" : "");
        return all.contains(name) ? name : "";
    }

    /** El siguiente en la lista, pasando por el del mod. */
    public static String after(Path folder, String current) {
        List<String> all = list(folder);
        int next = all.indexOf(current) + 1;
        return next < all.size() ? all.get(next) : "";
    }

    /** Archivo con los huecos de las pantallas de esa imagen. */
    public static Path holes(Path image) {
        return image.resolveSibling(image.getFileName().toString().replaceFirst("\\.[^.]+$", "") + ".txt");
    }

    /** La imagen en formato PNG, que es el único que sabe leer Minecraft. */
    public static byte[] png(Path file) throws IOException {
        byte[] data = Files.readAllBytes(file);
        if (data.length > 4 && data[0] == (byte) 0x89 && data[1] == 'P') return data;
        BufferedImage picture = ImageIO.read(file.toFile());
        if (picture == null) throw new IOException("No es una imagen: " + file.getFileName());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", out);
        return out.toByteArray();
    }
}
