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

    private static final Map<UUID, KillCamState> PLAYER_STATES = new ConcurrentHashMap<>();

    private KillCamServer() {}

    /** Called when a player dies — blocks respawn */
    public static void startKillCam(ServerPlayer player) {
        PLAYER_STATES.put(player.getUUID(), KillCamState.CAM_ACTIVE);
    }

    /** True if this player is currently killcam-locked */
    public static boolean isRespawnBlocked(UUID id) {
        var playerState = PLAYER_STATES.getOrDefault(id, KillCamState.ALIVE);
        return playerState == KillCamState.ELIMINATED ||
                playerState == KillCamState.CAM_ACTIVE;
    }

    /** Called by client packet when killcam ends */
    public static void allowRespawn(UUID id) {
        PLAYER_STATES.put(id, KillCamState.RESPAWN_READY);
    }

    /** Debug & cleanup helper (optional) */
    public static void initiatePlayer(UUID id) {
        PLAYER_STATES.put(id, KillCamState.ALIVE);
    }

    /** Debug & cleanup helper (optional) */
    public static void clearPlayer(UUID id) {
        PLAYER_STATES.remove(id);
    }

    public enum KillCamState {
        ALIVE,
        ELIMINATED,
        CAM_ACTIVE,
        RESPAWN_READY
    }
}
