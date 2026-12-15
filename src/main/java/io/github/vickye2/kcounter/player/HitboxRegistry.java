package io.github.vickye2.kcounter.player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class HitboxRegistry {

    private static Map<UUID, PlayerDamageProfile> DAMAGE_DATA = new ConcurrentHashMap<>();
    private static final Map<UUID, List<PlayerDamageProfile.HitInfo>> ENCOUNTERS = new ConcurrentHashMap<>();


    // Keep track of DamageSources processed per player per tick
    private static final Map<UUID, Set<DamageSource>> tickTracker =
            new ConcurrentHashMap<>();

    public static boolean markDamageOnce(Player player, DamageSource src) {
        Set<DamageSource> set = tickTracker.computeIfAbsent(
                player.getUUID(),
                id -> ConcurrentHashMap.newKeySet()
        );

        return set.add(src);
    }

    // Call this at the start of each server tick to reset
    public static void resetTick() {
        tickTracker.clear();
    }

    public static void onHit(Player hitPlayer, HitboxEntity.Region region, DamageSource src, float amount, boolean deadOrDying) {
        Entity damager =
                src.getDirectEntity() instanceof Player p ? p :
                        src.getEntity() != null ? src.getEntity() :
                                src.getDirectEntity() != null ? src.getDirectEntity() :
                                    hitPlayer;

        PlayerDamageProfile profile =
                DAMAGE_DATA.computeIfAbsent(hitPlayer.getUUID(), PlayerDamageProfile::new);

        profile.recordHit(region, damager, amount, src, deadOrDying);
    }

    /**
     * Applies environmental damage through the player's delegated damage path.
     *
     * Damage is applied ONCE, regardless of how many regions are affected.
     * Each affected region is registered in the damage profile.
     */
    public static boolean routeEnvironmentalDamage(
            Player owner,
            DamageSource source,
            float amount,
            HitboxEntity.Region... regions
    ) {
        if (owner == null || source == null || !owner.isAlive()) {
            return false;
        }

        if (owner.level().isClientSide) {
            return false;
        }

        // Prevent multiple hitboxes from processing the same source.
        if (!markDamageOnce(owner, source)) {
            return false;
        }

        // Apply damage through the permitted delegated damage path.
        boolean applied = owner.hurt(
                new DelegatedHitboxDamageSource(source),
                amount
        );

        if (!applied) {
            return false;
        }

        // Resolve the original damage source's attacker.
        Entity damager = source.getEntity() != null
                ? source.getEntity()
                : source.getDirectEntity();

        // Record the damage once, but register every affected region.
        PlayerDamageProfile profile = DAMAGE_DATA.computeIfAbsent(
                owner.getUUID(),
                PlayerDamageProfile::new
        );

        profile.recordEnvironmentalHit(
                regions,
                damager,
                amount,
                source,
                owner.isDeadOrDying()
        );

        return true;
    }

    /**
     * Records a forced elimination, such as /kill.
     *
     * Does NOT apply damage. Vanilla remains responsible for killing the player.
     */
    public static void recordForcedDeath(
            Player owner,
            DamageSource source
    ) {
        if (owner == null || source == null || owner.level().isClientSide) {
            return;
        }

        PlayerDamageProfile profile = DAMAGE_DATA.computeIfAbsent(
                owner.getUUID(),
                PlayerDamageProfile::new
        );

        profile.recordForcedDeath(source);
    }

    public static PlayerDamageProfile getAndRemoveFor(UUID playerID) {
        var data = DAMAGE_DATA.remove(playerID);
        return data == null ? new PlayerDamageProfile(playerID) : data;
    }

    public static PlayerDamageProfile getFor(UUID playerID) {
        return DAMAGE_DATA.getOrDefault(playerID, new PlayerDamageProfile(playerID));
    }

    public static List<PlayerDamageProfile.HitInfo> getEncountersFor(UUID id) {
        return ENCOUNTERS.getOrDefault(id, List.of());
    }

    public static List<PlayerDamageProfile.HitInfo> getEncountersAndRemoveFor(UUID id) {
        var data = ENCOUNTERS.remove(id);
        return data == null ? List.of() : data;
    }

    public static class PlayerDamageProfile {
        public final UUID owner;

        public PlayerDamageProfile(@NotNull UUID id) {
            this.owner = id;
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

        public static class CombinedHit {
            public HitboxRegistry.PlayerDamageProfile.HitInfo received = new HitInfo();
            public HitboxRegistry.PlayerDamageProfile.HitInfo dealt = new HitInfo();
        }

        public static class HitInfo {
            public float totalDamage = 0.0f;
            public boolean wasKillingShot = false;
            public int attackerMob = -555;
            public UUID attackerUuid = null;
            public String attackerName = "";        // human readable
            public String attackerEntityType = "";  // ResourceLocation string, e.g. "minecraft:zombie"
            public boolean attackerIsPlayer = false;
            public List<DamageLister> damageList = new ArrayList<>();
            public Map<HitboxEntity.Region, AtomicInteger> regionsHit = new ConcurrentHashMap<>();
        }

        public Map<UUID, HitInfo> hits = new ConcurrentHashMap<>();

        public void recordHit(HitboxEntity.Region region, Entity damager, float damage, DamageSource src, boolean deadOrDying) {
            HitInfo info = hits.computeIfAbsent(
                    getDamagerKey(damager, owner),
                    r -> new HitInfo());
            info.totalDamage += damage;
            if (!info.wasKillingShot)
                info.wasKillingShot = deadOrDying;

            if (info.attackerUuid == null && damager instanceof Player p) {
                info.attackerUuid = p.getUUID();
                info.attackerIsPlayer = true;
                info.attackerName = p.getName().getString();
            }
            else if (damager instanceof LivingEntity living) {
                info.attackerMob = damager.getId();
                info.attackerIsPlayer = false;
                info.attackerEntityType = ForgeRegistries.ENTITY_TYPES.getKey(living.getType()).toString();
                info.attackerName = living.getName().getString();
            }

            DamageLister dmg = new DamageLister();
            if (src.getEntity() instanceof LivingEntity living) {
                dmg.weaponUsed = living.getMainHandItem().copy();
            }
            if (src.getDirectEntity() instanceof Projectile proj) {
                dmg.directCauser = proj.getType();
            }
            dmg.damageType = src.typeHolder()
                    .unwrapKey()
                    .map(key -> key.location().toString())
                    .orElse("environment");

            info.damageList.add(dmg);

            info.regionsHit.computeIfAbsent(region, k -> new AtomicInteger()).addAndGet(1);


            if (damager != null) {
                ENCOUNTERS
                        .computeIfAbsent(damager.getUUID(), id -> new ArrayList<>())
                        .add(info);
            }
        }

        public void recordEnvironmentalHit(
                HitboxEntity.Region[] regions,
                Entity damager,
                float damage,
                DamageSource src,
                boolean deadOrDying
        ) {
            UUID key = getDamagerKey(damager, owner);

            HitInfo info = hits.computeIfAbsent(
                    key,
                    id -> new HitInfo()
            );

            // Damage is accumulated only ONCE.
            info.totalDamage += damage;

            if (deadOrDying) {
                info.wasKillingShot = true;
            }

            updateAttackerInformation(info, damager);

            // Record the damage source once.
            addDamageInformation(info, src);

            // Register every affected body region.
            if (regions != null) {
                for (HitboxEntity.Region region : regions) {
                    if (region == null) continue;

                    info.regionsHit
                            .computeIfAbsent(region, k -> new AtomicInteger())
                            .incrementAndGet();
                }
            }

            // Register encounter information.
            if (damager != null) {
                ENCOUNTERS
                        .computeIfAbsent(damager.getUUID(), id ->
                                new java.util.concurrent.CopyOnWriteArrayList<>())
                        .add(info);
            }
        }

        /**
         * Records a forced death without inventing a damage amount.
         */
        public void recordForcedDeath(DamageSource source) {
            UUID key = getDamagerKey(null, owner);

            HitInfo info = hits.computeIfAbsent(
                    key,
                    id -> new HitInfo()
            );

            info.wasKillingShot = true;

            // Keep the source in the damage listing.
            addDamageInformation(info, source);

            info.regionsHit
                    .computeIfAbsent(HitboxEntity.Region.NONE, k -> new AtomicInteger())
                    .incrementAndGet();
        }

        private void updateAttackerInformation(HitInfo info, Entity damager) {
            if (damager instanceof Player player) {
                info.attackerUuid = player.getUUID();
                info.attackerIsPlayer = true;
                info.attackerName = player.getName().getString();
            } else if (damager instanceof LivingEntity living) {
                info.attackerMob = living.getId();
                info.attackerIsPlayer = false;

                info.attackerEntityType = ForgeRegistries.ENTITY_TYPES
                        .getKey(living.getType())
                        .toString();

                info.attackerName = living.getName().getString();
            }
        }

        private void addDamageInformation(HitInfo info, DamageSource src) {
            DamageLister dmg = new DamageLister();

            if (src.getEntity() instanceof LivingEntity living) {
                dmg.weaponUsed = living.getMainHandItem().copy();
            }

            if (src.getDirectEntity() instanceof Projectile projectile) {
                dmg.directCauser = projectile.getType();
            }

            info.damageList.add(dmg);
        }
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


}