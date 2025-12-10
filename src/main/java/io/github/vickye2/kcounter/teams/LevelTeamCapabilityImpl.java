package io.github.vickye2.kcounter.teams;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class LevelTeamCapabilityImpl implements LevelTeamCapability, INBTSerializable<CompoundTag> {
    private final List<Team> teams = new CopyOnWriteArrayList<>();

    @Override
    public Optional<Team> getTeam(UUID teamId) {
        return teams.stream().filter(t -> t.getId().equals(teamId)).findFirst();
    }

    @Override
    public Optional<Team> findTeamByName(String name) {
        return teams.stream().filter(t -> t.getName().equalsIgnoreCase(name)).findFirst();
    }

    @Override
    public Optional<Team> getTeamForPlayer(UUID playerId) {
        return teams.stream().filter(t -> t.hasMember(playerId)).findFirst();
    }

    @Override
    public Team createTeam(String name, UUID creator, int colorARGB, TeamCommands.AvaIco icon, boolean friendlyFire) {
        UUID id = UUID.randomUUID();
        Team t = new Team(id, creator, name, colorARGB, icon, friendlyFire);
        teams.add(t);
        return t;
    }

    @Override
    public boolean deleteTeam(UUID teamId) {
        return teams.removeIf(t -> t.getId().equals(teamId));
    }

    @Override
    public boolean addPlayerToTeam(UUID teamId, UUID playerId) {
        Optional<Team> opt = getTeam(teamId);
        if (opt.isEmpty()) return false;
        Team t = opt.get();
        t.addMember(playerId);
        return true;
    }

    @Override
    public boolean removePlayerFromTeam(UUID teamId, UUID playerId) {
        Optional<Team> opt = getTeam(teamId);
        if (opt.isEmpty()) return false;
        Team t = opt.get();
        t.removeMember(playerId);
        if (t.getMembers().isEmpty()) {
            deleteTeam(teamId);
        }
        return true;
    }

    @Override
    public boolean disbandTeam(UUID teamId) {
        return deleteTeam(teamId);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Team t : teams) list.add(t.toNbt());
        tag.put("teams", list);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        teams.clear();
        if (tag.contains("teams")) {
            ListTag list = tag.getList("teams", 10);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                teams.add(Team.fromNbt(t));
            }
        }
    }

    @Override
    public List<Team> getTeams() {
        return Collections.unmodifiableList(teams);
    }

    @Override
    public void invitePlayerToTeam(UUID teamId, UUID playerId) {
        getTeam(teamId).ifPresent(team -> {
            team.addInvitedMember(playerId);
        });
    }

    @Override
    public void revokeInvite(UUID teamId, UUID playerId) {
        getTeam(teamId).ifPresent(team -> {
            team.removeInvitedMember(playerId);
        });
    }

    @Override
    public void acceptInvite(UUID teamId, UUID playerId) {
        getTeam(teamId).ifPresent(team -> {
            if (!team.hasInvitedMember(playerId) || team.hasMember(playerId)) return;
            if (getTeamForPlayer(playerId).isPresent()) {
                removePlayerFromTeam(
                        getTeamForPlayer(playerId).get().getId(),
                        playerId
                );
            }
            team.getMembers().forEach(uuid -> {
                var player = ServerLifecycleHooks.getCurrentServer()
                        .getPlayerList().getPlayer(uuid);
                var joiner = ServerLifecycleHooks.getCurrentServer()
                        .getPlayerList().getPlayer(playerId);
                if (player != null && team.canSeePlayerJoin(uuid)) {
                    player.sendSystemMessage(
                            Component.literal(joiner.getName().getString() + " joined your team.")
                                    .withStyle(Style.EMPTY.withColor(0x22BB00))
                    );
                }
            });
            team.addMember(playerId);
            team.removeInvitedMember(playerId);
        });
    }
}
