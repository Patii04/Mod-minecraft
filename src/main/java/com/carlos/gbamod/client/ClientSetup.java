package com.carlos.gbamod.client;

import com.carlos.gbamod.GbaMod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientSetup {
    private ClientSetup() { }

    public static void init(IEventBus modBus) {
        modBus.addListener(ClientSetup::registerRenderers);
        NeoForge.EVENT_BUS.addListener(ArcadeClient::onTick);
        NeoForge.EVENT_BUS.addListener(ArcadeClient::onLogout);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(GbaMod.ARCADE_ENTITY.get(), ArcadeRenderer::new);
    }
}
