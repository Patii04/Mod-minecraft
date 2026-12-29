package com.carlos.gbamod.core;

/** Ajusta muy poco la duración de cada fotograma para mantener el búfer de audio a la mitad. */
public final class Pacer {
    private Pacer() { }

    public static long step(long nominal, int filled, int capacity) {
        double target = capacity / 2.0;
        double error = Math.max(-1, Math.min(1, (filled - target) / target));
        return (long) (nominal * (1 + error * 0.02));
    }
}
