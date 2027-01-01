package com.carlos.gbamod.core;

import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Comprime la imagen para los espectadores: RGB565, solo diferencias y deflate. */
public final class FrameCodec {
    public static final int MAX_SIDE = 1024;
    private static final int KEYFRAME_EVERY = 40; // a 20 fps, uno cada 2 s

    private FrameCodec() { }

    public record Packet(int sequence, boolean keyframe, int width, int height, byte[] data) { }

    public static final class Encoder {
        private byte[] previous;
        private int width, height, sequence, sinceKey;

        /** Devuelve null si la imagen no ha cambiado y no toca fotograma completo. */
        public Packet encode(int[] abgr, int w, int h) {
            byte[] now = new byte[w * h * 2];
            for (int i = 0; i < w * h; i++) {
                int c = abgr[i];
                int rgb = ((c & 0xF8) << 8) | ((c >> 5) & 0x07E0) | ((c >> 19) & 0x1F);
                now[i * 2] = (byte) rgb;
                now[i * 2 + 1] = (byte) (rgb >> 8);
            }
            boolean key = previous == null || w != width || h != height || ++sinceKey >= KEYFRAME_EVERY;
            byte[] plain = now;
            if (!key) {
                plain = new byte[now.length];
                boolean changed = false;
                for (int i = 0; i < now.length; i++) {
                    plain[i] = (byte) (now[i] ^ previous[i]);
                    changed |= plain[i] != 0;
                }
                if (!changed) return null;
            }
            if (key) sinceKey = 0;
            previous = now;
            width = w;
            height = h;
            return new Packet(++sequence, key, w, h, deflate(plain));
        }
    }

    public static final class Decoder {
        private byte[] previous;
        private int width, height, sequence;

        /** Devuelve los píxeles ABGR, o null si hay que esperar al siguiente fotograma completo. */
        public int[] decode(Packet p) {
            if (p.width() <= 0 || p.height() <= 0 || p.width() > MAX_SIDE || p.height() > MAX_SIDE) return null;
            if (!p.keyframe() && (previous == null || p.width() != width || p.height() != height
                    || p.sequence() != sequence + 1)) return null;
            byte[] plain = inflate(p.data(), p.width() * p.height() * 2);
            if (plain == null) return null;
            if (!p.keyframe()) {
                for (int i = 0; i < plain.length; i++) plain[i] ^= previous[i];
            }
            previous = plain;
            width = p.width();
            height = p.height();
            sequence = p.sequence();
            int[] out = new int[width * height];
            for (int i = 0; i < out.length; i++) {
                int c = (plain[i * 2] & 255) | ((plain[i * 2 + 1] & 255) << 8);
                int r = c >> 11, g = (c >> 5) & 63, b = c & 31;
                out[i] = 0xFF000000 | (((b << 3) | (b >> 2)) << 16) | (((g << 2) | (g >> 4)) << 8) | ((r << 3) | (r >> 2));
            }
            return out;
        }
    }

    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            deflater.setInput(input);
            deflater.finish();
            byte[] buffer = new byte[input.length + input.length / 1000 + 64];
            int length = 0;
            while (!deflater.finished()) length += deflater.deflate(buffer, length, buffer.length - length);
            return java.util.Arrays.copyOf(buffer, length);
        } finally {
            deflater.end();
        }
    }

    /** Solo acepta datos que descompriman exactamente al tamaño esperado. */
    private static byte[] inflate(byte[] input, int expected) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(input);
            byte[] out = new byte[expected];
            int length = 0;
            while (length < expected) {
                int n = inflater.inflate(out, length, expected - length);
                if (n == 0) return null;
                length += n;
            }
            byte[] extra = new byte[1];
            return inflater.inflate(extra) == 0 && inflater.finished() ? out : null;
        } catch (DataFormatException e) {
            return null;
        } finally {
            inflater.end();
        }
    }
}
