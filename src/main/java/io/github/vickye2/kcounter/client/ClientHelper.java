package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.network.packets.KillCamPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.UUID;

public class ClientHelper {
    private static final Logger LOGGER = LogManager.getLogger();

    public static boolean checkIfLocal(UUID uuid) {
        LocalPlayer client = Minecraft.getInstance().player;
        if (client == null) return false;
        return client.getUUID().equals(uuid);
    }

    public static void handleKillCamPacket(KillCamPacket msg) {
        LOGGER.debug("HANDLING [KillCamPacket]");
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) return;

        Entity killer = msg.killerId() == -555 ?
                level.getPlayerByUUID(msg.owner()) :
                level.getEntity(msg.killerId());

        KillCamClient.startKillCam(killer, msg.duration(), msg.info());
    }

    public static void performKCRAP() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null) {
            return;
        }

        LOGGER.debug("[KillCam] Requesting vanilla respawn");

        mc.screen = null;
        mc.player.respawn();
    }
}
