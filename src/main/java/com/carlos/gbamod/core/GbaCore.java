package com.carlos.gbamod.core;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/**
 * Envoltorio de un núcleo libretro (el de cualquier consola admitida). NO es seguro entre hilos:
 * todos los métodos deben llamarse desde el mismo hilo.
 */
public final class GbaCore implements AutoCloseable {
    // Identificadores de botón de libretro
    public static final int B = 0, Y = 1, SELECT = 2, START = 3, UP = 4, DOWN = 5,
            LEFT = 6, RIGHT = 7, A = 8, X = 9, L = 10, R = 11;
    // Segunda cruceta (Virtual Boy): se envía como stick analógico derecho
    public static final int UP2 = 16, DOWN2 = 17, LEFT2 = 18, RIGHT2 = 19;

    private static final int ENV_GET_CAN_DUPE = 3;
    private static final int ENV_GET_SYSTEM_DIRECTORY = 9;
    private static final int ENV_SET_PIXEL_FORMAT = 10;
    private static final int ENV_GET_SAVE_DIRECTORY = 31;
    private static final int FORMAT_XRGB8888 = 1;
    private static final int FORMAT_RGB565 = 2;
    private static final int MEMORY_SAVE_RAM = 0;

    private final Libretro lib;
    private final Memory directory;
    private final Path saveFile;
    private final Path stateBase;

    /** Último fotograma en formato ABGR (el que usa NativeImage). */
    private int[] frame = new int[0];
    private int width, height;
    private float aspect;
    private short[] audio = new short[8192];
    private int audioLength;
    private int pixelFormat;
    private int buttons;
    private byte[] lastSave;
    private double fps;
    private double sampleRate;

    // Hay que guardar referencias a los callbacks o el recolector los borra
    private final Libretro.Environment environment = this::environment;
    private final Libretro.VideoRefresh video = this::video;
    private final Libretro.AudioSample audioSample = (l, r) -> { };
    private final Libretro.AudioBatch audioBatch = this::audio;
    private final Libretro.InputPoll inputPoll = () -> { };
    private final Libretro.InputState inputState =
            this::input;

    public GbaCore(Path coreLibrary, Path rom, Path saveDir) throws IOException {
        Files.createDirectories(saveDir);
        String file = rom.getFileName().toString();
        // Las partidas de GBA conservan el nombre antiguo; el resto evita choques entre consolas
        String name = ConsoleType.of(rom) == ConsoleType.GBA ? file.replaceFirst("\\.[^.]+$", "") : file;
        saveFile = saveDir.resolve(name + ".sav");
        stateBase = saveDir.resolve(name + ".state");

        byte[] dir = saveDir.toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8);
        directory = new Memory(dir.length + 1L);
        directory.write(0, dir, 0, dir.length);
        directory.setByte(dir.length, (byte) 0);

        byte[] bytes = Files.readAllBytes(rom);
        if (bytes.length == 0) throw new IOException("La ROM está vacía");

        lib = Native.load(coreLibrary.toAbsolutePath().toString(), Libretro.class);
        lib.retro_set_environment(environment);
        lib.retro_init();
        lib.retro_set_video_refresh(video);
        lib.retro_set_audio_sample(audioSample);
        lib.retro_set_audio_sample_batch(audioBatch);
        lib.retro_set_input_poll(inputPoll);
        lib.retro_set_input_state(inputState);

        Memory romMemory = new Memory(bytes.length);
        romMemory.write(0, bytes, 0, bytes.length);
        Libretro.GameInfo info = new Libretro.GameInfo();
        info.path = rom.toAbsolutePath().toString();
        info.data = romMemory;
        info.size = new Libretro.SizeT(bytes.length);
        if (!lib.retro_load_game(info)) {
            lib.retro_deinit();
            throw new IOException("El emulador no ha podido cargar la ROM");
        }

        Libretro.AvInfo av = new Libretro.AvInfo();
        lib.retro_get_system_av_info(av);
        fps = av.fps;
        sampleRate = av.sampleRate;
        aspect = av.aspectRatio;
        loadSave();
    }

    public double fps() { return fps; }
    public double sampleRate() { return sampleRate; }
    /** Píxeles del último fotograma: width() * height(). */
    public int[] frame() { return frame; }
    public int width() { return width; }
    public int height() { return height; }
    /** Proporción ancho/alto con la que hay que mostrar la imagen. */
    public float aspect() { return aspect > 0 ? aspect : height > 0 ? (float) width / height : 1.5f; }
    /** Muestras estéreo intercaladas del último fotograma; válidas las primeras audioLength(). */
    public short[] audio() { return audio; }
    public int audioLength() { return audioLength; }

    public void runFrame(int buttonMask) {
        buttons = buttonMask;
        audioLength = 0;
        lib.retro_run();
    }

    // ---- Partidas guardadas (el guardado propio del juego) ----

    private Pointer saveRam() { return lib.retro_get_memory_data(MEMORY_SAVE_RAM); }
    private int saveRamSize() { return lib.retro_get_memory_size(MEMORY_SAVE_RAM).intValue(); }

    private void loadSave() throws IOException {
        Pointer ram = saveRam();
        int size = saveRamSize();
        if (ram == null || size <= 0) return;
        if (Files.exists(saveFile)) {
            byte[] data = Files.readAllBytes(saveFile);
            ram.write(0, data, 0, Math.min(data.length, size));
        }
        lastSave = ram.getByteArray(0, size);
    }

    /** Escribe el .sav solo si el juego ha cambiado su memoria de guardado. */
    public void flushSave() throws IOException {
        Pointer ram = saveRam();
        int size = saveRamSize();
        if (ram == null || size <= 0) return;
        byte[] now = ram.getByteArray(0, size);
        if (Arrays.equals(now, lastSave)) return;
        writeSafely(saveFile, now);
        lastSave = now;
    }

    // ---- Estados (guardado instantáneo) ----

    /** El hueco 1 conserva el nombre antiguo, así no se pierde lo ya guardado. */
    private Path stateFile(int slot) {
        return slot <= 1 ? stateBase : stateBase.resolveSibling(stateBase.getFileName() + Integer.toString(slot));
    }

    public boolean saveState(int slot) throws IOException {
        int size = lib.retro_serialize_size().intValue();
        Memory buffer = new Memory(size);
        if (!lib.retro_serialize(buffer, new Libretro.SizeT(size))) return false;
        writeSafely(stateFile(slot), buffer.getByteArray(0, size));
        return true;
    }

    public boolean loadState(int slot) throws IOException {
        if (!Files.exists(stateFile(slot))) return false;
        byte[] data = Files.readAllBytes(stateFile(slot));
        if (data.length == 0) return false;
        Memory buffer = new Memory(data.length);
        buffer.write(0, data, 0, data.length);
        return lib.retro_unserialize(buffer, new Libretro.SizeT(data.length));
    }

    private static void writeSafely(Path target, byte[] data) throws IOException {
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(temp, data);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public void close() throws IOException {
        try {
            flushSave();
        } finally {
            lib.retro_unload_game();
            lib.retro_deinit();
        }
    }

    // ---- Callbacks del núcleo ----

    private boolean environment(int cmd, Pointer data) {
        switch (cmd) {
            case ENV_GET_CAN_DUPE -> data.setByte(0, (byte) 1);
            case ENV_GET_SYSTEM_DIRECTORY, ENV_GET_SAVE_DIRECTORY -> data.setPointer(0, directory);
            case ENV_SET_PIXEL_FORMAT -> {
                int format = data.getInt(0);
                if (format != FORMAT_XRGB8888 && format != FORMAT_RGB565) return false;
                pixelFormat = format;
            }
            default -> { return false; }
        }
        return true;
    }

    private void video(Pointer data, int w, int h, Libretro.SizeT pitch) {
        if (data == null || w <= 0 || h <= 0) return; // fotograma repetido
        if (w != width || h != height) {
            width = w;
            height = h;
            frame = new int[w * h];
        }
        for (int y = 0; y < h; y++) {
            long row = y * pitch.longValue();
            if (pixelFormat == FORMAT_XRGB8888) {
                int[] line = data.getIntArray(row, w);
                for (int x = 0; x < w; x++) {
                    int c = line[x];
                    frame[y * w + x] = abgr((c >> 16) & 255, (c >> 8) & 255, c & 255);
                }
            } else {
                short[] line = data.getShortArray(row, w);
                for (int x = 0; x < w; x++) {
                    int c = line[x] & 0xFFFF;
                    int r, g, b = c & 31;
                    if (pixelFormat == FORMAT_RGB565) {
                        r = c >> 11;
                        g = (c >> 5) & 63;
                        g = (g << 2) | (g >> 4);
                    } else { // 0RGB1555, el formato por defecto de libretro
                        r = (c >> 10) & 31;
                        g = (c >> 5) & 31;
                        g = (g << 3) | (g >> 2);
                    }
                    frame[y * w + x] = abgr((r << 3) | (r >> 2), g, (b << 3) | (b >> 2));
                }
            }
        }
    }

    private short input(int port, int device, int index, int id) {
        if (port != 0) return 0;
        if (device == 1) { // mando digital
            return (short) (id >= 0 && id < 16 ? (buttons >> id) & 1 : 0);
        }
        if (device == 5 && index == 1) { // stick derecho: id 0 = X, 1 = Y
            int negative = id == 0 ? LEFT2 : UP2;
            int positive = id == 0 ? RIGHT2 : DOWN2;
            return (short) ((((buttons >> positive) & 1) - ((buttons >> negative) & 1)) * 0x7FFF);
        }
        return 0;
    }

    private static int abgr(int r, int g, int b) {
        return 0xFF000000 | (b << 16) | (g << 8) | r;
    }

    private Libretro.SizeT audio(Pointer data, Libretro.SizeT frames) {
        int count = frames.intValue() * 2;
        if (audioLength + count > audio.length) {
            audio = Arrays.copyOf(audio, (audioLength + count) * 2);
        }
        data.read(0, audio, audioLength, count);
        audioLength += count;
        return frames;
    }
}
