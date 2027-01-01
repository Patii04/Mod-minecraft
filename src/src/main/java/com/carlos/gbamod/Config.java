package com.carlos.gbamod;

import net.neoforged.neoforge.common.ModConfigSpec;

/** config/gbamod-common.toml. Manda el del servidor (o el de quien abre el mundo). */
public final class Config {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue MAX_MACHINES, MAX_VIEWERS, VIEW_DISTANCE, FPS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        MAX_MACHINES = builder.comment("Maquinas en uso a la vez").defineInRange("maxMaquinas", 4, 1, 64);
        MAX_VIEWERS = builder.comment("Espectadores por maquina").defineInRange("maxEspectadores", 4, 0, 64);
        VIEW_DISTANCE = builder.comment("Distancia de vision en bloques").defineInRange("distanciaVision", 16, 4, 48);
        FPS = builder.comment("Imagenes por segundo para espectadores").defineInRange("fpsEspectadores", 20, 5, 30);
        SPEC = builder.build();
    }

    private Config() { }
}
