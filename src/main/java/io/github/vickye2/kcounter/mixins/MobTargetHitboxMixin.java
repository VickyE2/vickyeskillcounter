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

import static net.minecraft.util.Mth.clamp;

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

            HitboxEntity best = vickyeskillcounter$findBestHitboxOnRay(mob.level(), targetPlayer, mob);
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
    private HitboxEntity vickyeskillcounter$findBestHitboxOnRay(
            Level level,
            Player player,
            Mob mob
    ) {
        double searchRadius = Math.max(2.0, mob.getBbWidth() + 1.0);

        AABB searchBox = player.getBoundingBox()
                .inflate(mob.getAttributeValue(Attributes.FOLLOW_RANGE))
                .inflate(searchRadius);

        List<HitboxEntity> candidates = level.getEntitiesOfClass(
                HitboxEntity.class,
                searchBox,
                h -> h.getOwner() != null
                        && h.getOwner().getUUID().equals(player.getUUID())
        );

        if (candidates.isEmpty()) return null;

        // --------------------------------------------------
        // 1. Determine preferred regions using relative height
        // --------------------------------------------------

        double mobHeight = mob.getBbHeight();
        double playerHeight = player.getBbHeight();

        // Tolerance prevents tiny height differences from changing targeting.
        double tolerance = 0.20;

        List<HitboxEntity.Region> preferredRegions;

        if (mobHeight > playerHeight + tolerance) {
            // Taller mobs prefer the head.
            preferredRegions = List.of(
                    HitboxEntity.Region.HEAD
            );

        } else if (mobHeight < playerHeight - tolerance) {
            // Shorter mobs prefer the legs.
            preferredRegions = List.of(
                    HitboxEntity.Region.LEG_LEFT,
                    HitboxEntity.Region.LEG_RIGHT
            );

        } else {
            // Equal-height mobs prefer torso and arms.
            preferredRegions = List.of(
                    HitboxEntity.Region.TORSO,
                    HitboxEntity.Region.ARM_LEFT,
                    HitboxEntity.Region.ARM_RIGHT
            );
        }

        // --------------------------------------------------
        // 2. Find ray-intersecting candidates
        // --------------------------------------------------

        HitboxEntity best = null;
        double bestScore = -Double.MAX_VALUE;

        for (HitboxEntity h : candidates) {

            if (!preferredRegions.contains(h.getRegion())) continue;

            // --------------------------------------------------
            // 3. Region preference
            // --------------------------------------------------

            int regionPriority = preferredRegions.indexOf(h.getRegion());

            // Preferred regions receive higher scores.
            // Other regions remain valid fallback targets.
            double regionScore;

            if (regionPriority >= 0) {
                regionScore = 1.0 - (regionPriority * 0.15);
            } else {
                regionScore = 0.25;
            }

            // --------------------------------------------------
            // 6. Final score
            // --------------------------------------------------

            double score = regionScore;

            if (score > bestScore) {
                bestScore = score;
                best = h;
            }
        }

        return best;
    }

}