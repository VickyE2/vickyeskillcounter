package io.github.vickye2.kcounter.player;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.vickye2.kcounter.damage.DamageClassifier;
import io.github.vickye2.kcounter.damage.util.DamageVisualEffect;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;

import java.util.*;

import static io.github.vickye2.kcounter.data.Entities.HITBOX;

public class HitboxManager {

    private static final Cache<UUID, PlayerHitboxSet> hitboxCache = Caffeine.newBuilder()
            .maximumSize(10_000) // safety cap
            .build();

    public static void addEntry(UUID ownerKey, HitboxEntity.Region region, HitboxEntity entity) {
        PlayerHitboxSet bucket = hitboxCache.get(ownerKey, PlayerHitboxSet::new);
        bucket.getHitboxes().put(region, entity);
    }

    public static void removeEntry(UUID ownerKey, HitboxEntity.Region region) {
        PlayerHitboxSet bucket = hitboxCache.get(ownerKey, PlayerHitboxSet::new);
        bucket.getHitboxes().remove(region);
    }

    public static void clearRelations(UUID ownerKey) {
        PlayerHitboxSet bucket = hitboxCache.get(ownerKey, PlayerHitboxSet::new);
        bucket.hitboxes.values().forEach(box -> {
            if (box != null) {
                box.kill();
            }
        });
        bucket.getHitboxes().clear();
    }

    public static void ensureAttached(ServerPlayer owner) {
        if (hitboxCache.getIfPresent(owner.getUUID()) == null) {
            PlayerHitboxSet bucket = hitboxCache.get(owner.getUUID(), PlayerHitboxSet::new);
            bucket.addHitbox(HitboxEntity.Region.HEAD, createHitbox(owner, HitboxEntity.Region.HEAD));
            bucket.addHitbox(HitboxEntity.Region.TORSO, createHitbox(owner, HitboxEntity.Region.TORSO));
            bucket.addHitbox(HitboxEntity.Region.ARM_LEFT, createHitbox(owner, HitboxEntity.Region.ARM_LEFT));
            bucket.addHitbox(HitboxEntity.Region.ARM_RIGHT, createHitbox(owner, HitboxEntity.Region.ARM_RIGHT));
            bucket.addHitbox(HitboxEntity.Region.LEG_LEFT, createHitbox(owner, HitboxEntity.Region.LEG_LEFT));
            bucket.addHitbox(HitboxEntity.Region.LEG_RIGHT, createHitbox(owner, HitboxEntity.Region.LEG_RIGHT));
        }
        else {
            PlayerHitboxSet bucket = hitboxCache.get(owner.getUUID(), k -> {
                throw new IllegalStateException("No hitbox bucket found...");
            });

            var level = owner.level();
            bucket.getHitboxes().forEach((region, hitBox) -> {
                if (hitBox.level() != level || hitBox.getOwner() != owner || hitBox.getRegion() != region) {
                    hitBox.kill();
                    bucket.getHitboxes().remove(region);
                    bucket.addHitbox(region, createHitbox(owner, region));
                }
            });
        }
    }

    private static HitboxEntity createHitbox(ServerPlayer player, HitboxEntity.Region region) {
        HitboxEntity hit = HITBOX.get().create(player.level());
        if (hit == null) {
            throw new IllegalStateException("Created Hitbox in level was null...");
        }
        player.level().addFreshEntity(hit);
        hit.init(player, region,
                switch (region) {
                    case HEAD, TORSO -> 0.45F;
                    case ARM_LEFT, ARM_RIGHT, LEG_LEFT, LEG_RIGHT -> 0.22F;
                    case IMAGINARY -> 0.0F;
                },
                switch (region) {
                    case HEAD -> 0.45F;
                    case TORSO -> 0.68F;
                    case ARM_LEFT, ARM_RIGHT -> 0.65F;
                    case LEG_LEFT, LEG_RIGHT -> 0.8F;
                    case IMAGINARY -> 0.0F;
                });
        hit.setPos(player.getX(), player.getY(), player.getZ());

        return hit;
    }

    public static List<HitboxEntity> getHitboxesFor(UUID uuid) {
        var hitboxSet = hitboxCache.getIfPresent(uuid);
        if (hitboxSet == null) return Collections.emptyList();

        return new ArrayList<>(hitboxSet.hitboxes.values());
    }

    public static HitboxEntity getHitboxFor(UUID uuid, HitboxEntity.Region region) {
        var hitboxSet = hitboxCache.getIfPresent(uuid);
        if (hitboxSet == null) return null;

        return hitboxSet.hitboxes.get(region);
    }

    public static void handleEnvironmentalEffect(Player player, DamageSource source, DamageClassifier.DamagePlan plan) {
        handleEnvironmentalEffect(player.getUUID(), source, plan);
    }
    public static void handleEnvironmentalEffect(UUID player, DamageSource source, DamageClassifier.DamagePlan plan) {
        if (plan.effect() == DamageVisualEffect.NONE) {
            return;
        }

        switch (plan.effect()) {
            case BURNING -> {
                for (HitboxEntity.Region region : plan.regions()) {
                    var hitbox = getHitboxFor(player, region);
                    if (hitbox != null) {
                        hitbox.ignite(100);
                    }
                }
            }
            case FREEZING, ELECTRIFIED, POISONED -> {
            }
        }
    }

    public static class PlayerHitboxSet {
        private final UUID owner;
        private final EnumMap<HitboxEntity.Region, HitboxEntity> hitboxes
                = new EnumMap<>(HitboxEntity.Region.class);

        public PlayerHitboxSet(UUID owner) {
            this.owner = owner;
        }

        public EnumMap<HitboxEntity.Region, HitboxEntity> getHitboxes() {
            return hitboxes;
        }

        public UUID getOwner() {
            return owner;
        }

        public void addHitbox(HitboxEntity.Region region, HitboxEntity hitbox) {
            hitboxes.put(region, hitbox);
        }
    }
}
