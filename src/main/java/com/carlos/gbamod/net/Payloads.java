package com.carlos.gbamod.net;

import com.carlos.gbamod.GbaMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Mensajes entre cliente y servidor. */
public final class Payloads {
    /** Límite de cada trozo: un paquete del cliente al servidor no puede pasar de 32767 bytes. */
    public static final int CHUNK = 30_000;
    public static final int MAX_PARTS = 70;

    private Payloads() { }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(GbaMod.MOD_ID, name));
    }

    /** Servidor -> jugador: tienes la máquina, abre la lista de juegos. */
    public record Open(BlockPos pos, int fps) implements CustomPacketPayload {
        public static final Type<Open> TYPE = Payloads.type("open");
        public static final StreamCodec<FriendlyByteBuf, Open> CODEC =
                CustomPacketPayload.codec((p, b) -> { b.writeBlockPos(p.pos); b.writeVarInt(p.fps); },
                        b -> new Open(b.readBlockPos(), b.readVarInt()));
        @Override public Type<Open> type() { return TYPE; }
    }

    /** Jugador -> servidor: dejo la máquina. */
    public record Release(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Release> TYPE = Payloads.type("release");
        public static final StreamCodec<FriendlyByteBuf, Release> CODEC =
                CustomPacketPayload.codec((p, b) -> b.writeBlockPos(p.pos), b -> new Release(b.readBlockPos()));
        @Override public Type<Release> type() { return TYPE; }
    }

    /** Servidor -> clientes: esa máquina se ha apagado. */
    public record Off(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Off> TYPE = Payloads.type("off");
        public static final StreamCodec<FriendlyByteBuf, Off> CODEC =
                CustomPacketPayload.codec((p, b) -> b.writeBlockPos(p.pos), b -> new Off(b.readBlockPos()));
        @Override public Type<Off> type() { return TYPE; }
    }

    /** Un trozo de fotograma. Va del jugador al servidor y de este a los espectadores. */
    public record Frame(BlockPos pos, int sequence, boolean keyframe, int width, int height, float aspect,
                        int part, int parts, byte[] data) implements CustomPacketPayload {
        public static final Type<Frame> TYPE = Payloads.type("frame");
        public static final StreamCodec<FriendlyByteBuf, Frame> CODEC =
                CustomPacketPayload.codec(Frame::write, Frame::read);

        private void write(FriendlyByteBuf b) {
            b.writeBlockPos(pos);
            b.writeVarInt(sequence);
            b.writeBoolean(keyframe);
            b.writeVarInt(width);
            b.writeVarInt(height);
            b.writeFloat(aspect);
            b.writeVarInt(part);
            b.writeVarInt(parts);
            b.writeByteArray(data);
        }

        private static Frame read(FriendlyByteBuf b) {
            return new Frame(b.readBlockPos(), b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(),
                    b.readFloat(), b.readVarInt(), b.readVarInt(), b.readByteArray(CHUNK));
        }

        @Override public Type<Frame> type() { return TYPE; }
    }

    /** Sonido comprimido: del jugador al servidor y de este a quien escucha. */
    public record Audio(BlockPos pos, byte[] data) implements CustomPacketPayload {
        public static final int MAX = 4000;
        public static final Type<Audio> TYPE = Payloads.type("audio");
        public static final StreamCodec<FriendlyByteBuf, Audio> CODEC =
                CustomPacketPayload.codec((p, b) -> { b.writeBlockPos(p.pos); b.writeByteArray(p.data); },
                        b -> new Audio(b.readBlockPos(), b.readByteArray(MAX)));
        @Override public Type<Audio> type() { return TYPE; }
    }

    /** Servidor -> jugador: empiezas o dejas de escuchar esa máquina. */
    public record Listen(BlockPos pos, boolean on) implements CustomPacketPayload {
        public static final Type<Listen> TYPE = Payloads.type("listen");
        public static final StreamCodec<FriendlyByteBuf, Listen> CODEC =
                CustomPacketPayload.codec((p, b) -> { b.writeBlockPos(p.pos); b.writeBoolean(p.on); },
                        b -> new Listen(b.readBlockPos(), b.readBoolean()));
        @Override public Type<Listen> type() { return TYPE; }
    }

    /** Jugador -> servidor: el juego que tengo puesto. */
    public record Title(BlockPos pos, String title) implements CustomPacketPayload {
        public static final Type<Title> TYPE = Payloads.type("title");
        public static final StreamCodec<FriendlyByteBuf, Title> CODEC =
                CustomPacketPayload.codec((p, b) -> { b.writeBlockPos(p.pos); b.writeUtf(p.title, 128); },
                        b -> new Title(b.readBlockPos(), b.readUtf(128)));
        @Override public Type<Title> type() { return TYPE; }
    }

    /** Servidor -> espectadores: quién está jugando y a qué. */
    public record Playing(BlockPos pos, String name, String title) implements CustomPacketPayload {
        public static final Type<Playing> TYPE = Payloads.type("playing");
        public static final StreamCodec<FriendlyByteBuf, Playing> CODEC =
                CustomPacketPayload.codec((p, b) -> { b.writeBlockPos(p.pos); b.writeUtf(p.name, 40); b.writeUtf(p.title, 128); },
                        b -> new Playing(b.readBlockPos(), b.readUtf(40), b.readUtf(128)));
        @Override public Type<Playing> type() { return TYPE; }
    }
}
