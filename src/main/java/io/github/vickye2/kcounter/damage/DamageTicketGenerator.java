package io.github.vickye2.kcounter.damage;

import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.UUID;

public class DamageTicketGenerator {
    private static final SecureRandom RANDOM = new SecureRandom();

    public static UUID generateUuidFromMillis(long timestampMillis) {
        // 1. Place the 48-bit timestamp in the most significant bits, followed by 16 random bits
        long msb = (timestampMillis << 16) | (RANDOM.nextLong() & 0xFFFFL);

        // 2. Set the version to 7 (bits 48-51 -> 0111)
        msb = (msb & 0xFFFFFFFFFFFF0FFFL) | 0x0000000000007000L;

        // 3. Generate 64 random bits for the least significant bits and set RFC 4122 variant (10xx)
        long lsb = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;

        return new UUID(msb, lsb);
    }

    public static UUID toDeterministicUuid(DamageSource source) {
        String typeId = source.typeHolder()
                .unwrapKey()
                .map(key -> key.location().toString())
                .orElseGet(() -> source.type().msgId());

        Entity attacker = source.getEntity();
        Entity direct = source.getDirectEntity();
        Vec3 pos = source.sourcePositionRaw();

        String rawKey = String.join("|",
                "type=" + typeId,
                "attacker=" + (attacker != null ? attacker.getUUID().toString() : "none"),
                "direct=" + (direct != null ? direct.getUUID().toString() : "none"),
                "pos=" + (pos != null ? pos.x + "," + pos.y + "," + pos.z : "none")
        );

        return UUID.nameUUIDFromBytes(rawKey.getBytes(StandardCharsets.UTF_8));
    }

    public static DamageTicket generateTicketFrom(DamageSource source, UUID victim, float damage, float finalDamage, HitboxEntity.Region... regions) {
        return new DamageTicket(
                toDeterministicUuid(source),
                victim,
                source.getEntity() != null ?
                        source.getEntity().getUUID() :
                        source.getDirectEntity() != null ?
                                source.getDirectEntity().getUUID() :
                                null,
                source.getEntity() != null ?
                        source.getEntity().getName().getString() :
                        source.getDirectEntity() != null ?
                                source.getDirectEntity().getName().getString() :
                                "unnamed",
                source.getEntity() != null ?
                        ForgeRegistries.ENTITY_TYPES.getKey(source.getEntity().getType()).toString() :
                        source.getDirectEntity() != null ?
                                ForgeRegistries.ENTITY_TYPES.getKey(source.getDirectEntity().getType()).toString() :
                                "unknown-type",
                source.getEntity() instanceof Player || source.getDirectEntity() instanceof Player,
                source.typeHolder().unwrapKey()
                        .map(key -> key.location().toString())
                        .orElse("unknown"),
                damage,
                finalDamage,
                listerFromSource(source),
                0,
                regions
        );
    }

    public static DamageTracker.PlayerDamageProfile.DamageLister listerFromSource(DamageSource src) {
        DamageTracker.PlayerDamageProfile.DamageLister dmg = new DamageTracker.PlayerDamageProfile.DamageLister();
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

        return dmg;
    }

    public static DamageTicket generateTicketFrom(DamageSource source, UUID victim, float damage, float finalDamage, HitboxEntity.Region region) {
        return generateTicketFrom(source, victim, damage, finalDamage, new HitboxEntity.Region[]{region});
    }
}
