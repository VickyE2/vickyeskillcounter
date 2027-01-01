package io.github.vickye2.kcounter.mixins;

import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.player.HitboxEntity;
import io.github.vickye2.kcounter.player.HitboxManager;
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
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.*;

import static net.minecraft.util.Mth.clamp;

@Mixin(Mob.class)
public abstract class MobTargetHitboxMixin {

    private static final Logger LOGGER = LogManager.getLogger();

    @Shadow
    public abstract void setTarget(@Nullable LivingEntity living);

    @Shadow @javax.annotation.Nullable private LivingEntity target;

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void onMobTick(CallbackInfo ci) {
        Mob me = (Mob) (Object) this;
        if (!(this.target instanceof HitboxEntity hitbox)) {
            Mob mob = (Mob) (Object) this;
            LivingEntity current = this.target;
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
                LOGGER.debug("TARGETED: [ {} ]", best.getRegion());
                this.setTarget(best);
            }
        }
        else {
            if (hitbox.getOwner() != null && hitbox.getOwner().isDeadOrDying()) {
                this.target = null;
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
    private static final Set<HitboxEntity.Region> HEAD_GROUP = EnumSet.of(
            HitboxEntity.Region.HEAD
    );

    @Unique
    private static final Set<HitboxEntity.Region> LEG_GROUP = EnumSet.of(
            HitboxEntity.Region.LEG_LEFT,
            HitboxEntity.Region.LEG_RIGHT
    );

    @Unique
    private static final Set<HitboxEntity.Region> TORSO_ARM_GROUP = EnumSet.of(
            HitboxEntity.Region.TORSO,
            HitboxEntity.Region.ARM_LEFT,
            HitboxEntity.Region.ARM_RIGHT
    );

    @Unique
    private HitboxEntity vickyeskillcounter$findBestHitboxOnRay(
            Level level,
            Player player,
            Mob mob
    ) {
        List<HitboxEntity> candidates = HitboxManager.getHitboxesFor(player.getUUID());
        if (candidates.isEmpty()) return null;

        // --------------------------------------------------
        // 1. Determine preferred group using relative height
        // --------------------------------------------------
        double mobHeight = mob.getBbHeight();
        double playerHeight = player.getBbHeight();
        double tolerance = 0.20;

        Set<HitboxEntity.Region> preferredGroup;

        if (mobHeight > playerHeight + tolerance) {
            preferredGroup = HEAD_GROUP;
        } else if (mobHeight < playerHeight - tolerance) {
            preferredGroup = LEG_GROUP;
        } else {
            preferredGroup = TORSO_ARM_GROUP;
        }

        // --------------------------------------------------
        // 2. Filter to the preferred group
        // --------------------------------------------------
        List<HitboxEntity> groupCandidates = new ArrayList<>();
        for (HitboxEntity h : candidates) {
            if (preferredGroup.contains(h.getRegion())) {
                groupCandidates.add(h);
            }
        }

        if (groupCandidates.isEmpty()) return null;
        if (groupCandidates.size() == 1) return groupCandidates.get(0);

        // --------------------------------------------------
        // 3. Weighted selection using enum ordinal -> [0, 1]
        // --------------------------------------------------
        double totalWeight = 0.0;
        for (HitboxEntity h : groupCandidates) {
            double weight = Math.max(0.0, Math.min(1.0, KillCounterConfig.mobHitboxTargetPreference.get(h.getRegion().ordinal())));
            totalWeight += weight;
        }

        // Fallback if all weights in the group are 0
        if (totalWeight <= 0.0) {
            return groupCandidates.get(level.random.nextInt(groupCandidates.size()));
        }

        double roll = level.random.nextDouble() * totalWeight;
        double cumulative = 0.0;

        for (HitboxEntity h : groupCandidates) {
            double weight = Math.max(0.0, Math.min(1.0, KillCounterConfig.mobHitboxTargetPreference.get(h.getRegion().ordinal())));
            cumulative += weight;
            if (roll <= cumulative) {
                return h;
            }
        }

        return groupCandidates.get(groupCandidates.size() - 1);
    }
}