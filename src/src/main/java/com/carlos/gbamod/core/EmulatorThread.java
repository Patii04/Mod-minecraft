package com.carlos.gbamod.core;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ejecuta el emulador a su ritmo (unos 59,7 fps), aparte del hilo de Minecraft. */
public final class EmulatorThread extends Thread {
    private final Path core, rom, saves;
    /** Un fotograma listo para dibujar. */
    public record Frame(int width, int height, float aspect, int[] pixels) { }
    private static final int OUTPUT_RATE = 48_000;
    private Frame latest;
    /** El fotograma que tiene la pantalla y tres copias que se van turnando, para no reservar memoria sin parar. */
    private int[] held;
    private final int[][] pool = new int[3][];
    /** Para el registro: veces que se ha quedado sin sonido y fotogramas que han llegado tarde. */
    private int underruns, lateFrames, droppedSound;
    private long worstLate;

    private volatile boolean running = true;
    private volatile int buttons;
    private volatile boolean fastForward;
    private volatile float volume = 1f;
    private volatile boolean saveRequested, loadRequested;
    private volatile String message = "";
    private volatile long messageAt;
    private volatile boolean paused;
    /** Cada cuánto se guarda solo en el hueco de "Continuar". */
    static final long AUTOSAVE_SECONDS = 180;
    private volatile String error;

    public EmulatorThread(Path core, Path rom, Path saves) {
        // Con pila de sobra: algunos emuladores usan mucha y, si se agota, Windows cierra el juego sin avisar
        super(null, null, "Emulador gbamod", 16L << 20);
        this.core = core;
        this.rom = rom;
        this.saves = saves;
        setDaemon(true);
        setPriority(Thread.NORM_PRIORITY + 2); // que los mods que generan mundo no le quiten el turno
    }

    private final short[] tap = new short[AudioPlayer.RATE / 2];
    private int tapLength;
    private volatile boolean tapEnabled;

    /** Activa la copia del sonido (16 kHz mono) para los espectadores. */
    public void enableTap() { tapEnabled = true; }

    /** Devuelve un bloque de 100 ms, o null si todavía no lo hay. */
    public short[] pollAudio() {
        synchronized (tap) {
            int block = AudioPlayer.RATE / 10;
            if (tapLength < block) return null;
            short[] out = java.util.Arrays.copyOf(tap, block);
            tapLength -= block;
            System.arraycopy(tap, block, tap, 0, tapLength);
            return out;
        }
    }

    public void setButtons(int mask) { buttons = mask; }
    public void setFastForward(boolean on) { fastForward = on; }
    public void setVolume(float v) { volume = v; }
    private volatile int slot = 1;

    public void setSlot(int value) {
        slot = value;
        say("Hueco " + value + " de 3 elegido");
    }

    private void say(String text) {
        messageAt = System.currentTimeMillis();
        message = text;
    }

    /** Con el juego en pausa se puede seguir guardando y cargando. */
    public void setPaused(boolean on) { paused = on; }

    private volatile int touchX, touchY;
    private volatile boolean touching, resume;

    public void setTouch(int x, int y, boolean down) {
        touchX = x;
        touchY = y;
        touching = down;
    }

    /** Al arrancar, seguir justo donde se salió. Llamar antes de start(). */
    public void resumeAuto() { resume = true; }

    public void requestSaveState() { saveRequested = true; }
    public void requestLoadState() { loadRequested = true; }
    /** El último aviso, durante unos segundos. */
    public String message() { return System.currentTimeMillis() - messageAt < 4000 ? message : ""; }
    public String error() { return error; }

    /** Devuelve el fotograma más reciente, o null si no hay uno nuevo. */
    public synchronized Frame pollFrame() {
        Frame frame = latest;
        latest = null;
        if (frame != null) held = frame.pixels();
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
            Resampler speakers = new Resampler(gba.sampleRate(), OUTPUT_RATE);
            Resampler network = new Resampler(gba.sampleRate(), AudioPlayer.RATE);
            long nominal = (long) (1_000_000_000L / gba.fps());
            long next = System.nanoTime();
            byte[] bytes = new byte[16384];
            byte[] small = new byte[8192];
            byte[] silence = new byte[line == null ? 0 : line.getBufferSize() / 2 & ~3];
            if (line != null) line.write(silence, 0, silence.length);
            long frames = 0;
            long sinceSave = 0, autosaveEvery = (long) (gba.fps() * AUTOSAVE_SECONDS);
            boolean wasPaused = false;
            Path auto = GbaCore.stateFile(saves, rom, 0);
            if (resume) {
                gba.runFrame(0); // algunos emuladores no cargan antes del primer fotograma
                if (gba.newerSave(auto)) say("Hay una partida guardada más nueva: se usa esa");
                else if (gba.loadState(0)) say("Sigues donde lo dejaste");
            }
            // Se vuelve a crear al salir bien; así nunca se carga uno atrasado
            Files.deleteIfExists(auto);

            while (running) {
                if (saveRequested) {
                    saveRequested = false;
                    say(gba.saveState(slot) ? "Estado guardado en el hueco " + slot : "No se pudo guardar el estado");
                }
                if (loadRequested) {
                    loadRequested = false;
                    say(gba.loadState(slot) ? "Cargado el hueco " + slot : "El hueco " + slot + " está vacío");
                }

                if (paused) {
                    wasPaused = true;
                    Thread.sleep(10);
                    continue;
                }
                if (wasPaused) { // volver sin contar la pausa como un corte ni un retraso
                    wasPaused = false;
                    next = System.nanoTime();
                    if (line != null && line.available() == line.getBufferSize()) {
                        line.write(silence, 0, silence.length);
                    }
                }

                boolean fast = fastForward;
                int repeat = fast ? 4 : 1;
                gba.setTouch(touchX, touchY, touching);
                for (int i = 0; i < repeat; i++) gba.runFrame(buttons);
                if (gba.width() > 0) {
                    publish(gba.width(), gba.height(), gba.aspect(), gba.frame());
                }

                // El ritmo lo marca el reloj, así los fotogramas salen espaciados por igual
                long step = nominal;
                if (line != null && !fast) {
                    int capacity = line.getBufferSize();
                    int filled = capacity - line.available();
                    if (filled == 0) { // se vació: recargar
                        underruns++;
                        line.write(silence, 0, silence.length / 2 & ~3);
                    }
                    int count = speakers.convert(gba.audio(), gba.audioLength(), volume, bytes);
                    int written = line.write(bytes, 0, Math.min(count, line.available() & ~3));
                    if (written < count) droppedSound++;
                    step = Pacer.step(nominal, filled, capacity);
                }
                if (tapEnabled && !fast) {
                    int count = network.convert(gba.audio(), gba.audioLength(), 1f, small);
                    synchronized (tap) {
                        for (int i = 0; i + 3 < count && tapLength < tap.length; i += 4) {
                            int left = (short) ((small[i] & 255) | (small[i + 1] << 8));
                            int right = (short) ((small[i + 2] & 255) | (small[i + 3] << 8));
                            tap[tapLength++] = (short) ((left + right) / 2);
                        }
                    }
                }

                if (++frames % 300 == 0) gba.flushSave(); // cada 5 s aprox.
                if (++sinceSave >= autosaveEvery) {
                    sinceSave = 0;
                    long before = System.nanoTime();
                    if (gba.saveState(0)) say("Autoguardado");
                    System.out.println("[gbamod] autoguardado en " + (System.nanoTime() - before) / 1_000_000 + " ms");
                }

                next += step;
                long wait = next - System.nanoTime();
                if (wait > 0) {
                    Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
                } else {
                    if (wait < -8_000_000L) {
                        lateFrames++;
                        worstLate = Math.max(worstLate, -wait);
                    }
                    if (wait < -100_000_000L) next = System.nanoTime(); // vamos muy tarde: no intentar recuperar
                }
            }
            gba.saveState(0); // para el botón "Continuar"
            System.out.println("[gbamod] sesion de " + frames + " fotogramas: " + underruns + " cortes de sonido, "
                    + lateFrames + " fotogramas tarde (el peor, " + worstLate / 1_000_000 + " ms), "
                    + droppedSound + " recortes por bufer lleno");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception | UnsatisfiedLinkError e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally {
            if (line != null) line.close();
        }
    }

    private synchronized void publish(int width, int height, float aspect, int[] source) {
        int[] busy = latest == null ? null : latest.pixels();
        int i = 0;
        while (pool[i] != null && (pool[i] == held || pool[i] == busy)) i++;
        if (pool[i] == null || pool[i].length != source.length) pool[i] = new int[source.length];
        System.arraycopy(source, 0, pool[i], 0, source.length);
        latest = new Frame(width, height, aspect, pool[i]);
    }

    private static SourceDataLine openAudio(float rate) {
        try {
            AudioFormat format = new AudioFormat(rate, 16, 2, true, false);
            SourceDataLine line = AudioSystem.getSourceDataLine(format);
            line.open(format, (int) (rate * 0.28f) * 4); // búfer de 280 ms, margen contra los chasquidos
            line.start();
            return line;
        } catch (Exception e) {
            return null; // sin audio, pero el juego sigue
        }
    }
}
