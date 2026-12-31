package com.carlos.gbamod.core;

import com.sun.jna.CallbackReference;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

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
    private static final int ENV_GET_VARIABLE = 15;
    private static final int ENV_SET_VARIABLES = 16;
    private static final int ENV_GET_LOG_INTERFACE = 27;
    private static final int ENV_GET_SAVE_DIRECTORY = 31;
    private static final int FORMAT_XRGB8888 = 1;
    private static final int FORMAT_RGB565 = 2;
    private static final int MEMORY_SAVE_RAM = 0;

    /** Núcleos que no se apagan entre juegos. */
    private static final Map<String, Libretro> KEPT = new ConcurrentHashMap<>();
    /** Formato de imagen de cada núcleo que sigue encendido: solo lo dice la primera vez. */
    private static final Map<String, Integer> KEPT_FORMAT = new ConcurrentHashMap<>();
    /** El núcleo se queda con este puntero: no puede borrarlo el recolector. */
    private static final Libretro.Log LOG = (level, format) -> { };

    private final Libretro lib;
    private final String corePath;
    private final boolean keep;
    private final Memory directory;
    private final Path saveFile;
    private final Path stateBase;
    private final Path romPath;

    /** Último fotograma en formato ABGR (el que usa NativeImage). */
    private int[] frame = new int[0];
    private int width, height;
    private float aspect;
    private short[] audio = new short[8192];
    private int audioLength;
    private int pixelFormat;
    private int buttons;
    /** Textos de opciones que el núcleo lee: hay que conservarlos en memoria. */
    private final Map<String, Memory> options = new HashMap<>();
    private final ConsoleType console;
    /** Punto táctil en coordenadas de libretro (-32767..32767 sobre toda la imagen). */
    private int touchX, touchY;
    private boolean touching;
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
        console = ConsoleType.of(rom);
        romPath = rom;
        saveFile = saveDir.resolve(saveName(rom) + ".sav");
        stateBase = saveDir.resolve(saveName(rom) + ".state"); // solo se usa su carpeta

        byte[] dir = saveDir.toAbsolutePath().toString().getBytes(StandardCharsets.UTF_8);
        directory = new Memory(dir.length + 1L);
        directory.write(0, dir, 0, dir.length);
        directory.setByte(dir.length, (byte) 0);

        corePath = coreLibrary.toAbsolutePath().toString();
        boolean melon = corePath.contains("melonds");
        if (console == ConsoleType.DS) dsMelon = melon;
        // DeSmuME se cierra si se apaga y se vuelve a arrancar: se deja encendido (melonDS, al revés)
        keep = console == ConsoleType.DS && !melon;
        Libretro running = keep ? KEPT.get(corePath) : null;
        lib = running != null ? running : Native.load(corePath, Libretro.class);
        if (running != null) pixelFormat = KEPT_FORMAT.getOrDefault(corePath, 0);
        lib.retro_set_environment(environment);
        if (running == null) lib.retro_init();
        if (keep) KEPT.put(corePath, lib);
        lib.retro_set_video_refresh(video);
        lib.retro_set_audio_sample(audioSample);
        lib.retro_set_audio_sample_batch(audioBatch);
        lib.retro_set_input_poll(inputPoll);
        lib.retro_set_input_state(inputState);

        // DeSmuME lee la ROM del disco; el resto la quiere en memoria
        boolean fromDisk = keep;
        long size = Files.size(rom);
        if (size == 0) throw new IOException("El archivo de la ROM está vacío");
        if (console == ConsoleType.DS && !keep && encrypted(rom)) {
            lib.retro_deinit();
            throw new IOException("Esta ROM está cifrada y melonDS no la abre: cambia a DeSmuME en Controles");
        }
        Memory romMemory = fromDisk ? null : load(rom, size);
        Libretro.GameInfo info = new Libretro.GameInfo();
        info.path = rom.toAbsolutePath().toString();
        info.data = romMemory;
        info.size = new Libretro.SizeT(fromDisk ? 0 : size);
        if (!lib.retro_load_game(info)) {
            if (!keep) lib.retro_deinit();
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

    public void setTouch(int x, int y, boolean down) {
        touchX = x;
        touchY = y;
        touching = down;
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

    private static String saveName(Path rom) {
        String file = rom.getFileName().toString();
        // Las partidas de GBA conservan el nombre antiguo; el resto evita choques entre consolas
        return ConsoleType.of(rom) == ConsoleType.GBA ? file.replaceFirst("\\.[^.]+$", "") : file;
    }

    /** Archivo de un hueco. El 1 conserva el nombre antiguo; el 0 es el autoguardado al salir. */
    public static Path stateFile(Path saveDir, Path rom, int slot) {
        return stateFile(saveDir, rom, slot, dsMelon);
    }

    private static Path stateFile(Path saveDir, Path rom, int slot, boolean melon) {
        String emulator = melon && ConsoleType.of(rom) == ConsoleType.DS ? ".melon" : "";
        String base = saveName(rom) + emulator + ".state";
        return saveDir.resolve(slot == 1 ? base : slot == 0 ? base + ".auto" : base + slot);
    }

    private Path stateFile(int slot) {
        // El emulador con el que se abrió este juego, aunque luego se cambie en Controles
        return stateFile(stateBase.getParent(), romPath, slot, corePath.contains("melonds"));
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
            if (!keep) lib.retro_deinit();
        }
    }

    // ---- Callbacks del núcleo ----

    private boolean environment(int cmd, Pointer data) {
        switch (cmd) {
            case ENV_GET_CAN_DUPE -> data.setByte(0, (byte) 1);
            case ENV_GET_SYSTEM_DIRECTORY, ENV_GET_SAVE_DIRECTORY -> data.setPointer(0, directory);
            // Algunos núcleos se cierran de golpe si no hay dónde escribir el registro
            case ENV_GET_LOG_INTERFACE -> data.setPointer(0, CallbackReference.getFunctionPointer(LOG));
            // Si no se acepta su lista de opciones, melonDS no llega a leer ninguna
            case ENV_SET_VARIABLES -> { return corePath.contains("melonds"); }
            case ENV_GET_VARIABLE -> {
                // struct retro_variable { const char *key; const char *value; }
                String value = option(data.getPointer(0).getString(0));
                if (value == null) return false;
                data.setPointer(Native.POINTER_SIZE, options.computeIfAbsent(value, GbaCore::cString));
            }
            case ENV_SET_PIXEL_FORMAT -> {
                int format = data.getInt(0);
                if (format != FORMAT_XRGB8888 && format != FORMAT_RGB565) return false;
                pixelFormat = format;
                if (keep) KEPT_FORMAT.put(corePath, format);
            }
            default -> { return false; }
        }
        return true;
    }

    /** DS: se usa melonDS (true) o DeSmuME. Sus estados no son compatibles y van en archivos distintos. */
    public static volatile boolean dsMelon = false;

    /** DS: modo rápido del emulador. DeSmuME solo lo lee en el primer juego tras arrancar Minecraft. */
    public static volatile boolean dsFast = true;

    /** Copia el archivo a memoria nativa por trozos: las ROM de DS no caben bien en la de Java. */
    private static Memory load(Path file, long size) throws IOException {
        Memory memory = new Memory(size);
        byte[] chunk = new byte[1 << 20];
        try (InputStream in = Files.newInputStream(file)) {
            long offset = 0;
            for (int read; offset < size && (read = in.read(chunk)) > 0; offset += read) {
                memory.write(offset, chunk, 0, (int) Math.min(read, size - offset));
            }
        }
        return memory;
    }

    /**
     * Un juego comercial de DS sin descifrar empieza de otra forma; melonDS sin BIOS no puede con él.
     * Es la misma comprobación que hace melonDS.
     */
    static boolean encrypted(Path rom) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(rom.toFile(), "r")) {
            if (in.length() < 0x200) return false;
            byte[] code = new byte[4];
            in.seek(0x0C);
            in.readFully(code);
            in.seek(0x20);
            long arm9 = Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
            boolean homebrew = arm9 < 0x4000 || Arrays.equals(code, "####".getBytes(StandardCharsets.US_ASCII));
            if (homebrew || arm9 + 0x14 > in.length()) return false;
            in.seek(arm9);
            int first = in.readInt();
            in.seek(arm9 + 0x10);
            int marker = 0xFFDEFFE7; // E7FFDEFF leído al revés
            return first != marker || in.readInt() == marker;
        }
    }

    private static String option(String key) {
        return switch (key) {
            // El modo rápido va casi 3 veces más deprisa; se puede quitar en Controles
            case "desmume_cpu_mode" -> dsFast ? "jit" : "interpreter";
            case "desmume_pointer_type" -> "touch";
            case "desmume_num_cores" -> "4";
            case "desmume_pointer_mouse" -> "enabled";
            case "desmume_firmware_language" -> "Spanish";
            // Sin modo rápido: es el sospechoso del cierre en Windows
            case "melonds_jit_enable" -> "disabled";
            // Este atajo del modo rápido atrapa fallos de memoria y puede chocar con Java
            case "melonds_jit_fast_memory" -> "disabled";
            // El mod no usa la red del emulador, que en Windows toca controladores del sistema
            case "melonds_network_mode" -> "disabled";
            case "melonds_render_mode" -> "software";
            // Sin tarjetas SD simuladas, que crearían archivos grandes en las partidas
            case "melonds_homebrew_sdcard", "melonds_dsi_sdcard" -> "disabled";
            case "melonds_touch_mode" -> "touch";
            // El cursor ya lo dibuja el mod
            case "melonds_show_cursor" -> "disabled";
            // Sin BIOS: la que trae el emulador, y directo al juego
            case "melonds_sysfile_mode" -> "builtin";
            case "melonds_boot_mode" -> "direct";
            case "melonds_firmware_language" -> "es";
            default -> null;
        };
    }

    private static Memory cString(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        Memory memory = new Memory(bytes.length + 1L);
        memory.write(0, bytes, 0, bytes.length);
        memory.setByte(bytes.length, (byte) 0);
        return memory;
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
        if (device == 6 && index == 0) { // puntero (pantalla táctil de DS)
            return (short) (id == 0 ? touchX : id == 1 ? touchY : id == 2 && touching ? 1 : 0);
        }
        if (console != ConsoleType.DS && device == 5 && index == 1) { // stick derecho: id 0 = X, 1 = Y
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
