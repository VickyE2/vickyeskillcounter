package io.github.vickye2.kcounter.network;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.network.packets.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Optional;

public class PacketHandler {
    private static final String PROTOCOL_VERSION = "3.0";
    private static final Logger LOGGER = LogManager.getLogger();
    public static final SimpleChannel INSTANCE = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    public static void register() {
        log("Registering SyncStatsPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, SyncStatsPacket.class,
                SyncStatsPacket::encode, SyncStatsPacket::decode, SyncStatsPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        log("Registering SyncTeamPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, SyncTeamPacket.class,
                SyncTeamPacket::encode, SyncTeamPacket::decode, SyncTeamPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        log("Registering ClearAllStatsPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, ClearAllStatsPacket.class,
                ClearAllStatsPacket::encode, ClearAllStatsPacket::decode, ClearAllStatsPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        log("Registering KillCamRespawnAllowedPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, KillCamRespawnAllowedPacket.class,
                KillCamRespawnAllowedPacket::encode, KillCamRespawnAllowedPacket::decode, KillCamRespawnAllowedPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        log("Registering KillCamPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, KillCamPacket.class,
                KillCamPacket::encode, KillCamPacket::decode, KillCamPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        log("Registering KillCamFinishedPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, KillCamFinishedPacket.class,
                KillCamFinishedPacket::encode, KillCamFinishedPacket::decode, KillCamFinishedPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        log("Registering SyncConfigsPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, SyncConfigsPacket.class,
                SyncConfigsPacket::encode, SyncConfigsPacket::decode, SyncConfigsPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        log("Registering AddKillBannerPacket at ID " + packetId);
        INSTANCE.registerMessage(
                packetId++, AddKillBannerPacket.class,
                AddKillBannerPacket::encode, AddKillBannerPacket::decode, AddKillBannerPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    private static void log(String msg) {
        LOGGER.debug("[StarterKits::PacketHandler] {}", msg);
    }
}