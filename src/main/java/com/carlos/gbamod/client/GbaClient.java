package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Bindings;
import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.GbaCore;
import com.sun.jna.Platform;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;

import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class GbaClient {
    private static Bindings bindings;

    private GbaClient() { }

    static Bindings bindings() {
        if (bindings == null) {
            bindings = new Bindings(root().resolve("controles.properties"));
            // Nombre nuevo de la opción: así quien tenía melonDS vuelve a DeSmuME
            GbaCore.dsMelon = "melonds".equals(bindings.option("ds.motor", "desmume"));
        }
        return bindings;
    }

    static Path root() { return FMLPaths.GAMEDIR.get().resolve("gbamod"); }
    static Path roms() { return root().resolve("roms"); }
    static Path saves() { return root().resolve("saves"); }

    static Path coreFile(ConsoleType type) {
        String extension = Platform.isWindows() ? ".dll" : Platform.isMac() ? ".dylib" : ".so";
        return root().resolve("core").resolve(coreName(type) + "_libretro" + extension);
    }

    /** La DS tiene dos emuladores a elegir en Controles. */
    private static String coreName(ConsoleType type) {
        if (type != ConsoleType.DS) return type.core;
        bindings(); // carga la elección guardada
        return GbaCore.dsMelon ? "melondsds" : "desmume";
    }

    /** La consola portátil: solo juegos de GBA. */
    public static void open() {
        openList(null);
    }

    /** El mueble arcade: todas las consolas. */
    static void openArcade(BlockPos machine) {
        openList(machine);
    }

    /** machine es null en la consola portátil. */
    private static void openList(BlockPos machine) {
        try {
            Files.createDirectories(roms());
            Files.createDirectories(saves());
            Files.createDirectories(root().resolve("core"));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la carpeta gbamod", e);
        }
        Minecraft.getInstance().setScreen(new RomListScreen(machine));
    }
}
