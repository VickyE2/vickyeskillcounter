package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public record SyncStatsPacket(UUID playerId, int kills, int deaths, int assists) {
    public static void encode(SyncStatsPacket pkt, FriendlyByteBuf buf) {
        buf.writeUUID(pkt.playerId);
        buf.writeInt(pkt.kills);
        buf.writeInt(pkt.deaths);
        buf.writeInt(pkt.assists);
    }

    // decoder
    public static SyncStatsPacket decode(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        int k = buf.readInt();
        int d = buf.readInt();
        int a = buf.readInt();
        return new SyncStatsPacket(id, k, d, a);
    }

    // handler (runs on network thread)
    public static void handle(SyncStatsPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        ctxSupplier.get().enqueueWork(() -> ClientStatsCache.
                update(pkt.playerId, pkt.kills, pkt.deaths, pkt.assists));
        ctxSupplier.get().setPacketHandled(true);
    }
}
