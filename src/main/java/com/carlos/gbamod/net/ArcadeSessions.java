package com.carlos.gbamod.net;

import com.carlos.gbamod.ArcadeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** En el servidor: quién está usando cada máquina y a quién se reenvía su imagen. */
public final class ArcadeSessions {
    private static final double PLAY_DISTANCE = 8;
    private static final double VIEW_DISTANCE = 16;
    private static final Map<GlobalPos, UUID> USERS = new HashMap<>();

    private ArcadeSessions() { }

    public static void request(ServerPlayer player, BlockPos pos) {
        GlobalPos machine = GlobalPos.of(player.level().dimension(), pos);
        UUID user = USERS.get(machine);
        if (user != null && !user.equals(player.getUUID())) {
            player.displayClientMessage(Component.literal("Máquina ocupada"), true);
            return;
        }
        // Un jugador solo puede ocupar una máquina
        List<GlobalPos> others = USERS.entrySet().stream()
                .filter(e -> e.getValue().equals(player.getUUID()) && !e.getKey().equals(machine))
                .map(Map.Entry::getKey).toList();
        others.forEach(other -> free(player.server, other));
        USERS.put(machine, player.getUUID());
        PacketDistributor.sendToPlayer(player, new Payloads.Open(pos));
    }

    static void release(ServerPlayer player, BlockPos pos) {
        GlobalPos machine = GlobalPos.of(player.level().dimension(), pos);
        if (player.getUUID().equals(USERS.get(machine))) free(player.server, machine);
    }

    public static void blockRemoved(ServerLevel level, BlockPos pos) {
        free(level.getServer(), GlobalPos.of(level.dimension(), pos));
    }

    private static void free(MinecraftServer server, GlobalPos machine) {
        UUID user = USERS.remove(machine);
        if (user == null) return;
        ServerLevel level = server.getLevel(machine.dimension());
        if (level == null) return;
        Payloads.Off off = new Payloads.Off(machine.pos());
        for (ServerPlayer player : level.players()) {
            // Al que jugaba se le avisa siempre, para que cierre la pantalla
            if (player.getUUID().equals(user) || near(player, machine.pos(), VIEW_DISTANCE * 2)) {
                PacketDistributor.sendToPlayer(player, off);
            }
        }
    }

    /** Reenvía un trozo de imagen solo si quien lo manda es quien está jugando. */
    static void relay(ServerPlayer sender, Payloads.Frame frame) {
        GlobalPos machine = GlobalPos.of(sender.level().dimension(), frame.pos());
        if (!sender.getUUID().equals(USERS.get(machine))) return;
        if (frame.parts() < 1 || frame.parts() > Payloads.MAX_PARTS
                || frame.part() < 0 || frame.part() >= frame.parts()) return;
        for (ServerPlayer player : sender.serverLevel().players()) {
            if (player != sender && near(player, frame.pos(), VIEW_DISTANCE)) {
                PacketDistributor.sendToPlayer(player, frame);
            }
        }
    }

    private static boolean near(ServerPlayer player, BlockPos pos, double distance) {
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= distance * distance;
    }

    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 10 != 0 || USERS.isEmpty()) return;
        for (Map.Entry<GlobalPos, UUID> entry : new ArrayList<>(USERS.entrySet())) {
            GlobalPos machine = entry.getKey();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getValue());
            ServerLevel level = server.getLevel(machine.dimension());
            if (player == null || !player.isAlive() || player.level() != level
                    || !near(player, machine.pos(), PLAY_DISTANCE)
                    || !(level.getBlockState(machine.pos()).getBlock() instanceof ArcadeBlock)) {
                free(server, machine);
            }
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        List<GlobalPos> mine = USERS.entrySet().stream()
                .filter(e -> e.getValue().equals(player.getUUID())).map(Map.Entry::getKey).toList();
        mine.forEach(machine -> free(player.server, machine));
    }

    public static void onStopped(ServerStoppedEvent event) {
        USERS.clear();
    }
}
