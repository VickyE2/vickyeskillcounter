package io.github.vickye2.kcounter.teams;

import io.github.vickye2.kcounter.client.ClientStatsCache;
import io.github.vickye2.kcounter.utils.ExclusiveEnumSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.LazyOptional;
import org.antlr.v4.runtime.misc.Pair;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;

import static io.github.vickye2.kcounter.KillCounter.MODID;
import static net.minecraft.core.RegistryAccess.LOGGER;

public final class Team {
    public static final int teamVersion = 2;
    private final UUID id;
    private String name;
    private int colorARGB;
    private TeamCommands.AvaIco icon;
    private boolean friendlyFire;
    private final Set<UUID> members = new ConcurrentSkipListSet<>();
    private final Set<UUID> invitedMembers = new ConcurrentSkipListSet<>();
    private final Map<UUID, TeamRole> memberRoles = new ConcurrentHashMap<>();
    private final ExclusiveEnumSet<Overrides> teamOverrides = new ExclusiveEnumSet<Overrides>(
            Overrides.class,
            List.of()
    );

    public Team(UUID id, UUID creatorId, String name, int colorARGB, TeamCommands.AvaIco icon, boolean friendlyFire) {
        this(id, name, colorARGB, icon, friendlyFire);
        addLeader(creatorId);
    }

    public Team(UUID id, String name, int colorARGB, TeamCommands.AvaIco icon, boolean friendlyFire) {
        this.id = id;
        this.name = name;
        this.colorARGB = colorARGB;
        this.icon = icon;
        this.friendlyFire = friendlyFire;
    }

    public boolean canInvite(UUID playerId) { return getRole(playerId).canInvite() || teamOverrides.contains(Overrides.MEMBERS_CAN_INVITE); }
    public boolean canKick(UUID playerId) {
        var role = getRole(playerId);
        if (role == TeamRole.OFFICER && teamOverrides.contains(Overrides.OFFICERS_CANNOT_KICK)) {
            return false;
        }
        return role.canKick();
    }
    public boolean canManageSettings(UUID playerId) {
        var role = getRole(playerId);
        if (role == TeamRole.OFFICER && teamOverrides.contains(Overrides.OFFICER_CAN_MANAGE_SETTINGS)) {
            return true;
        }
        return role.canManageSettings();
    }
    public boolean canDisbandTeam(UUID playerId) { return getRole(playerId).canDisbandTeam(); }
    public boolean canSeePlayerJoin(UUID playerId) { return getRole(playerId).canSeePlayerJoin() || teamOverrides.contains(Overrides.MEMBER_CAN_SEE_INVITEES); }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getColorARGB() { return colorARGB; }
    public void setColorARGB(int colorARGB) { this.colorARGB = colorARGB; }
    public ResourceLocation getIcon() { return ResourceLocation.fromNamespaceAndPath(MODID, icon.res); }
    public TeamCommands.AvaIco getAvaIcon() { return icon; }
    public void setIcon(TeamCommands.AvaIco icon) { this.icon = icon; }
    public boolean isFriendlyFire() { return friendlyFire; }
    public void setFriendlyFire(boolean ff) { this.friendlyFire = ff; }

    public Set<UUID> getMembers() { return members; }
    public Set<UUID> getInvitedMembers() { return invitedMembers; }
    public boolean hasMember(UUID playerId) { return members.contains(playerId); }
    public boolean hasMember(Entity entity) {
        return entity instanceof Player player
                && hasMember(player.getUUID());
    }

    /**
     * Resolves a runtime entity ID in the specified level
     * and checks whether that entity belongs to this team.
     */
    public boolean hasMember(Level level, int entityId) {
        if (level == null) return false;

        Entity entity = level.getEntity(entityId);
        return entity != null && hasMember(entity);
    }
    public void addMember(UUID playerId) {
        members.add(playerId);
        memberRoles.putIfAbsent(playerId, TeamRole.MEMBER);
    }
    private void addLeader(UUID playerId) {
        members.add(playerId);
        memberRoles.putIfAbsent(playerId, TeamRole.LEADER);
    }
    public void removeMember(UUID playerId) {
        members.remove(playerId);
        memberRoles.remove(playerId);
    }
    public UUID getLeader() {
        return memberRoles.entrySet().stream()
                .filter(e -> e.getValue() == TeamRole.LEADER)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    public boolean hasInvitedMember(UUID playerId) { return invitedMembers.contains(playerId); }
    public void addInvitedMember(UUID playerId) { invitedMembers.add(playerId); }
    public void removeInvitedMember(UUID playerId) { invitedMembers.remove(playerId); }

    public TeamRole getRole(UUID playerId) {return memberRoles.getOrDefault(playerId, TeamRole.MEMBER);}
    public Pair<String, Boolean> setRole(UUID playerId, TeamRole role) {
        if (role == TeamRole.LEADER && getLeader() != null) {
            return new Pair<>("There can only be one leader per team", false);
        }
        else if (members.contains(playerId)) {
            memberRoles.put(playerId, role);
            return new Pair<>("Changed role successfully", true);
        }
        return new Pair<>("That player isn't in this team", false);
    }

    public Set<Overrides> getOverrides() { return teamOverrides.getValues(); }
    public boolean hasOverride(Overrides o) { return teamOverrides.contains(o); }
    public boolean addOverride(Overrides o) { return teamOverrides.add(o); }
    public boolean removeOverride(Overrides o) { return teamOverrides.remove(o); }

    // NBT serialization
    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putDouble("teamVersion", teamVersion);
        t.putString("id", id.toString());
        t.putString("name", name);
        t.putInt("color", colorARGB);
        t.putString("icon", icon.name());
        t.putBoolean("friendlyFire", friendlyFire);
        {
            ListTag memberList = new ListTag();
            for (UUID m : members) memberList.add(StringTag.valueOf(m.toString()));
            t.put("members", memberList);
        }
        {
            ListTag invitedMemberList = new ListTag();
            for (UUID m : invitedMembers) invitedMemberList.add(StringTag.valueOf(m.toString()));
            t.put("invitedMembers", invitedMemberList);
        }
        {
            ListTag overrides = new ListTag();
            for (Overrides m : teamOverrides.getValues()) overrides.add(StringTag.valueOf(m.name()));
            t.put("teamOverrides", overrides);
        }
        {
            CompoundTag teamRoles = new CompoundTag();
            for (var m : memberRoles.entrySet())
                teamRoles.put(m.getKey().toString(), StringTag.valueOf(m.getValue().name()));
            t.put("teamRoles", teamRoles);
        }
        return t;
    }

    public static Team fromNbt(CompoundTag t) {
        int nbtVersion = t.contains("teamVersion") ? t.getInt("teamVersion") : 1;
        if (nbtVersion > teamVersion) {
            LOGGER.warn("The mod nbt compatibility isn't forward compatible. consider changing your version back to the perviousversion");
        }
        UUID id = UUID.fromString(t.getString("id"));
        String name = t.getString("name");
        int color = t.getInt("color");
        TeamCommands.AvaIco icon = t.contains("icon") ? TeamCommands.AvaIco.valueOf(t.getString("icon")) : null;
        boolean ff = t.getBoolean("friendlyFire");
        Team team = new Team(id, name, color, icon, ff);
        if (t.contains("members")) {
            ListTag memberList = t.getList("members", 8);
            for (int i = 0; i < memberList.size(); i++) {
                team.members.add(UUID.fromString(memberList.getString(i)));
            }
        }
        if (t.contains("invitedMembers")) {
            ListTag memberList = t.getList("invitedMembers", 8);
            for (int i = 0; i < memberList.size(); i++) {
                team.invitedMembers.add(UUID.fromString(memberList.getString(i)));
            }
        }
        if (t.contains("teamOverrides")) {
            ListTag overrides = t.getList("teamOverrides", 8);
            for (int i = 0; i < overrides.size(); i++) {
                team.teamOverrides.add(Overrides.valueOf(overrides.getString(i)));
            }
        }
        if (t.contains("teamRoles")) {
            CompoundTag teamRoles = t.getCompound("teamRoles");
            team.members.forEach(uuid -> {
                TeamRole role;
                try {
                    role = TeamRole.valueOf(teamRoles.getString(uuid.toString()));
                }
                catch (Exception e) {
                    role = TeamRole.MEMBER;
                }
                team.memberRoles.put(uuid, role);
            });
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
            LOGGER.error("Level doesn't have team capability...");
        }
        return Optional.empty();
    }

    public enum Overrides {
        MEMBERS_CAN_INVITE, MEMBER_CAN_SEE_INVITEES, OFFICER_CAN_MANAGE_SETTINGS, OFFICERS_CANNOT_KICK
    }

    public enum TeamRole {
        LEADER('\uA000', true, true, true, true, true),
        OFFICER('\uA001', true, true, false, false, true),
        MEMBER('\uA002', false, false, false, false, false);

        private final Character icon;
        private final boolean canInvite;
        private final boolean canKick;
        private final boolean canManageSettings;
        private final boolean canDisbandTeam;
        private final boolean canSeePlayerJoin;

        TeamRole(Character icon, boolean canInvite, boolean canKick, boolean canManageSettings, boolean canDisbandTeam, boolean canSeePlayerJoin) {
            this.icon = icon;
            this.canInvite = canInvite;
            this.canKick = canKick;
            this.canManageSettings = canManageSettings;
            this.canDisbandTeam = canDisbandTeam;
            this.canSeePlayerJoin = canSeePlayerJoin;
        }

        public Character getIcon() {
            return icon;
        }
        public boolean canInvite() { return canInvite; }
        public boolean canKick() { return canKick; }
        public boolean canManageSettings() { return canManageSettings; }
        public boolean canDisbandTeam() { return canDisbandTeam; }
        public boolean canSeePlayerJoin() { return canSeePlayerJoin; }
    }
}