package io.github.vickye2.kcounter.teams;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.teams.LevelTeamCapability;
import io.github.vickye2.kcounter.teams.LevelTeamCapabilityImpl;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.annotation.Nonnull;
import java.util.concurrent.atomic.AtomicReference;

import static net.minecraft.core.RegistryAccess.LOGGER;

@Mod.EventBusSubscriber(modid = io.github.vickye2.kcounter.KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TeamCapabilityRegistration {
    private static final LevelTeamCapabilityImpl backend = new LevelTeamCapabilityImpl();
    public static final Capability<LevelTeamCapability> TEAM_CAP = CapabilityManager.get(new CapabilityToken<>(){});
    private static final ResourceLocation ID = new ResourceLocation(io.github.vickye2.kcounter.KillCounter.MODID, "level_team");

    @SubscribeEvent
    public static void attachCapability(AttachCapabilitiesEvent<ServerLevel> event) {
        Level level = event.getObject();
        if (level.isClientSide()) return;
        LOGGER.info("Attaching capabilities");

        event.addCapability(ID, new ICapabilitySerializable<CompoundTag>() {
            private final LazyOptional<LevelTeamCapability> opt =
                    LazyOptional.of(() -> backend);

            @Override
            public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, Direction side) {
                return TEAM_CAP.orEmpty(cap, opt);
            }

            @Override
            public CompoundTag serializeNBT() {
                return backend.serializeNBT();
            }

            @Override
            public void deserializeNBT(CompoundTag nbt) {
                backend.deserializeNBT(nbt);
            }
        });
    }
}