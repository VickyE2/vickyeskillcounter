package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.function.Supplier;

public record KillCamRespawnAllowedPacket() {

    private static final Logger LOGGER = LogManager.getLogger();
    public static void encode(KillCamRespawnAllowedPacket pkt, FriendlyByteBuf buf) { }

    public static KillCamRespawnAllowedPacket decode(FriendlyByteBuf buf) {
        return new KillCamRespawnAllowedPacket();
    }

    public static void handle(
            KillCamRespawnAllowedPacket msg,
            Supplier<NetworkEvent.Context> ctx
    ) {
        ctx.get().enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();

            if (mc.player == null) {
                return;
            }

            LOGGER.debug("[KillCam] Requesting vanilla respawn");

            mc.screen = null;
            mc.player.respawn();
        });

        ctx.get().setPacketHandled(true);
    }
}
