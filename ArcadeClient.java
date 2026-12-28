package com.carlos.gbamod.client;

import com.carlos.gbamod.core.EmulatorThread;
import com.carlos.gbamod.core.FrameCodec;
import com.carlos.gbamod.net.Payloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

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

    private ArcadeClient() { }

    public static void open(BlockPos pos) {
        using = pos.immutable();
        encoder = new FrameCodec.Encoder();
        GbaClient.openArcade(using);
    }

    public static void off(BlockPos pos) {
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
        if (!pos.equals(using)) return;
        long now = System.currentTimeMillis();
        if (now - lastSent < 48) return; // unos 20 fps
        lastSent = now;

        Cabinet cabinet = CABINETS.computeIfAbsent(pos, p -> new Cabinet());
        cabinet.screen.upload(frame.pixels(), frame.width(), frame.height(), frame.aspect());

        FrameCodec.Packet packet = encoder.encode(frame.pixels(), frame.width(), frame.height());
        if (packet == null) return;
        int parts = (packet.data().length + Payloads.CHUNK - 1) / Payloads.CHUNK;
        if (parts > Payloads.MAX_PARTS) return;
        for (int i = 0; i < parts; i++) {
            byte[] chunk = Arrays.copyOfRange(packet.data(), i * Payloads.CHUNK,
                    Math.min(packet.data().length, (i + 1) * Payloads.CHUNK));
            PacketDistributor.sendToServer(new Payloads.Frame(pos, packet.sequence(), packet.keyframe(),
                    packet.width(), packet.height(), frame.aspect(), i, parts, chunk));
        }
    }

    static Cabinet cabinet(BlockPos pos) {
        return CABINETS.get(pos);
    }

    private static boolean machineScreenOpen() {
        var screen = Minecraft.getInstance().screen;
        return screen instanceof RomListScreen list && list.machine() != null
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
        CABINETS.values().forEach(cabinet -> cabinet.screen.release());
        CABINETS.clear();
    }
}
