package io.github.vickye2.kcounter.damage;

import io.github.vickye2.kcounter.damage.util.DamageVisualEffect;
import io.github.vickye2.kcounter.damage.util.FireExposureCheck;
import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public class DamageClassifier {
    public static final Set<ResourceKey<DamageType>> MELEE = Set.of(
            DamageTypes.PLAYER_ATTACK,
            DamageTypes.MOB_ATTACK,
            DamageTypes.MOB_ATTACK_NO_AGGRO,
            DamageTypes.STING,
            DamageTypes.THORNS,
            DamageTypes.SONIC_BOOM
    );

    // 2. Projectiles & Ranged
    public static final Set<ResourceKey<DamageType>> PROJECTILE = Set.of(
            DamageTypes.ARROW,
            DamageTypes.TRIDENT,
            DamageTypes.MOB_PROJECTILE,
            DamageTypes.FIREBALL,
            DamageTypes.UNATTRIBUTED_FIREBALL,
            DamageTypes.WITHER_SKULL,
            DamageTypes.THROWN
    );

    // 3. Fire, Lava & Heat
    public static final Set<ResourceKey<DamageType>> FIRE_PROJECTILE = Set.of(
            DamageTypes.FIREBALL,
            DamageTypes.UNATTRIBUTED_FIREBALL
    );

    public static final Set<ResourceKey<DamageType>> FIRE_TICK = Set.of(
            DamageTypes.ON_FIRE
    );

    public static final Set<ResourceKey<DamageType>> FIRE_CONTACT = Set.of(
            DamageTypes.IN_FIRE,
            DamageTypes.LAVA
    );

    // 4. Cold & Freezing
    public static final Set<ResourceKey<DamageType>> COLD = Set.of(
            DamageTypes.FREEZE
    );

    // 5. Explosions
    public static final Set<ResourceKey<DamageType>> EXPLOSION = Set.of(
            DamageTypes.EXPLOSION,
            DamageTypes.PLAYER_EXPLOSION,
            DamageTypes.FIREWORKS,
            DamageTypes.BAD_RESPAWN_POINT
    );

    // 6. Magic, Potions & Wither/Void-adjacent
    public static final Set<ResourceKey<DamageType>> MAGIC = Set.of(
            DamageTypes.MAGIC,
            DamageTypes.INDIRECT_MAGIC,
            DamageTypes.WITHER,
            DamageTypes.WITHER_SKULL,
            DamageTypes.DRAGON_BREATH,
            DamageTypes.SONIC_BOOM
    );

    // 7. Lightning
    public static final Set<ResourceKey<DamageType>> LIGHTNING = Set.of(
            DamageTypes.LIGHTNING_BOLT
    );

    // 8. Environmental & Hazards (Blocks, Crushing)
    public static final Set<ResourceKey<DamageType>> ENVIRONMENTAL = Set.of(
            DamageTypes.IN_WALL,
            DamageTypes.CRAMMING,
            DamageTypes.STARVE,
            DamageTypes.CACTUS,
            DamageTypes.DRY_OUT
    );

    // 10. Falling
    public static final Set<ResourceKey<DamageType>> FALLING = Set.of(
            DamageTypes.FALL,
            DamageTypes.STALAGMITE,
            DamageTypes.SWEET_BERRY_BUSH
    );

    // 11. Head like damage
    public static final Set<ResourceKey<DamageType>> HEADBOUND = Set.of(
            DamageTypes.FLY_INTO_WALL,
            DamageTypes.FALLING_BLOCK,
            DamageTypes.FALLING_ANVIL,
            DamageTypes.FALLING_STALACTITE
    );

    // 9. Void / Absolute / Special
    public static final Set<ResourceKey<DamageType>> VOID_AND_SPECIAL = Set.of(
            DamageTypes.FELL_OUT_OF_WORLD,
            DamageTypes.OUTSIDE_BORDER,
            DamageTypes.GENERIC,
            DamageTypes.GENERIC_KILL
    );

    public static boolean isInGroup(DamageSource source, Set<ResourceKey<DamageType>> group) {
        return group.stream().anyMatch(source::is);
    }
    public DamagePlan classify(Player victim, DamageSource source, HitboxEntity.Region[] regions) {
        if (isInGroup(source, MELEE)) {
            return new DamagePlan(DamageRoute.HITBOX_ROUTED, DamageCategory.HITBOX,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.ImaginaryBody);
        }
        else if (isInGroup(source, FIRE_PROJECTILE)) {
            return new DamagePlan(DamageRoute.HITBOX_ROUTED, DamageCategory.HITBOX,
                    regions != null && regions.length > 0 ? List.of(regions) : List.of(HitboxEntity.Region.TORSO));
        }
        else if (isInGroup(source, PROJECTILE) || source.is(DamageTypeTags.IS_PROJECTILE)) {
            return new DamagePlan(DamageRoute.HITBOX_ROUTED, DamageCategory.HITBOX,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.ImaginaryBody);
        }
        else if (source.is(DamageTypes.DROWN) || source.is(DamageTypeTags.IS_DROWNING)) {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.ENVIRONMENTAL,
                    regions != null && regions.length > 0 ? List.of(regions) : List.of(HitboxEntity.Region.TORSO));
        }
        else if (isInGroup(source, FIRE_TICK)) {
            return new DamagePlan(DamageRoute.HITBOX_ROUTED, DamageCategory.HITBOX,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.PhysicalBody, DamageVisualEffect.BURNING);
        }
        else if (isInGroup(source, FIRE_CONTACT)) {
            var checkResult = FireExposureCheck.check(victim);

            List<HitboxEntity.Region> region;
            if (!checkResult.anyFire()) {
                region = HitboxEntity.Region.ImaginaryBody;
            } else if (checkResult.insideFire()) {
                double f = checkResult.submergedFraction();
                if (f < 0.50) {
                    region = HitboxEntity.Region.LowerBody;
                } else if (f < 0.85) {
                    region = HitboxEntity.Region.NoHeadPhysical;
                } else {
                    region = HitboxEntity.Region.PhysicalBody;
                }
            } else {
                // standingOnFire == true, insideFire == false
                region = HitboxEntity.Region.LowerBody;
            }

            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.HITBOX, region, DamageVisualEffect.BURNING);
        }
        else if (isInGroup(source, COLD)) {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.BYPASS,
                    regions != null && regions.length > 0 ? List.of(regions) : List.of(HitboxEntity.Region.TORSO));
        }
        else if (isInGroup(source, EXPLOSION)) {
            return new DamagePlan(DamageRoute.HITBOX_ROUTED, DamageCategory.EXPLOSION,
                    regions != null && regions.length > 0 ? List.of(regions) : List.of(HitboxEntity.Region.TORSO));
        }
        else if (isInGroup(source, MAGIC) || isInGroup(source, LIGHTNING) || isInGroup(source, ENVIRONMENTAL)) {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.ENVIRONMENTAL,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.ImaginaryBody);
        }
        else if (isInGroup(source, FALLING) || source.is(DamageTypes.HOT_FLOOR)) {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.ENVIRONMENTAL,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.LowerBody);
        }
        else if (isInGroup(source, HEADBOUND)) {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.ENVIRONMENTAL,
                    regions != null && regions.length > 0 ? List.of(regions) : List.of(HitboxEntity.Region.HEAD));
        }
        else if (isInGroup(source, VOID_AND_SPECIAL)) {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.FORCED_DEATH,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.ImaginaryBody);
        }
        else {
            return new DamagePlan(DamageRoute.PLAYER_VANILLA, DamageCategory.HITBOX,
                    regions != null && regions.length > 0 ? List.of(regions) : HitboxEntity.Region.ImaginaryBody);
        }
    }

    public String getDamageType(DamageSource source) {
        return source.typeHolder()
                .unwrapKey()
                .map(key -> key.location().getPath())
                .orElse("UNTRACED");
    }

    public UUID resolveAttacker(DamageSource source, Player victim) {
        var attacker = DamagePolicy.attackerFor(source);
        if (attacker != null) return attacker.getUUID();

        return victim.getUUID();
    }

    public boolean attackerIsPlayer(DamageSource source) {
        var attacker = DamagePolicy.attackerFor(source);
        if (attacker instanceof Player) return true;

        return false;
    }

    public String attackerName(DamageSource source) {
        var attacker = DamagePolicy.attackerFor(source);
        if (attacker != null) return attacker.getName().getString();

        return "unnamed";
    }

    public String attackerType(DamageSource source) {
        var attacker = DamagePolicy.attackerFor(source);
        if (attacker != null) return ForgeRegistries.ENTITY_TYPES.getKey(attacker.getType()).toString();

        return "unknown-type";
    }

    public record DamagePlan(
            DamageRoute route,
            DamageCategory category,
            List<HitboxEntity.Region> regions,
            DamageVisualEffect effect
    ) {
        public DamagePlan(
                DamageRoute route,
                DamageCategory category,
                List<HitboxEntity.Region> regions
        ) {
            this(route, category, regions, DamageVisualEffect.NONE);
        }

        @Override
        public @NotNull String toString() {
            return "KCDamagePlan[route="+route+",category="+category+",regions="+regions+",effect="+effect+"]";
        }
    }

    public enum DamageRoute {
        PLAYER_VANILLA,
        HITBOX_ROUTED,
        FORCED_DEATH
    }

    public enum DamageCategory {
        HITBOX,
        ENVIRONMENTAL,
        EXPLOSION,
        BYPASS,
        FORCED_DEATH
    }
}
