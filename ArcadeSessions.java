package com.carlos.gbamod.net;

import com.carlos.gbamod.ArcadeBlock;
import com.carlos.gbamod.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** En el servidor: quién usa cada máquina, quién la ve y quién la escucha. */
public final class ArcadeSessions {
    private static final double PLAY_DISTANCE = 8;
    private static final double LISTEN_DISTANCE = 10;

    private static final class Session {
        final UUID user;
        String title = "";
        final Set<UUID> viewers = new HashSet<>();
        final Set<UUID> rejected = new HashSet<>();
        Session(UUID user) { this.user = user; }
    }

    private static final Map<GlobalPos, Session> SESSIONS = new HashMap<>();
    /** Cada jugador escucha como mucho una máquina. */
    private static final Map<UUID, GlobalPos> LISTENING = new HashMap<>();

    private ArcadeSessions() { }

    private static GlobalPos at(ServerPlayer player, BlockPos pos) {
        return GlobalPos.of(player.level().dimension(), pos);
    }

    private static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    public static void request(ServerPlayer player, BlockPos pos) {
        GlobalPos machine = at(player, pos);
        Session session = SESSIONS.get(machine);
        if (session != null && !session.user.equals(player.getUUID())) {
            tell(player, "Máquina ocupada (agáchate y haz clic para escucharla)");
            return;
        }
        // Un jugador solo puede ocupar una máquina
        List<GlobalPos> others = SESSIONS.entrySet().stream()
                .filter(e -> e.getValue().user.equals(player.getUUID()) && !e.getKey().equals(machine))
                .map(Map.Entry::getKey).toList();
        others.forEach(other -> free(player.server, other));
        if (session == null) {
            if (SESSIONS.size() >= Config.MAX_MACHINES.get()) {
                tell(player, "Límite de máquinas en uso: " + Config.MAX_MACHINES.get());
                return;
            }
            stopListening(player);
            session = new Session(player.getUUID());
            SESSIONS.put(machine, session);
            ArcadeBlock.setLit(player.serverLevel(), pos, true);
            updateViewers(player.server, machine, session);
        }
        PacketDistributor.sendToPlayer(player, new Payloads.Open(pos, Config.FPS.get()));
    }

    public static void toggleListen(ServerPlayer player, BlockPos pos) {
        GlobalPos machine = at(player, pos);
        Session session = SESSIONS.get(machine);
        if (session == null) {
            tell(player, "Nadie está jugando en esta máquina");
        } else if (session.user.equals(player.getUUID())) {
            tell(player, "Es tu máquina");
        } else if (machine.equals(LISTENING.get(player.getUUID()))) {
            stopListening(player);
            tell(player, "Máquina silenciada");
        } else {
            stopListening(player);
            LISTENING.put(player.getUUID(), machine);
            PacketDistributor.sendToPlayer(player, new Payloads.Listen(pos, true));
            tell(player, "Escuchando esta máquina");
        }
    }

    private static void stopListening(ServerPlayer player) {
        GlobalPos old = LISTENING.remove(player.getUUID());
        if (old != null) PacketDistributor.sendToPlayer(player, new Payloads.Listen(old.pos(), false));
    }

    static void release(ServerPlayer player, BlockPos pos) {
        GlobalPos machine = at(player, pos);
        Session session = SESSIONS.get(machine);
        if (session != null && session.user.equals(player.getUUID())) free(player.server, machine);
    }

    public static void blockRemoved(ServerLevel level, BlockPos pos) {
        free(level.getServer(), GlobalPos.of(level.dimension(), pos));
    }

    private static void free(MinecraftServer server, GlobalPos machine) {
        Session session = SESSIONS.remove(machine);
        if (session == null) return;
        LISTENING.values().removeIf(machine::equals);
        ServerLevel level = server.getLevel(machine.dimension());
        if (level == null) return;
        if (level.isLoaded(machine.pos())) ArcadeBlock.setLit(level, machine.pos(), false);
        Payloads.Off off = new Payloads.Off(machine.pos());
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, off);
        }
    }

    /** Mantiene la lista de espectadores: los que ya estaban y siguen cerca, más huecos libres. */
    private static void updateViewers(MinecraftServer server, GlobalPos machine, Session session) {
        ServerLevel level = server.getLevel(machine.dimension());
        ServerPlayer user = server.getPlayerList().getPlayer(session.user);
        if (level == null || user == null) return;
        double distance = Config.VIEW_DISTANCE.get();
        session.viewers.removeIf(id -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            return player == null || player.level() != level || !near(player, machine.pos(), distance);
        });
        for (ServerPlayer player : level.players()) {
            UUID id = player.getUUID();
            if (player == user || session.viewers.contains(id)) continue;
            if (!near(player, machine.pos(), distance)) {
                session.rejected.remove(id);
            } else if (session.viewers.size() < Config.MAX_VIEWERS.get()) {
                session.viewers.add(id);
                PacketDistributor.sendToPlayer(player,
                        new Payloads.Playing(machine.pos(), user.getGameProfile().getName(), session.title));
            } else if (session.rejected.add(id)) {
                tell(player, "Esa máquina ya tiene el máximo de espectadores");
            }
        }
    }

    /** El jugador dice a qué está jugando, para el cartel. */
    static void title(ServerPlayer sender, Payloads.Title title) {
        Session session = ownedBy(sender, title.pos());
        if (session == null) return;
        session.title = title.title();
        for (UUID id : session.viewers) {
            ServerPlayer player = sender.server.getPlayerList().getPlayer(id);
            if (player != null) {
                PacketDistributor.sendToPlayer(player,
                        new Payloads.Playing(title.pos(), sender.getGameProfile().getName(), session.title));
            }
        }
    }

    private static Session ownedBy(ServerPlayer sender, BlockPos pos) {
        Session session = SESSIONS.get(at(sender, pos));
        return session != null && session.user.equals(sender.getUUID()) ? session : null;
    }

    /** Reenvía un trozo de imagen solo si quien lo manda es quien está jugando. */
    static void relay(ServerPlayer sender, Payloads.Frame frame) {
        Session session = ownedBy(sender, frame.pos());
        if (session == null || frame.parts() < 1 || frame.parts() > Payloads.MAX_PARTS
                || frame.part() < 0 || frame.part() >= frame.parts()) return;
        for (UUID id : session.viewers) {
            ServerPlayer player = sender.server.getPlayerList().getPlayer(id);
            if (player != null) PacketDistributor.sendToPlayer(player, frame);
        }
    }

    static void relayAudio(ServerPlayer sender, Payloads.Audio audio) {
        if (ownedBy(sender, audio.pos()) == null) return;
        GlobalPos machine = at(sender, audio.pos());
        for (ServerPlayer player : sender.serverLevel().players()) {
            if (machine.equals(LISTENING.get(player.getUUID())) && near(player, audio.pos(), LISTEN_DISTANCE)) {
                PacketDistributor.sendToPlayer(player, audio);
            }
        }
    }

    private static boolean near(ServerPlayer player, BlockPos pos, double distance) {
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= distance * distance;
    }

    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 10 != 0 || SESSIONS.isEmpty()) return;
        for (Map.Entry<GlobalPos, Session> entry : new ArrayList<>(SESSIONS.entrySet())) {
            GlobalPos machine = entry.getKey();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getValue().user);
            ServerLevel level = server.getLevel(machine.dimension());
            if (player == null || !player.isAlive() || player.level() != level
                    || !near(player, machine.pos(), PLAY_DISTANCE)
                    || !(level.getBlockState(machine.pos()).getBlock() instanceof ArcadeBlock)) {
                free(server, machine);
            } else {
                updateViewers(server, machine, entry.getValue());
            }
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        LISTENING.remove(player.getUUID());
        List<GlobalPos> mine = SESSIONS.entrySet().stream()
                .filter(e -> e.getValue().user.equals(player.getUUID())).map(Map.Entry::getKey).toList();
        mine.forEach(machine -> free(player.server, machine));
    }

    /** Antes de guardar el mundo: que no queden muebles encendidos. */
    public static void onStopping(ServerStoppingEvent event) {
        new ArrayList<>(SESSIONS.keySet()).forEach(machine -> free(event.getServer(), machine));
    }

    public static void onStopped(ServerStoppedEvent event) {
        SESSIONS.clear();
        LISTENING.clear();
    }
}
