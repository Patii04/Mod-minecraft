package com.carlos.gbamod.core;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Descarga el zip oficial de libretro y extrae el núcleo en target. */
public final class CoreDownloader {
    /** Carpeta oficial; a cada nombre de archivo se le añade ".zip". */
    public static final String WINDOWS_X64 = "https://buildbot.libretro.com/nightly/windows/x86_64/latest/";

    private CoreDownloader() { }

    public static void download(String url, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        URLConnection connection = URI.create(url).toURL().openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try (InputStream in = connection.getInputStream(); ZipInputStream zip = new ZipInputStream(in)) {
            String wanted = target.getFileName().toString();
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entry.getName().equals(wanted)) continue;
                Files.copy(zip, temp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                return;
            }
            throw new IOException("El zip no contiene " + wanted);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
