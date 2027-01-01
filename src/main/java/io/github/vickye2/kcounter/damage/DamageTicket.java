package io.github.vickye2.kcounter.damage;

import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class DamageTicket {
    private final UUID id;
    final UUID victim;

    final UUID attacker;
    final String attackerName;
    final String attackerType;

    final String damageType;

    final float originalDamage;
    final float finalDamage;

    final boolean attackerIsPlayer;

    Set<HitboxEntity.Region> regions;
    private final long gameTime;

    private DamageState state = DamageState.PENDING;
    private final DamageTracker.PlayerDamageProfile.DamageLister lister;

    public DamageTicket(UUID id, UUID victim, UUID attacker, String attackerName, String attackerType,
                        boolean attackerIsPlayer, String damageType, float originalDamage, float finalDamage,
                        DamageTracker.PlayerDamageProfile.DamageLister lister, long gameTime, HitboxEntity.Region... regions) {
        this.id = id;
        this.victim = victim;
        this.attacker = attacker;
        this.attackerName = attackerName;
        this.attackerType = attackerType;
        this.attackerIsPlayer = attackerIsPlayer;
        this.damageType = damageType;
        this.originalDamage = originalDamage;
        this.finalDamage = finalDamage;
        this.regions = regions == null
                ? Set.of()
                : Set.copyOf(Arrays.asList(regions));
        this.lister = lister;
        this.gameTime = gameTime;
    }

    public UUID getId() {
        return id;
    }

    public UUID getVictim() {
        return victim;
    }

    public UUID getAttacker() {
        return attacker;
    }

    public boolean attackerIsPlayer() {
        return attackerIsPlayer;
    }

    public String getDamageType() {
        return damageType;
    }

    public float getOriginalDamage() {
        return originalDamage;
    }

    public float getFinalDamage() {
        return finalDamage;
    }

    public Set<HitboxEntity.Region> getRegions() {
        return regions;
    }

    public DamageState getState() {
        return state;
    }

    public boolean isPending() {
        return state == DamageState.PENDING;
    }

    public boolean finish(DamageState result) {
        if (!isPending() || result == DamageState.PENDING) {
            return false;
        }

        state = result;
        return true;
    }

    @Override
    public boolean equals(Object obj) {
        return this == obj ||
                obj instanceof DamageTicket other &&
                        id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    public DamageTracker.PlayerDamageProfile.DamageLister damageLister() {
        return this.lister;
    }

    public long getGameTime() {
        return gameTime;
    }

    public String getAttackerName() {
        return attackerName;
    }

    public String getAttackerType() {
        return attackerType;
    }

    public enum DamageState {
        PENDING,
        APPLIED,
        CANCELLED,
        REJECTED,
        LETHAL
    }
}
