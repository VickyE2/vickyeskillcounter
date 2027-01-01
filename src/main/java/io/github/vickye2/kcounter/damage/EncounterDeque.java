package io.github.vickye2.kcounter.damage;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;

public class EncounterDeque {

    private static final int MAX_HITS_PER_PLAYER = 300;

    private static final Cache<UUID, Deque<DamageTracker.DamageRecord>> ENCOUNTERS =
            Caffeine.newBuilder()
                    .maximumSize(10_000)
                    .build();

    public static void recordHit(
            UUID playerId,
            DamageTracker.DamageRecord record
    ) {
        Deque<DamageTracker.DamageRecord> hits =
                ENCOUNTERS.get(
                        playerId,
                        id -> new ArrayDeque<>(MAX_HITS_PER_PLAYER)
                );

        synchronized (hits) {
            while (hits.size() >= MAX_HITS_PER_PLAYER) {
                hits.pollFirst();
            }

            hits.addLast(record);
        }
    }

    public static List<DamageTracker.DamageRecord> getHits(UUID playerId) {
        Deque<DamageTracker.DamageRecord> hits =
                ENCOUNTERS.getIfPresent(playerId);

        if (hits == null) {
            return List.of();
        }

        synchronized (hits) {
            return List.copyOf(hits);
        }
    }

    public static List<DamageTracker.DamageRecord> getHitsAndRemoveFor(UUID playerId) {
        Deque<DamageTracker.DamageRecord> hits = ENCOUNTERS.getIfPresent(playerId);

        if (hits == null) {
            return List.of();
        }

        synchronized (hits) {
            ENCOUNTERS.invalidate(playerId);
            return List.copyOf(hits);
        }
    }

    public static void clear(UUID playerId) {
        ENCOUNTERS.invalidate(playerId);
    }

    public static void clearAll() {
        ENCOUNTERS.invalidateAll();
    }
}