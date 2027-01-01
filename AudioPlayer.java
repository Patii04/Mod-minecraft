package com.carlos.gbamod.core;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Reproduce el sonido (16 kHz mono) de la máquina que se está escuchando. */
public final class AudioPlayer extends Thread {
    public static final int RATE = 16_000;
    private final ArrayBlockingQueue<short[]> queue = new ArrayBlockingQueue<>(6);
    private volatile boolean running = true;
    private volatile float volume;

    public AudioPlayer() {
        super("gbamod escucha");
        setDaemon(true);
    }

    public void offer(short[] block) {
        if (!queue.offer(block)) { // demasiado retraso: tirar lo más viejo
            queue.poll();
            queue.offer(block);
        }
    }

    public void setVolume(float v) { volume = v; }

    public void shutdown() {
        running = false;
        interrupt();
    }

    @Override
    public void run() {
        AudioFormat format = new AudioFormat(RATE, 16, 1, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
            line.open(format, RATE); // medio segundo como máximo
            line.start();
            while (running) {
                short[] block = queue.poll(200, TimeUnit.MILLISECONDS);
                if (block == null) continue;
                // Si nos hemos quedado sin sonido, meter un colchón de 100 ms
                if (line.available() >= line.getBufferSize() - 64) {
                    byte[] silence = new byte[RATE / 5];
                    line.write(silence, 0, silence.length);
                }
                float v = volume;
                byte[] bytes = new byte[block.length * 2];
                for (int i = 0; i < block.length; i++) {
                    int s = (int) (block[i] * v);
                    bytes[i * 2] = (byte) s;
                    bytes[i * 2 + 1] = (byte) (s >> 8);
                }
                line.write(bytes, 0, bytes.length);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // sin dispositivo de audio: no se escucha nada
        }
    }
}
