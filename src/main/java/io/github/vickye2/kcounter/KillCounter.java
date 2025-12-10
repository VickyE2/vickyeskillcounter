package io.github.vickye2.kcounter;

import com.mojang.logging.LogUtils;
import io.github.vickye2.kcounter.data.Entities;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.player.HitboxDebugRenderer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(KillCounter.MODID)
public class KillCounter {
    public static final String MODID = "vickyeskillcounter";
    private static final Logger LOGGER = LogUtils.getLogger();

    public KillCounter() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::clientSetup);

        MinecraftForge.EVENT_BUS.register(this);
        Entities.ENTITY_TYPES.register(modEventBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, KillCounterConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, KillCounterConfig.CLIENT_SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(PacketHandler::register);
    }

    public void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> EntityRenderers.register(Entities.HITBOX.get(), HitboxDebugRenderer::new));
    }
}
