package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.handler.KillCamServer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record KillCamFinishedPacket() {

    public static void encode(KillCamFinishedPacket pkt, FriendlyByteBuf buf) { }

    // decoder
    public static KillCamFinishedPacket decode(FriendlyByteBuf buf) {
        return new KillCamFinishedPacket();
    }

    public static void handle(KillCamFinishedPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            System.out.println("HANDLING [KillCamFinishedPacket]");
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                KillCamServer.allowRespawn(player.getUUID());
                player.server.getPlayerList().respawn(player, false);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
