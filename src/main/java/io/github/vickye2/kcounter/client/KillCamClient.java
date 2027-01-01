package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.client.screens.KillCamScreen;
import io.github.vickye2.kcounter.damage.DamageTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;

public class KillCamClient {

    /**
     * Start the kill cam: open the screen and hand it the target and profile.
     * Call from the client thread (your packet handler already enqueues work).
     */
    public static void startKillCam(Entity target, int durationTicks, DamageTracker.PlayerDamageProfile profile) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new KillCamScreen(target, durationTicks, profile));
    }

    /**
     * Helper to stop kill cam externally if needed.
     */
    public static void stopKillCam() {
        Minecraft mc = Minecraft.getInstance();

        Screen s = mc.screen;
        if (s instanceof KillCamScreen) {
            ((KillCamScreen) s).closeKillCam();
        }
    }
}
