package io.github.vickye2.kcounter.damage;

import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.player.HitboxEntity;
import io.github.vickye2.kcounter.teams.Team;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

import static io.github.vickye2.kcounter.KillCounterConfig.hitboxDamageMultipliers;

public class DamagePolicy {
    public DamageDecision evaluate(Player victim, DamageSource source, float originalDamage, DamageClassifier.DamagePlan plan) {
        if (victim.isInvulnerable()) {
            return DamageDecision.REFUSE;
        }

        var possibleAttacker = attackerFor(source);
        if (possibleAttacker != null) {
            if (!possibleAttacker.equals(victim)) {
                if (possibleAttacker instanceof Player attacker) {
                    var possibleTeam = Team.getTeam(victim);
                    if (possibleTeam.isPresent()) {
                        var possibleAttackerTeam = Team.getTeam(attacker);
                        if (possibleAttackerTeam.isPresent()) {
                            if (possibleTeam.get().equals(possibleAttackerTeam.get())) {
                                if (!KillCounterConfig.allowFriendlyFire) {
                                    return DamageDecision.REFUSE;
                                }
                            }
                        }
                    }
                }
            }
        }

        return new DamageDecision(true, originalDamage * getMaxDamageMultiplier(plan.regions()));
    }

    public static LivingEntity attackerFor(DamageSource source) {
        return source.getEntity() instanceof LivingEntity living ? living :
                source.getDirectEntity() instanceof LivingEntity living ? living : null;
    }

    private static float getMaxDamageMultiplier(List<HitboxEntity.Region> regions) {
        if (regions.isEmpty()) return 1f;

        float maxDamageMultiplier = 1f;
        for (var region : regions) {
            var multiplier = getDamageMultiplier(region);
            if (multiplier > maxDamageMultiplier) {
                maxDamageMultiplier = multiplier;
            }
        }

        return maxDamageMultiplier;
    }
    private static float getDamageMultiplier(HitboxEntity.Region region) {
        int index = region.ordinal();

        if (index >= hitboxDamageMultipliers.size()) {
            return 1.0f;
        }

        float multiplier = hitboxDamageMultipliers.get(index);

        if (!Float.isFinite(multiplier) || multiplier < 0.0f) {
            return 1.0f;
        }

        return multiplier;
    }

    public record DamageDecision(
            boolean allowed,
            float finalDamage
    ) {
        public static final DamageDecision REFUSE = new DamageDecision(false, 0);

        @Override
        public @NotNull String toString() {
            return "KCDamageDecision[allowed="+allowed+",finalDamage="+finalDamage+"]";
        }
    }
}
