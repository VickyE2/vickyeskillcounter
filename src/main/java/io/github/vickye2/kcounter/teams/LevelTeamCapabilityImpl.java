package io.github.vickye2.kcounter.teams;

import io.github.vickye2.kcounter.KillCounter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.util.INBTSerializable;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class LevelTeamCapabilityImpl implements LevelTeamCapability, INBTSerializable<CompoundTag> {
    private final List<Team> teams = new CopyOnWriteArrayList<>();

    @Override
    public List<Team> listTeams() {
        return Collections.unmodifiableList(teams);
    }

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
    public Team createTeam(String name, int colorARGB, String iconResLocation, boolean friendlyFire) {
        UUID id = UUID.randomUUID();
        ResourceLocation icon = (iconResLocation != null && !iconResLocation.isBlank()) ? ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, iconResLocation) : null;
        Team t = new Team(id, name, colorARGB, icon, friendlyFire);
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
}
