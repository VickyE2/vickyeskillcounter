package io.github.vickye2.kcounter.network;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.network.packets.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public class PacketHandler {
    private static final String PROTOCOL_VERSION = "1.0";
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
    }

    private static void log(String msg) {
        System.out.println("[StarterKits::PacketHandler] " + msg);
    }
}