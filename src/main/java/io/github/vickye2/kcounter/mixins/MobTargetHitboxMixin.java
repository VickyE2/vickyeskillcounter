package io.github.vickye2.kcounter.mixins;

import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

@Mixin(Mob.class)
public abstract class MobTargetHitboxMixin {

    @Shadow
    public abstract void setTarget(@Nullable LivingEntity living);

    @Shadow public abstract @Nullable LivingEntity getTarget();

    @Shadow @javax.annotation.Nullable private LivingEntity target;

    @Shadow @Final public GoalSelector targetSelector;

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void onMobTick(CallbackInfo ci) {
        Mob me = (Mob) (Object) this;
        if (!(this.target instanceof HitboxEntity)) {
            Mob mob = (Mob) (Object) this;
            LivingEntity current = mob.getTarget();
            if (!(current instanceof Player targetPlayer)) return;

            // Only try to swap when player is targetable by normal AI (LOS, distance, etc.)
            double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
            Vec3 eye = mob.getEyePosition(1.0F);
            Vec3 look = mob.getViewVector(1.0F);
            Vec3 end = eye.add(look.scale(range));

            // if (targetSelector.getAvailableGoals().stream().filter(it -> it.getFlags().contains(Goal.Flag.TARGET) && it.))
            // targetSelector.addGoal(2,
            //         new NearestAttackableTargetGoal<>(mob, HitboxEntity.class, true));

            HitboxEntity best = vickyeskillcounter$findBestHitboxOnRay(mob.level(), targetPlayer, eye, end, mob);
            if (best != null) {
                System.out.println("TARGETED: [ " + best.getRegion() + " ]");
                this.setTarget(best);
            }
        }

        if (this.target != null) {
            AttributeInstance inst = me.getAttribute(Attributes.FOLLOW_RANGE);
            double followRange = (inst != null) ? inst.getValue() : 0.0;
            if (this.target.position().distanceTo(me.position()) > followRange)
                this.target = null;
        }
    }

    @Unique
    private HitboxEntity vickyeskillcounter$findBestHitboxOnRay(Level level, Player player, Vec3 start, Vec3 end, Mob mob) {
        // search radius around the player for hitboxes
        double searchRadius = Math.max(2.0, mob.getBbWidth() + 1.0);
        AABB searchBox = player.getBoundingBox().inflate(mob.getAttributeValue(Attributes.FOLLOW_RANGE)).inflate(searchRadius);

        List<HitboxEntity> candidates = level.getEntitiesOfClass(HitboxEntity.class,
                searchBox, h -> h.getOwner() != null && h.getOwner().getUUID().equals(player.getUUID()));

        if (candidates.isEmpty()) return null;

        // prefer torso immediately (keep your old behavior)
        for (HitboxEntity h : candidates) {
            Optional<Vec3> hit = h.getBoundingBox().clip(start, end);
            if (hit.isPresent() && h.getRegion() == HitboxEntity.Region.TORSO) return h;
        }

        // config: list of weights indexed by Region.ordinal()
        List<Float> prefs = io.github.vickye2.kcounter.KillCounterConfig.mobHitboxTargetPreference;
        // safe fallback if config missing/short
        float defaultPref = 0.5f;

        HitboxEntity best = null;
        double bestScore = -Double.MAX_VALUE;
        HitboxEntity nearest = null;
        double bestDistSq = Double.MAX_VALUE;

        // approximate melee reach (tweakable). We'll base on mob size with a baseline.
        double meleeReach = 2.0 + mob.getBbWidth(); // tweak per mob type if desired
        double meleeReachSq = meleeReach * meleeReach;

        double eyeY = mob.getEyeY();
        for (HitboxEntity h : candidates) {
            Optional<Vec3> hitOpt = h.getBoundingBox().clip(start, end);
            if (hitOpt.isEmpty()) continue;
            Vec3 hitPoint = hitOpt.get();

            // EXACT distance (from mob eye to the hit point)
            double distSq = start.distanceToSqr(hitPoint); // start == mob eye position passed in
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                nearest = h;
            }

            // region preference weight
            int idx = Math.max(0, Math.min(prefs.size()-1, h.getRegion().ordinal()));
            float pref = prefs.size() > idx ? prefs.get(idx) : defaultPref;

            // is the hitpoint roughly within attack reach?
            boolean withinMelee = distSq <= meleeReachSq;

            // vertical penalty: how far above/below the mob eye is the hit?
            double verticalDelta = hitPoint.y - eyeY;
            // allow small upward reach depending on mob; giants like spiders might have more — tweak as needed
            final double maxUp = 1.0;   // how far upward the mob can comfortably reach
            final double maxDown = 1.5; // how far down it can reach (for short mobs)
            double verticalPenalty = 0.0;
            if (verticalDelta > maxUp) {
                verticalPenalty = (verticalDelta - maxUp) / 2.0; // grow penalty with height
            } else if (verticalDelta < -maxDown) {
                verticalPenalty = (-verticalDelta - maxDown) / 2.0; // penalty for far below
            }
            verticalPenalty = Math.min(1.0, Math.max(0.0, verticalPenalty)); // clamp 0..1

            // score formula: preference scaled by reachability, distance, and vertical penalty
            double reachFactor = withinMelee ? 1.0 : 0.2; // unreachable but visible still gets small chance
            double distanceFactor = 1.0 / (1.0 + distSq); // closer gets larger factor
            double score = pref * reachFactor * distanceFactor * (1.0 - verticalPenalty);

            // small tie-breaker bias favoring nearer
            score -= distSq * 1e-6;

            if (score > bestScore) {
                bestScore = score;
                best = h;
            }
        }

        // if best is unreachable (small score) but nearest exists, fall back to nearest reachable candidate
        if (best == null && nearest != null) return nearest;
        return best;
    }
}