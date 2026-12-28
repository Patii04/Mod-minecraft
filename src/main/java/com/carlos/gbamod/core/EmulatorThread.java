package com.carlos.gbamod.core;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.nio.file.Path;

/** Ejecuta el emulador a su ritmo (unos 59,7 fps), aparte del hilo de Minecraft. */
public final class EmulatorThread extends Thread {
    private final Path core, rom, saves;
    private final int[] shared = new int[GbaCore.WIDTH * GbaCore.HEIGHT];
    private boolean newFrame;

    private volatile boolean running = true;
    private volatile int buttons;
    private volatile boolean fastForward;
    private volatile float volume = 1f;
    private volatile boolean saveRequested, loadRequested;
    private volatile String message = "";
    private volatile String error;

    public EmulatorThread(Path core, Path rom, Path saves) {
        super("GBA emulator");
        this.core = core;
        this.rom = rom;
        this.saves = saves;
        setDaemon(true);
    }

    public void setButtons(int mask) { buttons = mask; }
    public void setFastForward(boolean on) { fastForward = on; }
    public void setVolume(float v) { volume = v; }
    public void requestSaveState() { saveRequested = true; }
    public void requestLoadState() { loadRequested = true; }
    public String message() { return message; }
    public String error() { return error; }

    /** Copia el último fotograma en target. Devuelve false si no hay uno nuevo. */
    public synchronized boolean copyFrame(int[] target) {
        if (!newFrame) return false;
        System.arraycopy(shared, 0, target, 0, shared.length);
        newFrame = false;
        return true;
    }

    public void shutdown() {
        running = false;
        try {
            join(3000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        SourceDataLine line = null;
        try (GbaCore gba = new GbaCore(core, rom, saves)) {
            line = openAudio((float) gba.sampleRate());
            long step = (long) (1_000_000_000L / gba.fps());
            long next = System.nanoTime();
            byte[] bytes = new byte[16384];
            long frames = 0;

            while (running) {
                if (saveRequested) {
                    saveRequested = false;
                    message = gba.saveState() ? "Estado guardado" : "No se pudo guardar el estado";
                }
                if (loadRequested) {
                    loadRequested = false;
                    message = gba.loadState() ? "Estado cargado" : "No hay estado guardado";
                }

                int repeat = fastForward ? 4 : 1;
                for (int i = 0; i < repeat; i++) gba.runFrame(buttons);
                synchronized (this) {
                    System.arraycopy(gba.frame(), 0, shared, 0, shared.length);
                    newFrame = true;
                }
                if (line != null && !fastForward) play(line, gba.audio(), gba.audioLength(), bytes);

                if (++frames % 300 == 0) gba.flushSave(); // cada 5 s aprox.

                next += step;
                long wait = next - System.nanoTime();
                if (wait > 0) {
                    Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
                } else if (wait < -200_000_000L) {
                    next = System.nanoTime(); // vamos muy tarde: no intentar recuperar
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception | UnsatisfiedLinkError e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally {
            if (line != null) line.close();
        }
    }

    private static SourceDataLine openAudio(float rate) {
        try {
            AudioFormat format = new AudioFormat(rate, 16, 2, true, false);
            SourceDataLine line = AudioSystem.getSourceDataLine(format);
            line.open(format, (int) (rate / 8) * 4); // búfer de 125 ms
            line.start();
            return line;
        } catch (Exception e) {
            return null; // sin audio, pero el juego sigue
        }
    }

    private void play(SourceDataLine line, short[] samples, int length, byte[] bytes) {
        float v = volume;
        int count = Math.min(length, bytes.length / 2);
        for (int i = 0; i < count; i++) {
            int s = (int) (samples[i] * v);
            bytes[i * 2] = (byte) s;
            bytes[i * 2 + 1] = (byte) (s >> 8);
        }
        // Solo lo que quepa, para no bloquear la emulación
        line.write(bytes, 0, Math.min(count * 2, line.available() & ~3));
    }
}
