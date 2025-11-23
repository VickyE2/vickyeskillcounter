package io.github.vickye2.kcounter.handler;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static io.github.vickye2.kcounter.KillCounterConfig.ticksForAssistExpire;

public class AssistTracker {
    static Thread tickingThread;
    static int currentTickTime = 0;

    public static Set<UUID> getAssistsOn(UUID uuid) {
        return damageMap.getOrDefault(uuid, new ArrayList<>())
                .stream().map(it -> it.attacker).collect(Collectors.toSet());
    }

    public static void clearVictim(UUID uuid) {
        damageMap.remove(uuid);
    }

    // Snapshot of damage done
    public record DamageSnapshot(UUID attacker, long tickTime, float damage, boolean isPlayer) {}

    private static final Map<UUID, List<DamageSnapshot>> damageMap = new ConcurrentHashMap<>();

    // Add a damage snapshot
    public static void addAssist(UUID victim, UUID attacker, float damage, boolean isPlayer) {
        damageMap.computeIfAbsent(victim, k -> new ArrayList<>())
                .add(new DamageSnapshot(attacker, currentTickTime, damage, isPlayer));
    }

    // Start the ticking thread that increments time and expires old snapshots
    public static void startTickingTask() {
        if (tickingThread != null && tickingThread.isAlive()) return;

        tickingThread = new Thread(() -> {
            try {
                while (true) {
                    Thread.sleep(50); // 50ms per tick (adjust if needed)
                    currentTickTime++;

                    // Remove old snapshots
                    damageMap.forEach((attacker, snapshots) -> {
                        snapshots.removeIf(s -> currentTickTime - s.tickTime > ticksForAssistExpire);
                        if (snapshots.isEmpty()) {
                            damageMap.remove(attacker);
                        }
                    });
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Assist-Tick-Thread");

        tickingThread.setDaemon(true);
        tickingThread.start();
    }

    // Optional: Get valid assists for a target within the expiry window
    public static List<DamageSnapshot> getValidAssists() {
        List<DamageSnapshot> all = new ArrayList<>();
        damageMap.values().forEach(all::addAll);
        return all;
    }
}
