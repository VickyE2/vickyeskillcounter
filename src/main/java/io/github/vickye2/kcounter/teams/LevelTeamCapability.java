package io.github.vickye2.kcounter.teams;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

public interface LevelTeamCapability {
    Optional<Team> getTeam(UUID teamId);
    Optional<Team> findTeamByName(String name);
    Optional<Team> getTeamForPlayer(UUID playerId);

    Team createTeam(String name, UUID creator, int colorARGB, TeamCommands.AvaIco icon, boolean friendlyFire);
    boolean deleteTeam(UUID teamId);

    boolean addPlayerToTeam(UUID teamId, UUID playerId);
    boolean removePlayerFromTeam(UUID teamId, UUID playerId);
    default boolean removePlayerFromTeam(Team teamId, UUID playerId) {
        return removePlayerFromTeam(teamId.getId(), playerId);
    }
    boolean disbandTeam(UUID teamId);

    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);

    List<Team> getTeams();

    default void doSanity() {
        var teams = getTeams();
        Map<UUID, UUID> map = new HashMap<>();

        Iterator<Team> teamIt = teams.iterator();

        while (teamIt.hasNext()) {
            var team = teamIt.next();
            Iterator<UUID> membersIt = team.getMembers().iterator();
            while (membersIt.hasNext()) {
                var member = membersIt.next();
                if (map.containsKey(member)) {
                    removePlayerFromTeam(team.getId(), member);
                }
                else {
                    map.put(member, team.getId());
                }
            }
        }
        teams.forEach(team -> {

        });
    }

    void invitePlayerToTeam(UUID teamId, UUID playerId);
    void revokeInvite(UUID teamId, UUID playerId);
    void acceptInvite(UUID teamId, UUID playerId);

    default Optional<Team> getTeamForPlayer(ServerPlayer inviter) {
        return getTeamForPlayer(inviter.getUUID());
    };
}
