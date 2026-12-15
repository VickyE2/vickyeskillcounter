package io.github.vickye2.kcounter.mixins;

import io.github.vickye2.kcounter.player.DelegatedHitboxDamageSource;
import io.github.vickye2.kcounter.player.HitboxEntity;
import io.github.vickye2.kcounter.player.HitboxRegistry;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerHitboxMixin {

    @Inject(
            method = "hurt",
            at = @At("HEAD"),
            cancellable = true
    )
    private void allowOnlyHitboxDamage(
            DamageSource src,
            float amount,
            CallbackInfoReturnable<Boolean> cir
    ) {
        Player player = (Player) (Object) this;

        // Already delegated by the hitbox system.
        if (src instanceof DelegatedHitboxDamageSource) {
            return;
        }

        if (player.level().isClientSide) {
            cir.setReturnValue(false);
            return;
        }

        // Preserve vanilla forced elimination.
        if (src.is(DamageTypes.GENERIC_KILL)) {
            HitboxRegistry.recordForcedDeath(player, src);
            return;
        }

        // Falling damage affects both legs.
        if (src.is(DamageTypes.FALL)) {
            HitboxRegistry.routeEnvironmentalDamage(
                    player,
                    src,
                    amount,
                    HitboxEntity.Region.LEG_LEFT,
                    HitboxEntity.Region.LEG_RIGHT
            );

            cir.setReturnValue(true);
            return;
        }

        // Drowning.
        if (src.is(DamageTypes.DROWN)) {
            HitboxRegistry.routeEnvironmentalDamage(
                    player,
                    src,
                    amount,
                    HitboxEntity.Region.HEAD
            );

            cir.setReturnValue(true);
            return;
        }

        // Fire and lava.
        if (src.is(DamageTypes.ON_FIRE)
                || src.is(DamageTypes.IN_FIRE)
                || src.is(DamageTypes.LAVA)) {

            HitboxRegistry.routeEnvironmentalDamage(
                    player,
                    src,
                    amount,
                    HitboxEntity.Region.TORSO,
                    HitboxEntity.Region.LEG_LEFT,
                    HitboxEntity.Region.LEG_RIGHT
            );

            cir.setReturnValue(true);
            return;
        }

        // Other vanilla damage is currently disabled.
        cir.setReturnValue(false);
    }
}