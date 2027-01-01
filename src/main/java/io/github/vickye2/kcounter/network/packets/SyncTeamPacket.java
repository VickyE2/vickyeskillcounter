package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import io.github.vickye2.kcounter.teams.Team;
import io.github.vickye2.kcounter.teams.TeamCommands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.*;
import java.util.function.Supplier;

public record SyncTeamPacket(List<Team> teams) {
    public static void encode(SyncTeamPacket pkt, FriendlyByteBuf buf) {
        buf.writeInt(Math.min(pkt.teams.size(), 256));
        for (var i = 0; i < 256; i++) {
            if (i > pkt.teams().size() - 1) break;

            var t = pkt.teams.get(i);

            buf.writeUUID(t.getId());
            buf.writeUtf(t.getName());
            buf.writeInt(t.getColorARGB());
            buf.writeEnum(t.getAvaIcon());
            buf.writeBoolean(t.isFriendlyFire());
            buf.writeInt(t.getMembers().size());
            t.getMembers().forEach(buf::writeUUID);
        }
    }

    // decoder
    public static SyncTeamPacket decode(FriendlyByteBuf buf) {
        var bigSize = buf.readInt();
        var lister = new ArrayList<Team>();

        for (int i = 0; i < bigSize; i++) {
            var id = buf.readUUID();
            var name = buf.readUtf();
            var colorARGB = buf.readInt();
            var icon = buf.readEnum(TeamCommands.AvaIco.class);
            var ff = buf.readBoolean();

            var team = new Team(id, name, colorARGB, icon, ff);

            var size = buf.readInt();
            for (int j = 0; j < size; j++) {
                team.addMember(buf.readUUID());
            }
            lister.add(team);
        }

        return new SyncTeamPacket(lister);
    }

    // handler (runs on network thread)
    public static void handle(SyncTeamPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        ctxSupplier.get().enqueueWork(() -> ClientStatsCache.updateTeams(pkt.teams));
        ctxSupplier.get().setPacketHandled(true);
    }
}
