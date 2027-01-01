package io.github.vickye2.kcounter.damage;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.player.HitboxEntity;
import io.github.vickye2.kcounter.player.PlayerEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class DamageTracker {
    public static final DamageTracker INSTANCE = new DamageTracker();
    private static final Logger LOGGER = LogUtils.getLogger();

    private DamageTracker() {}

    private final Cache<UUID, TicketBucket> cache = Caffeine.newBuilder()
            .maximumSize(10_000) // safety cap
            .build();

    private final Cache<UUID, PlayerDamageProfile> damageProfileCache = Caffeine.newBuilder()
            .maximumSize(10_000) // safety cap
            .build();

    private final Map<UUID, Set<UUID>> processedTicketsCache = new HashMap<>();
    private final Set<UUID> scheduledRemovals = new HashSet<>();

    /**
     * Attempts to record an entry under a specific ticket for the current tick.
     * Returns true if added, false if the ticket already hit its 20-entry limit this tick.
     */
    public boolean tryAddEntry(UUID ownerKey, DamageTicket ticket) {
        TicketBucket bucket = cache.get(ownerKey, k -> new TicketBucket());
        return bucket.tryAdd(ticket);
    }

    public Collection<DamageTicket> tryGetLastTicks(UUID ownerKey) {
        TicketBucket bucket = cache.get(ownerKey, k -> new TicketBucket());
        return bucket.getEntries();
    }

    public boolean tryRemoveEntry(UUID ownerKey, DamageTicket ticket) {
        TicketBucket bucket = cache.get(ownerKey, k -> new TicketBucket());
        return bucket.tryRemove(ticket);
    }

    public static class TicketBucket {
        private static final int MAX_ENTRIES_PER_TICK = 20;
        private final ConcurrentHashMap<UUID, DamageTicket> tickets = new ConcurrentHashMap<>();

        public boolean tryAdd(DamageTicket ticket) {
            // Fast check to avoid growing past 20
            if (tickets.size() >=  MAX_ENTRIES_PER_TICK) return false;
            DamageTicket ticketEntry = tickets.get(ticket.getId());

            if (ticketEntry != null) {
                ticketEntry.regions = new HashSet<>(ticketEntry.regions);
                ticketEntry.regions.addAll(ticket.regions);
                return false;
            }

            tickets.put(ticket.getId(), ticket);
            return true;
        }

        public boolean tryRemove(DamageTicket ticket) {
            return tickets.remove(ticket.getId()) != null;
        }

        public Collection<DamageTicket> getEntries() {
            return tickets.values();
        }
    }

    public PlayerDamageProfile getAndScheduleRemoveFor(UUID player) {
        var profile = damageProfileCache.getIfPresent(player);
        scheduledRemovals.add(player);
        if (profile != null) return profile;

        LOGGER.debug("All players should own a damageProfile but player with id {} does not...", player);
        return PlayerDamageProfile.EMPTY;
    }


    public boolean begin(DamageTicket ticket) {
        LOGGER.debug("Started damage ticket tracking for: {}", ticket.getId());
        return tryAddEntry(ticket.victim, ticket);
    }

    public void finishLastProcessing(
            UUID victim,
            DamageTicket.DamageState result
    ) {
        var lastProcessing = tryGetLastTicks(victim);
        for (var ticket : lastProcessing) {
            finish(ticket, result);
        }
    }

    public void finish(
            DamageTicket ticket,
            DamageTicket.DamageState result
    ) {
        ticket.finish(result);
        LOGGER.debug("Finished damage ticket tracking for: {} where result was {}", ticket.getId(), result);
        if (tryRemoveEntry(ticket.victim, ticket)) {
            switch (result) {
                case APPLIED -> recordConfirmedDamage(new DamageRecord(
                        ticket.getId(),
                        ticket.getAttacker(),
                        ticket.getAttackerType(),
                        ticket.getAttackerName(),
                        ticket.getVictim(),
                        ticket.getFinalDamage(),
                        ticket.getDamageType(),
                        ticket.regions,
                        ticket.damageLister(),
                        false,
                        ticket.attackerIsPlayer,
                        ticket.getGameTime()
                ));
                case LETHAL ->
                        recordConfirmedDamage(new DamageRecord(
                                ticket.getId(),
                                ticket.getAttacker(),
                                ticket.getAttackerType(),
                                ticket.getAttackerName(),
                                ticket.getVictim(),
                                ticket.getFinalDamage(),
                                ticket.getDamageType(),
                                ticket.regions,
                                ticket.damageLister(),
                                true,
                                ticket.attackerIsPlayer,
                                ticket.getGameTime()
                        ));
                case CANCELLED, REJECTED -> {}
            }
        }
    }

    public record DamageRecord(
            UUID ticketId,

            UUID attacker,
            String attackerEntityType,
            String attackerName,
            UUID victim,

            float damage,

            String damageType,

            Set<HitboxEntity.Region> regions,

            PlayerDamageProfile.DamageLister sourceInfo,

            boolean lethal,
            boolean attackerIsPlayer,

            long gameTick
    ) {}
    public static class PlayerDamageProfile {

        public static final PlayerDamageProfile EMPTY = new PlayerDamageProfile(UUID.randomUUID());
        public final UUID owner;

        public final Map<UUID, DamageSummary> received =
                new HashMap<>();

        public final Map<UUID, DamageSummary> dealt =
                new HashMap<>();

        public PlayerDamageProfile(UUID owner) {
            this.owner = owner;
        }

        public static class DamageSummary {
            public float totalDamage;
            public int totalHits;

            public boolean wasKillingShot;

            public UUID entityUuid;
            public String entityName = "";
            public String entityType = "";
            public boolean entityIsPlayer;

            public List<DamageLister> damageList =
                    new ArrayList<>();

            public Map<HitboxEntity.Region, Map<String, Integer>> regionsHit =
                    new EnumMap<>(HitboxEntity.Region.class);
        }

        public static class DamageLister {
            public ItemStack weaponUsed;
            public EntityType<?> directCauser = null; // In case of Projectiles
            public String damageType = "unknown";

            public DamageLister(ItemStack item, EntityType<?> directCauser) {
                this.weaponUsed = item;
                this.directCauser = directCauser;
            }

            public DamageLister() {
                this.weaponUsed = ItemStack.EMPTY;
                this.directCauser = null;
            }
        }

        @Override
        public String toString() {
            return "PlayerDamageProfile(for="+this.owner+")";
        }
    }

    public void recordConfirmedDamage(DamageRecord record) {
        LOGGER.debug("Starting confirmation process form record {}", record.ticketId);
        // One ticket can only update profiles once.
        if (!processedTicketsCache.getOrDefault(record.victim, new HashSet<>())
                .add(record.ticketId())) {
            LOGGER.debug("Ticket of similar id [{}] has already been inserted", record.ticketId);
            return;
        }

        // Attacker and victim must be distinct.
        if (record.attacker() == null) {
            LOGGER.debug("[{}] No attacker - This is an issue", record.ticketId);
            return;
        }

        // Victim's perspective.
        PlayerDamageProfile victimProfile =
                damageProfileCache.get(
                        record.victim(),
                        PlayerDamageProfile::new
                );

        if (record.attacker().equals(record.victim())) {
            LOGGER.debug("[{}] The attacker was the victim, (this is considered self harm and will only be added to received damage) - profile owner {}", record.ticketId, victimProfile.owner);
        }

        PlayerDamageProfile.DamageSummary received =
                victimProfile.received.computeIfAbsent(
                        record.attacker(),
                        id -> new PlayerDamageProfile.DamageSummary()
                );

        LOGGER.debug("[{}] Victim {} damaged by {}", record.ticketId, record.victim, record.attacker);

        applyRecord(received, record);

        // Attacker's perspective.
        if (record.attackerIsPlayer() && !record.attacker().equals(record.victim())) {
            PlayerDamageProfile attackerProfile =
                    damageProfileCache.get(
                            record.attacker(),
                            PlayerDamageProfile::new
                    );

            PlayerDamageProfile.DamageSummary dealt =
                    attackerProfile.dealt.computeIfAbsent(
                            record.victim(),
                            id -> new PlayerDamageProfile.DamageSummary()
                    );

            applyRecord(dealt, record);
            EncounterDeque.recordHit(record.attacker, record);
        }

        EncounterDeque.recordHit(record.victim, record);
    }

    private void applyRecord(
            PlayerDamageProfile.DamageSummary summary,
            DamageRecord record
    ) {
        summary.entityType = record.attackerEntityType;
        LOGGER.debug("[{}] Entity of type: {}", record.ticketId, record.attackerEntityType);
        summary.entityName = record.attackerName;
        LOGGER.debug("[{}] Entity with name {}", record.ticketId, record.attackerName);
        summary.entityUuid = record.attacker;
        LOGGER.debug("[{}] Entity with id {}", record.ticketId, record.attacker);
        summary.entityIsPlayer |= record.attackerIsPlayer;
        LOGGER.debug("[{}] Entity was player {}", record.ticketId, record.attackerIsPlayer);

        summary.totalDamage += record.damage();
        summary.totalHits++;

        summary.wasKillingShot |= record.lethal();

        if (record.regions() != null) {
            for (var region : record.regions())
                addEntry(summary.regionsHit, region, record.damageType, 1);
        }

        summary.damageList.add(record.sourceInfo());
    }

    public void addEntry(
            Map<HitboxEntity.Region, Map<String, Integer>> map,
            HitboxEntity.Region region,
            String key,
            Integer newValue) {

        map.computeIfAbsent(region, r -> new HashMap<>())
                .merge(key, newValue, Integer::sum);
    }

    private static UUID getDamagerKey(Entity damager, UUID owner) {
        if (damager instanceof Player player) {
            // Unique per player
            return player.getUUID();
        }

        if (damager != null) {
            // Use a stable "UUID" based on entity type
            // This will always be the same for the same type of mob/projectile
            return UUID.nameUUIDFromBytes(EntityType.getKey(damager.getType()).toString().getBytes());
        }

        // fallback: self or unknown
        return owner;
    }


    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            INSTANCE.cache.invalidateAll();
            INSTANCE.processedTicketsCache.clear();
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        var uuid = event.getEntity().getUUID();
        if (INSTANCE.scheduledRemovals.remove(uuid)) {
            var profile = INSTANCE.damageProfileCache.asMap().remove(uuid);
            if (profile == null)
                LOGGER.debug("Pending player profile {} should own a damageProfile but player does not...", uuid);
        }
    }
}
