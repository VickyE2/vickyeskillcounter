package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.teams.Team;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ClientStatsCache {
    private static final Map<UUID, StatTriple> map = new ConcurrentHashMap<>();
    private static final List<Team> mapTeam = new ArrayList<>();

    public record StatTriple(int kills, int deaths, int assists) {}

    public static void update(UUID id, int k, int d, int a) {
        map.put(id, new StatTriple(k, d, a));
    }

    public static void updateTeams(List<Team> t) {
        mapTeam.clear();
        mapTeam.addAll(t);
    }

    public static StatTriple get(UUID id) {
        return map.getOrDefault(id, new StatTriple(0,0,0));
    }

    public static Optional<Team> getTeam(UUID id) {
        return mapTeam.stream().filter(it -> it.getMembers().contains(id)).findFirst();
    }
}
