package io.github.vickye2.kcounter.handler;

import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps track of players who are currently in a killcam state and
 * should not be allowed to respawn until the client says so.
 */
public final class KillCamServer {

    private static final Map<UUID, Boolean> BLOCKED = new ConcurrentHashMap<>();

    private KillCamServer() {}

    /** Called when a player dies — blocks respawn */
    public static void blockRespawn(ServerPlayer player) {
        BLOCKED.put(player.getUUID(), Boolean.TRUE);
    }

    /** True if this player is currently killcam-locked */
    public static boolean isRespawnBlocked(UUID id) {
        return BLOCKED.getOrDefault(id, false);
    }

    /** Called by client packet when killcam ends */
    public static void allowRespawn(UUID id) {
        BLOCKED.remove(id);
    }

    /** Debug & cleanup helper (optional) */
    public static void clearPlayer(UUID id) {
        BLOCKED.remove(id);
    }
}
