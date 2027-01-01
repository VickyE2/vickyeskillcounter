package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.handler.KillCamServer;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.player.HitboxManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.UUID;
import java.util.function.Supplier;

public record KillCamFinishedPacket() {

    private static final Logger LOGGER = LogManager.getLogger();
    public static void encode(KillCamFinishedPacket pkt, FriendlyByteBuf buf) { }

    // decoder
    public static KillCamFinishedPacket decode(FriendlyByteBuf buf) {
        return new KillCamFinishedPacket();
    }

    public static void handle(
            KillCamFinishedPacket msg,
            Supplier<NetworkEvent.Context> ctx
    ) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();

            if (player == null) {
                return;
            }

            UUID uuid = player.getUUID();

            if (!KillCamServer.isRespawnBlocked(uuid)) {
                return;
            }

            LOGGER.debug("[KillCam] Allowing vanilla respawn for {}", uuid);

            KillCamServer.allowRespawn(uuid);

            // Tell the client that it can now request vanilla respawn.
            PacketHandler.INSTANCE.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new KillCamRespawnAllowedPacket()
            );
        });

        ctx.get().setPacketHandled(true);
    }
}
