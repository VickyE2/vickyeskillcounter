package io.github.vickye2.kcounter.client;

import com.mojang.logging.LogUtils;
import io.github.vickye2.kcounter.network.packets.AddKillBannerPacket;
import io.github.vickye2.kcounter.teams.Team;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static io.github.vickye2.kcounter.KillCounterConfig.clientBannerTimeTicks;

public class ClientStatsCache {
    private static final Map<UUID, StatTriple> kdaMap = new ConcurrentHashMap<>();
    private static final List<Team> teamMap = new ArrayList<>();
    private static final Queue<AddKillBannerPacket> bannerMap
            = new LinkedList<>();
    private static final Logger LOGGER = LogUtils.getLogger();

    public static class TimedBanner {
        public final AddKillBannerPacket pkt;  // whatever your banner packet type is
        public int ticksLeft;           // countdown until removal
        public final int ticksStarted;

        public TimedBanner(AddKillBannerPacket pkt, int lifetimeTicks) {
            this.pkt = pkt;
            this.ticksLeft = lifetimeTicks;
            this.ticksStarted = lifetimeTicks;
        }
    }

    /**
     * Adds a new queued banner to the screen.
     */
    public static void addKillBanner(AddKillBannerPacket pkt) {
        bannerMap.add(pkt);
        LOGGER.debug("Received new kill banner, {}", pkt.toString());
    }

    public static TimedBanner getNextBanner() {
        return new TimedBanner(bannerMap.poll(), clientBannerTimeTicks);
    }

    public static boolean hasNextBanner() {
        return !bannerMap.isEmpty();
    }

    public record StatTriple(int kills, int deaths, int assists) {}

    public static void update(UUID id, int k, int d, int a) {
        kdaMap.put(id, new StatTriple(k, d, a));
    }

    public static void updateTeams(List<Team> t) {
        teamMap.clear();
        teamMap.addAll(t);
    }

    public static void clearAll() {
        kdaMap.clear();
        teamMap.clear();
    }

    public static StatTriple get(UUID id) {
        return kdaMap.getOrDefault(id, new StatTriple(0,0,0));
    }

    public static Optional<Team> getTeam(UUID id) {
        return teamMap.stream().filter(it -> it.getMembers().contains(id)).findFirst();
    }
}
