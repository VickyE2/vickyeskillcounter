package io.github.vickye2.kcounter.capabilitator;


import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.teams.LevelTeamCapability;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class CapabilityRegistrar {

    private static final Logger LOGGER = LogManager.getLogger();

    @SubscribeEvent
    public static void registerCaps(RegisterCapabilitiesEvent event) {
        LOGGER.debug("Registering capabilities");
        event.register(LevelTeamCapability.class);
        event.register(KillCounterStorage.class);
    }
}
