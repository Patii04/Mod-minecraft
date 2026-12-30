package com.carlos.gbamod.net;

import com.carlos.gbamod.client.ArcadeClient;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Network {
    private Network() { }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("3");
        // Las lambdas evitan que un servidor dedicado cargue clases del cliente
        registrar.playToClient(Payloads.Open.TYPE, Payloads.Open.CODEC,
                (payload, context) -> ArcadeClient.open(payload.pos(), payload.fps()));
        registrar.playToClient(Payloads.Off.TYPE, Payloads.Off.CODEC,
                (payload, context) -> ArcadeClient.off(payload.pos()));
        registrar.playToServer(Payloads.Release.TYPE, Payloads.Release.CODEC,
                (payload, context) -> ArcadeSessions.release((ServerPlayer) context.player(), payload.pos()));
        registrar.playToClient(Payloads.Listen.TYPE, Payloads.Listen.CODEC,
                (payload, context) -> ArcadeClient.listen(payload.pos(), payload.on()));
        registrar.playToClient(Payloads.Playing.TYPE, Payloads.Playing.CODEC,
                (payload, context) -> ArcadeClient.playing(payload.pos(), payload.name(), payload.title()));
        registrar.playToServer(Payloads.Title.TYPE, Payloads.Title.CODEC,
                (payload, context) -> ArcadeSessions.title((ServerPlayer) context.player(), payload));
        registrar.playBidirectional(Payloads.Audio.TYPE, Payloads.Audio.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                ArcadeSessions.relayAudio(player, payload);
            } else {
                ArcadeClient.audio(payload);
            }
        });
        // La imagen viaja en los dos sentidos
        registrar.playBidirectional(Payloads.Frame.TYPE, Payloads.Frame.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                ArcadeSessions.relay(player, payload);
            } else {
                ArcadeClient.frame(payload);
            }
        });
    }
}
