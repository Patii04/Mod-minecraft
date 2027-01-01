package com.carlos.gbamod.client;

import com.carlos.gbamod.core.Adpcm;
import com.carlos.gbamod.core.AudioPlayer;
import com.carlos.gbamod.core.EmulatorThread;
import com.carlos.gbamod.core.FrameCodec;
import com.carlos.gbamod.net.Payloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lado cliente de las máquinas: la que uso yo y las pantallas que veo. */
public final class ArcadeClient {
    /** Lo que se ve en el mueble de cada máquina encendida. */
    static final class Cabinet {
        final ScreenTexture screen = new ScreenTexture();
        private final FrameCodec.Decoder decoder = new FrameCodec.Decoder();
        private ByteArrayOutputStream parts;
        private int sequence, nextPart;
    }

    private static final Map<BlockPos, Cabinet> CABINETS = new HashMap<>();
    private static BlockPos using;
    private static FrameCodec.Encoder encoder;
    private static long lastSent;
    private static final ExecutorService ENCODING = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Imagen gbamod");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile boolean encoding;
    private static int[] outgoing = new int[0];
    private static int interval = 50;
    private static final Map<BlockPos, String> NAMES = new HashMap<>();
    private static final Map<BlockPos, String> TITLES = new HashMap<>();
    private static BlockPos listening;
    private static AudioPlayer player;

    private ArcadeClient() { }

    public static void open(BlockPos pos, int fps) {
        interval = 1000 / Math.max(1, fps);
        using = pos.immutable();
        encoder = new FrameCodec.Encoder();
        GbaClient.openArcade(using);
    }

    public static void playing(BlockPos pos, String name, String title) {
        NAMES.put(pos.immutable(), name);
        TITLES.put(pos.immutable(), title);
    }

    public static void listen(BlockPos pos, boolean on) {
        stopListening();
        if (on) {
            listening = pos.immutable();
            player = new AudioPlayer();
            player.start();
        }
    }

    public static void audio(Payloads.Audio audio) {
        if (player != null && audio.pos().equals(listening)) player.offer(Adpcm.decode(audio.data()));
    }

    private static void stopListening() {
        if (player != null) player.shutdown();
        player = null;
        listening = null;
    }

    static void sendAudio(BlockPos pos, short[] block) {
        if (pos.equals(using)) {
            PacketDistributor.sendToServer(new Payloads.Audio(pos, Adpcm.encode(block, block.length)));
        }
    }

    /** Mi máquina ha cambiado de juego ("" = en la lista). */
    static void title(BlockPos pos, String title) {
        if (!pos.equals(using)) return;
        String cut = title.length() > 120 ? title.substring(0, 120) : title;
        TITLES.put(pos, cut);
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new Payloads.Title(pos, cut));
        }
    }

    static String title(BlockPos pos) {
        return TITLES.getOrDefault(pos, "");
    }

    /** Texto del cartel del mueble. */
    static String name(BlockPos pos) {
        var me = Minecraft.getInstance().player;
        if (pos.equals(using) && me != null) return me.getGameProfile().getName();
        return NAMES.getOrDefault(pos, "ARCADE");
    }

    public static void off(BlockPos pos) {
        NAMES.remove(pos);
        TITLES.remove(pos);
        if (pos.equals(listening)) stopListening();
        Cabinet cabinet = CABINETS.remove(pos);
        if (cabinet != null) cabinet.screen.release();
        if (pos.equals(using)) {
            using = null;
            if (machineScreenOpen()) Minecraft.getInstance().setScreen(null);
        }
    }

    public static void frame(Payloads.Frame f) {
        Cabinet cabinet = CABINETS.computeIfAbsent(f.pos(), p -> new Cabinet());
        if (f.part() == 0) {
            cabinet.parts = new ByteArrayOutputStream();
            cabinet.sequence = f.sequence();
            cabinet.nextPart = 0;
        }
        if (cabinet.parts == null || f.sequence() != cabinet.sequence || f.part() != cabinet.nextPart
                || f.parts() > Payloads.MAX_PARTS) return;
        cabinet.parts.writeBytes(f.data());
        if (++cabinet.nextPart < f.parts()) return;

        int[] pixels = cabinet.decoder.decode(new FrameCodec.Packet(f.sequence(), f.keyframe(),
                f.width(), f.height(), cabinet.parts.toByteArray()));
        cabinet.parts = null;
        if (pixels != null) cabinet.screen.upload(pixels, f.width(), f.height(), f.aspect());
    }

    /** Lo llama la pantalla de juego con cada fotograma propio. */
    static void show(BlockPos pos, EmulatorThread.Frame frame) {
        if (!ready(pos)) return;
        lastSent = System.currentTimeMillis();

        Cabinet cabinet = CABINETS.computeIfAbsent(pos, p -> new Cabinet());
        cabinet.screen.upload(frame.pixels(), frame.width(), frame.height(), frame.aspect());

        // Comprimir la imagen cuesta: se hace aparte para no frenar el dibujado del juego
        int size = frame.width() * frame.height();
        if (outgoing.length != size) outgoing = new int[size];
        System.arraycopy(frame.pixels(), 0, outgoing, 0, size);
        encoding = true;
        int[] pixels = outgoing;
        FrameCodec.Encoder current = encoder;
        int width = frame.width(), height = frame.height();
        float aspect = frame.aspect();
        ENCODING.execute(() -> {
            try {
                FrameCodec.Packet packet = current.encode(pixels, width, height);
                if (packet != null) Minecraft.getInstance().execute(() -> send(pos, current, packet, aspect));
            } finally {
                encoding = false;
            }
        });
    }

    /** Toca mandar otro fotograma a los demás. */
    static boolean ready(BlockPos pos) {
        return pos.equals(using) && !encoding && System.currentTimeMillis() - lastSent >= interval - 3;
    }

    private static void send(BlockPos pos, FrameCodec.Encoder from, FrameCodec.Packet packet, float aspect) {
        if (!pos.equals(using) || from != encoder || Minecraft.getInstance().getConnection() == null) return;
        int parts = (packet.data().length + Payloads.CHUNK - 1) / Payloads.CHUNK;
        if (parts > Payloads.MAX_PARTS) return;
        for (int i = 0; i < parts; i++) {
            byte[] chunk = Arrays.copyOfRange(packet.data(), i * Payloads.CHUNK,
                    Math.min(packet.data().length, (i + 1) * Payloads.CHUNK));
            PacketDistributor.sendToServer(new Payloads.Frame(pos, packet.sequence(), packet.keyframe(),
                    packet.width(), packet.height(), aspect, i, parts, chunk));
        }
    }

    static Cabinet cabinet(BlockPos pos) {
        return CABINETS.get(pos);
    }

    private static boolean machineScreenOpen() {
        var screen = Minecraft.getInstance().screen;
        return screen instanceof PadMenuScreen menu && menu.machine() != null
                || screen instanceof GbaScreen game && game.machine() != null;
    }

    static void onTick(ClientTickEvent.Post event) {
        // Si he cerrado los menús de la máquina, la dejo libre
        if (using != null && !machineScreenOpen()) {
            if (Minecraft.getInstance().getConnection() != null) {
                PacketDistributor.sendToServer(new Payloads.Release(using));
            }
            using = null;
        }
        // El volumen de la máquina que escucho baja con la distancia
        Minecraft mc = Minecraft.getInstance();
        if (player != null && mc.player != null) {
            double distance = Math.sqrt(mc.player.distanceToSqr(Vec3.atCenterOf(listening)));
            float near = (float) Math.max(0, 1 - distance / 10);
            player.setVolume(near * GbaClient.bindings().volume() / 100f
                    * mc.options.getSoundSourceVolume(SoundSource.MASTER));
        }
        // Pantallas que ya no reciben imagen (me he alejado)
        long now = System.currentTimeMillis();
        CABINETS.values().removeIf(cabinet -> {
            boolean old = now - cabinet.screen.updated > 6000;
            if (old) cabinet.screen.release();
            return old;
        });
    }

    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        using = null;
        stopListening();
        NAMES.clear();
        TITLES.clear();
        CABINETS.values().forEach(cabinet -> cabinet.screen.release());
        CABINETS.clear();
    }
}
