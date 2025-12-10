package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.network.packets.SyncConfigsPacket;

public class ClientConfigCache {
    public static boolean waitForUserIntervention;
    public static KillCounterConfig.ServerConfig.KillCamSpectateLineUp spectateLineUpOnKillCam;
    public static Boolean dimBeforeSwitchingCamera;
    public static Integer dimTimeTicks;

    public static void update(SyncConfigsPacket pkt) {
        waitForUserIntervention = pkt.waitForUserIntervention();
        spectateLineUpOnKillCam = pkt.spectateLineUpOnKillCam();
        dimBeforeSwitchingCamera = pkt.dimBeforeSwitchingCamera();
        dimTimeTicks = pkt.dimTimeTicks();
    }
}
