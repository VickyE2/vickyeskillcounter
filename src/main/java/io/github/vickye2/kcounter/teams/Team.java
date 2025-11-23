package io.github.vickye2.kcounter.teams;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.LazyOptional;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static net.minecraft.core.RegistryAccess.LOGGER;

public final class Team {
    private final UUID id;
    private String name;
    private int colorARGB; // 0xAARRGGBB
    private ResourceLocation icon; // can be null
    private boolean friendlyFire;
    private final Set<UUID> members = new HashSet<>();

    public Team(UUID id, String name, int colorARGB, ResourceLocation icon, boolean friendlyFire) {
        this.id = id;
        this.name = name;
        this.colorARGB = colorARGB;
        this.icon = icon;
        this.friendlyFire = friendlyFire;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getColorARGB() { return colorARGB; }
    public void setColorARGB(int colorARGB) { this.colorARGB = colorARGB; }
    public ResourceLocation getIcon() { return icon; }
    public void setIcon(ResourceLocation icon) { this.icon = icon; }
    public boolean isFriendlyFire() { return friendlyFire; }
    public void setFriendlyFire(boolean ff) { this.friendlyFire = ff; }

    public Set<UUID> getMembers() { return members; }
    public boolean hasMember(UUID playerId) { return members.contains(playerId); }
    public void addMember(UUID playerId) { members.add(playerId); }
    public void removeMember(UUID playerId) { members.remove(playerId); }

    // NBT serialization
    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putString("id", id.toString());
        t.putString("name", name);
        t.putInt("color", colorARGB);
        if (icon != null) t.putString("icon", icon.toString());
        t.putBoolean("friendlyFire", friendlyFire);
        // members array
        ListTag memberList = new ListTag();
        for (UUID m : members) memberList.add(StringTag.valueOf(m.toString()));
        t.put("members", memberList);
        return t;
    }

    public static Team fromNbt(CompoundTag t) {
        UUID id = UUID.fromString(t.getString("id"));
        String name = t.getString("name");
        int color = t.getInt("color");
        ResourceLocation icon = t.contains("icon") ? new ResourceLocation(t.getString("icon")) : null;
        boolean ff = t.getBoolean("friendlyFire");
        Team team = new Team(id, name, color, icon, ff);
        if (t.contains("members")) {
            ListTag memberList = t.getList("members", 8);
            for (int i = 0; i < memberList.size(); i++) {
                team.members.add(UUID.fromString(memberList.getString(i)));
            }
        }
        return team;
    }

    public static Optional<Team> getTeam(Player player) {
        if (!(player instanceof ServerPlayer)) {
            return ClientStatsCache.getTeam(player.getUUID());
        }
        if (player.level().getCapability(TeamCapabilityRegistration.TEAM_CAP).isPresent()) {
            LazyOptional<LevelTeamCapability> cap = player.level().getCapability(TeamCapabilityRegistration.TEAM_CAP);
            return cap.orElseThrow(IllegalStateException::new).getTeam(player.getUUID());
        }
        else {
            LOGGER.error("Level dosent have team capability...");
        }
        return Optional.empty();
    }
}

