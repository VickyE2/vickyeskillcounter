package io.github.vickye2.kcounter.teams;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.teams.LevelTeamCapability;
import io.github.vickye2.kcounter.teams.LevelTeamCapabilityImpl;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import net.minecraftforge.forgespi.language.IConfigurable;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.locating.IModFile;
import net.minecraftforge.resource.PathPackResources;
import net.minecraftforge.resource.ResourcePackLoader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static io.github.vickye2.kcounter.teams.Team.teamVersion;
import static net.minecraft.core.RegistryAccess.LOGGER;

@Mod.EventBusSubscriber(modid = io.github.vickye2.kcounter.KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TeamCapabilityRegistration {
    private static final LevelTeamCapabilityImpl backend = new LevelTeamCapabilityImpl();
    public static final Capability<LevelTeamCapability> TEAM_CAP = CapabilityManager.get(new CapabilityToken<>(){});
    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(io.github.vickye2.kcounter.KillCounter.MODID, "level_team");



    @SubscribeEvent
    public static void attachCapability(AttachCapabilitiesEvent<Level> event) {
        Level level = event.getObject();
        if (level.isClientSide()) return;
        LOGGER.debug("Attaching capabilities");

        event.addCapability(ID, new ICapabilitySerializable<CompoundTag>() {
            private final LazyOptional<LevelTeamCapability> opt =
                    LazyOptional.of(() -> backend);

            @Override
            public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, Direction side) {
                return TEAM_CAP.orEmpty(cap, opt);
            }

            @Override
            public CompoundTag serializeNBT() {
                backend.doSanity();
                return backend.serializeNBT();
            }

            @Override
            public void deserializeNBT(CompoundTag nbt) {
                backend.deserializeNBT(nbt);
                backend.doSanity();
            }
        });
    }
}