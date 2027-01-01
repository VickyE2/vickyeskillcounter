package io.github.vickye2.kcounter.handler;

import io.github.vickye2.kcounter.capabilitator.KillCounterProvider;
import io.github.vickye2.kcounter.capabilitator.KillCounterStorage;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.SyncStatsPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static io.github.vickye2.kcounter.handler.EventHandlers.getStorageFor;

public class SyncUtils {
    // simple rate-limiting: lastSentTick per player
    private static final Map<UUID, Long> lastSentTick = new ConcurrentHashMap<>();
    private static final int MIN_TICKS_BETWEEN_UPDATES = 5; // tweak as needed

    // send current player's stats to all connected clients
    public static void syncPlayerStatsToAll(ServerPlayer player) {
        if (player == null) return;
        SyncStatsPacket pkt = makePacketFromCapability(player);

        // broadcast to everyone
        // PSEUDO: adapt to your SimpleChannel API. Options:
        // PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), pkt);
        // or iterate server player list and send per-player
        ServerLifecycleHooks.getCurrentServer()
                .getPlayerList()
                .getPlayers()
                .forEach(p -> PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> (ServerPlayer)p), pkt));
    }

    // send to one specific player (server -> that client)
    public static void syncPlayerStatsToPlayer(ServerPlayer target, ServerPlayer subject) {
        if (target == null || subject == null) return;
        SyncStatsPacket pkt = makePacketFromCapability(subject);
        PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> target), pkt);
    }

    // convenience: send subject's stats to all but optionally exclude target
    public static void syncPlayerStatsToAllExcept(ServerPlayer subject, ServerPlayer exclude) {
        SyncStatsPacket pkt = makePacketFromCapability(subject);
        for (ServerPlayer p : ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayers()) {
            if (exclude != null && p.getUUID().equals(exclude.getUUID())) continue;
            PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> p), pkt);
        }
    }

    // make a packet from a player's capability (pull kills/deaths/assists)
    private static SyncStatsPacket makePacketFromCapability(ServerPlayer player) {
        var cap = player.getCapability(KillCounterProvider.KDAT_CAPABILITY).orElse(new KillCounterStorage());
        int k = cap != null ? cap.getKills() : 0;
        int d = cap != null ? cap.getDeaths() : 0;
        int a = cap != null ? cap.getAssists() : 0;
        return new SyncStatsPacket(player.getUUID(), k, d, a);
    }

    // called when a player's stats change: rate-limit & broadcast
    public static void onStatsChanged(ServerPlayer player) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            long tick = server.getTickCount();
            UUID id = player.getUUID();
            Long last = lastSentTick.get(id);
            if (last != null && tick - last < MIN_TICKS_BETWEEN_UPDATES) {
                // skip to avoid spamming packets; optionally schedule a delayed send
                return;
            }
            lastSentTick.put(id, tick);
            syncPlayerStatsToAll(player);
            // optionally sync to that player individually too (for HUD)
            syncPlayerStatsToPlayer(player, player);
        }
    }

    // sync all online players to a newly-joined client (on login)
    public static void syncAllToPlayer(ServerPlayer joining) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> joining), makePacketFromCapability(p));
            }
        }
    }

    /*
    public static void broadcastLeaderboard(int topN) {
        List<StatEntry> entries = ServerLifecycleHooks.getCurrentServer()
                .getPlayerList()
                .getPlayers()
                .stream()
                .map(p -> new StatEntry(p.getUUID(), p.getName().getString(), getStorageFor(p).getKills()))
                .sorted((a,b) -> Integer.compare(b.kills, a.kills))
                .limit(topN)
                .toList();

        // send a broadcast chat message or a custom packet to show leaderboard UI
        var msg = Component.literal(formatLeaderboard(entries));
        ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastSystemMessage(msg, false);
    }*/

    public record StatEntry(UUID id, String name, int kills) {}
}
