package io.github.vickye2.kcounter.mixins;

import io.github.vickye2.kcounter.player.DelegatedHitboxDamageSource;
import net.minecraft.world.damagesource.DamageSource;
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
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void allowOnlyHitboxDamage(DamageSource src, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (src instanceof DelegatedHitboxDamageSource) {
            return;
        }
        cir.setReturnValue(false);
    }
}