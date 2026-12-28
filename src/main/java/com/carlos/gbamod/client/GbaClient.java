package com.carlos.gbamod.client;

import com.sun.jna.Platform;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GbaClient {
    private GbaClient() { }

    static Path root() { return FMLPaths.GAMEDIR.get().resolve("gbamod"); }
    static Path roms() { return root().resolve("roms"); }
    static Path saves() { return root().resolve("saves"); }

    static Path coreFile() {
        String extension = Platform.isWindows() ? ".dll" : Platform.isMac() ? ".dylib" : ".so";
        return root().resolve("core").resolve("mgba_libretro" + extension);
    }

    public static void open() {
        try {
            Files.createDirectories(roms());
            Files.createDirectories(saves());
            Files.createDirectories(coreFile().getParent());
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la carpeta gbamod", e);
        }
        Minecraft.getInstance().setScreen(new RomListScreen());
    }
}
