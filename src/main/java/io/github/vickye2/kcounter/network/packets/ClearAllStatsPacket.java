package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

public record ClearAllStatsPacket() {
    public static void encode(ClearAllStatsPacket pkt, FriendlyByteBuf buf) { }

    // decoder
    public static ClearAllStatsPacket decode(FriendlyByteBuf buf) {
        return new ClearAllStatsPacket();
    }

    // handler (runs on network thread)
    public static void handle(ClearAllStatsPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        ctxSupplier.get().enqueueWork(ClientStatsCache::clearAll);
        ctxSupplier.get().setPacketHandled(true);
    }
}
