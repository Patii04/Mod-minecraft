package com.carlos.gbamod.core;

/**
 * Convierte audio estéreo de 16 bits a otra frecuencia con interpolación lineal.
 * Recuerda la posición entre fotogramas, para que no haya saltos (chasquidos) entre bloques.
 */
public final class Resampler {
    private final double step;
    private double position = 1; // 0 = última muestra del bloque anterior
    private short lastLeft, lastRight;

    public Resampler(double inputRate, double outputRate) {
        step = inputRate / outputRate;
    }

    /** Escribe PCM little-endian en out y devuelve el número de bytes. */
    public int convert(short[] in, int length, float volume, byte[] out) {
        int frames = length / 2;
        if (frames == 0) return 0;
        int bytes = 0;
        while (position < frames && bytes + 4 <= out.length) {
            int i = (int) position;
            double t = position - i;
            for (int channel = 0; channel < 2; channel++) {
                int a = i == 0 ? (channel == 0 ? lastLeft : lastRight) : in[(i - 1) * 2 + channel];
                int b = in[i * 2 + channel];
                int value = (int) ((a + (b - a) * t) * volume);
                out[bytes++] = (byte) value;
                out[bytes++] = (byte) (value >> 8);
            }
            position += step;
        }
        position = Math.max(0, position - frames);
        lastLeft = in[(frames - 1) * 2];
        lastRight = in[(frames - 1) * 2 + 1];
        return bytes;
    }
}
