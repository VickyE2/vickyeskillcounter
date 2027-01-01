package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.data.Entities;
import io.github.vickye2.kcounter.player.HitboxDebugRenderer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public class KillCounterClient {
    public static void init(FMLClientSetupEvent event) {
        event.enqueueWork(() -> EntityRenderers.register(Entities.HITBOX.get(), HitboxDebugRenderer::new));
    }
}
