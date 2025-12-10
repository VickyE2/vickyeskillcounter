package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.client.ClientConfigCache;
import io.github.vickye2.kcounter.client.ClientStatsCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

import static io.github.vickye2.kcounter.KillCounterConfig.waitForUserIntervention;

public record SyncConfigsPacket(boolean waitForUserIntervention, boolean dimBeforeSwitchingCamera, int dimTimeTicks, KillCounterConfig.ServerConfig.KillCamSpectateLineUp spectateLineUpOnKillCam) {
    public static void encode(SyncConfigsPacket pkt, FriendlyByteBuf buf) {
        buf.writeBoolean(pkt.waitForUserIntervention);
        buf.writeBoolean(pkt.dimBeforeSwitchingCamera);
        buf.writeInt(pkt.dimTimeTicks);
        buf.writeEnum(pkt.spectateLineUpOnKillCam);
    }

    // decoder
    public static SyncConfigsPacket decode(FriendlyByteBuf buf) {
        return new SyncConfigsPacket(
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readInt(),
                buf.readEnum(KillCounterConfig.ServerConfig.KillCamSpectateLineUp.class)
        );
    }

    // handler (runs on network thread)
    public static void handle(SyncConfigsPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        ctxSupplier.get().enqueueWork(() -> ClientConfigCache.
                update(pkt));
        ctxSupplier.get().setPacketHandled(true);
    }
}
