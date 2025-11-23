package io.github.vickye2.kcounter.teams;

import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LevelTeamCapability {
    List<Team> listTeams();
    Optional<Team> getTeam(UUID teamId);
    Optional<Team> findTeamByName(String name);
    Optional<Team> getTeamForPlayer(UUID playerId);

    Team createTeam(String name, int colorARGB, String iconResLocation, boolean friendlyFire);
    boolean deleteTeam(UUID teamId);

    boolean addPlayerToTeam(UUID teamId, UUID playerId);
    boolean removePlayerFromTeam(UUID teamId, UUID playerId);
    boolean disbandTeam(UUID teamId);

    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);

    List<Team> getTeams();
}
