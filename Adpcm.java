package com.carlos.gbamod.core;

/** IMA ADPCM mono: 4 bits por muestra. Cada bloque lleva su estado inicial, así que es independiente. */
public final class Adpcm {
    private static final int[] INDEX = {-1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] STEP = {7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
            50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371,
            408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
            2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493,
            10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767};

    private Adpcm() { }

    /** count debe ser par. */
    public static byte[] encode(short[] samples, int count) {
        byte[] out = new byte[4 + count / 2];
        int predictor = count > 0 ? samples[0] : 0;
        int index = 40;
        out[0] = (byte) predictor;
        out[1] = (byte) (predictor >> 8);
        out[2] = (byte) index;
        for (int i = 0; i < count; i++) {
            int step = STEP[index];
            int diff = samples[i] - predictor;
            int code = diff < 0 ? 8 : 0;
            code |= Math.min(7, Math.abs(diff) * 4 / step);
            predictor = next(predictor, step, code);
            index = Math.max(0, Math.min(88, index + INDEX[code & 7]));
            out[4 + i / 2] |= (byte) (i % 2 == 0 ? code : code << 4);
        }
        return out;
    }

    public static short[] decode(byte[] data) {
        if (data.length < 4) return new short[0];
        int predictor = (short) ((data[0] & 255) | (data[1] << 8));
        int index = Math.max(0, Math.min(88, data[2]));
        short[] out = new short[(data.length - 4) * 2];
        for (int i = 0; i < out.length; i++) {
            int code = (data[4 + i / 2] >> (i % 2 == 0 ? 0 : 4)) & 15;
            predictor = next(predictor, STEP[index], code);
            index = Math.max(0, Math.min(88, index + INDEX[code & 7]));
            out[i] = (short) predictor;
        }
        return out;
    }

    private static int next(int predictor, int step, int code) {
        int delta = ((2 * (code & 7) + 1) * step) >> 3;
        int value = (code & 8) != 0 ? predictor - delta : predictor + delta;
        return Math.max(-32768, Math.min(32767, value));
    }
}
