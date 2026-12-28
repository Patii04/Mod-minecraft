package com.carlos.gbamod.core;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.nio.file.Path;

/** Ejecuta el emulador a su ritmo (unos 59,7 fps), aparte del hilo de Minecraft. */
public final class EmulatorThread extends Thread {
    private final Path core, rom, saves;
    /** Un fotograma listo para dibujar. */
    public record Frame(int width, int height, float aspect, int[] pixels) { }
    private static final int OUTPUT_RATE = 48_000;
    private Frame latest;

    private volatile boolean running = true;
    private volatile int buttons;
    private volatile boolean fastForward;
    private volatile float volume = 1f;
    private volatile boolean saveRequested, loadRequested;
    private volatile String message = "";
    private volatile String error;

    public EmulatorThread(Path core, Path rom, Path saves) {
        super("Emulador gbamod");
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

    /** Devuelve el fotograma más reciente, o null si no hay uno nuevo. */
    public synchronized Frame pollFrame() {
        Frame frame = latest;
        latest = null;
        return frame;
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
            line = openAudio(OUTPUT_RATE);
            double rate = gba.sampleRate();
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
                if (gba.width() > 0) {
                    Frame frame = new Frame(gba.width(), gba.height(), gba.aspect(), gba.frame().clone());
                    synchronized (this) {
                        latest = frame;
                    }
                }
                if (line != null && !fastForward) play(line, gba.audio(), gba.audioLength(), rate, bytes);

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

    /** Convierte del ritmo de cada consola a 48 kHz y lo envía a los altavoces. */
    private void play(SourceDataLine line, short[] samples, int length, double rate, byte[] bytes) {
        float v = volume;
        int in = length / 2;
        int out = Math.min((int) Math.round(in * OUTPUT_RATE / rate), bytes.length / 4);
        for (int i = 0; i < out; i++) {
            int from = Math.min((int) (i * rate / OUTPUT_RATE), in - 1);
            for (int channel = 0; channel < 2; channel++) {
                int value = (int) (samples[from * 2 + channel] * v);
                bytes[i * 4 + channel * 2] = (byte) value;
                bytes[i * 4 + channel * 2 + 1] = (byte) (value >> 8);
            }
        }
        // Solo lo que quepa, para no bloquear la emulación
        line.write(bytes, 0, Math.min(out * 4, line.available() & ~3));
    }
}
