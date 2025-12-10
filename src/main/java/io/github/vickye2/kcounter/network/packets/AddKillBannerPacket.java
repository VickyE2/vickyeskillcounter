package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public record AddKillBannerPacket(UUID victimId, UUID killerId, ItemStack weaponUsed, List<UUID> assists,
                                  boolean victimIsMob, boolean killerIsMob, String mobName) {
    public static void encode(AddKillBannerPacket pkt, FriendlyByteBuf buf) {
        buf.writeUUID(pkt.victimId);
        buf.writeUUID(pkt.killerId);
        buf.writeItem(pkt.weaponUsed);
        buf.writeInt(pkt.assists.size());
        pkt.assists.forEach(buf::writeUUID);
        buf.writeBoolean(pkt.victimIsMob);
        buf.writeBoolean(pkt.killerIsMob);
        buf.writeUtf(pkt.mobName);
    }

    // decoder
    public static AddKillBannerPacket decode(FriendlyByteBuf buf) {
        UUID vId = buf.readUUID();
        UUID kId = buf.readUUID();
        ItemStack w = buf.readItem();
        int s = buf.readInt();
        List<UUID> a = new ArrayList<>();
        for (int i = 0; i < s; i++) {
            a.add(buf.readUUID());
        }
        boolean vM = buf.readBoolean();
        boolean kM = buf.readBoolean();
        String mN = buf.readUtf();
        return new AddKillBannerPacket(vId, kId, w, a, vM, kM, mN);
    }

    // handler (runs on network thread)
    public static void handle(AddKillBannerPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        ctxSupplier.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ClientStatsCache.addKillBanner(pkt)));
        ctxSupplier.get().setPacketHandled(true);
    }

    @Override
    public String toString() {
        return String.format("""
                victimUUID: %s
                killerUUID: %s
                weaponUsed: %s
                assists: %s
                victimIsMob: %s
                killerIsMob: %s
                """, victimId, killerId, weaponUsed,
                String.join(", ", assists.stream().map(Objects::toString).toList()),
                victimIsMob, killerIsMob);
    }
}
