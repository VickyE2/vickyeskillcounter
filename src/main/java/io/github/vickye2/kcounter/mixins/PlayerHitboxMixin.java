package io.github.vickye2.kcounter.mixins;

import io.github.vickye2.kcounter.damage.DamageClassifier;
import io.github.vickye2.kcounter.damage.DamageRouter;
import io.github.vickye2.kcounter.player.DelegatedHitboxDamageSource;
import io.github.vickye2.kcounter.player.HitboxManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerHitboxMixin {
    @Unique
    private static final Logger vickyeskillcounter$LOGGER = LogManager.getLogger();

    @Inject(
            method = "hurt",
            at = @At("HEAD"),
            cancellable = true
    )
    private void routePlayerDamage(
            DamageSource source,
            float amount,
            CallbackInfoReturnable<Boolean> cir
    ) {
        Player player = (Player) (Object) this;

        // Delegated damage must reach vanilla.
        if (source instanceof DelegatedHitboxDamageSource) {
            return;
        }

        if (player.level().isClientSide) {
            cir.setReturnValue(false);
            return;
        }

        vickyeskillcounter$LOGGER.debug("[HitboxMixins] Received damage on player {} amount {}", source.type(), amount);

        DamageClassifier.DamagePlan plan =
                DamageRouter.CLASSIFIER.classify(
                        player,
                        source,
                        null
                );

        vickyeskillcounter$LOGGER.debug("Plan received {}", plan);

        // Vanilla is responsible for this damage.
        if (plan.route() == DamageClassifier.DamageRoute.PLAYER_VANILLA) {
            HitboxManager.handleEnvironmentalEffect(
                    player,
                    source,
                    plan
            );
        }

        // Everything else goes through the custom router.
        boolean accepted = DamageRouter.route(
                player,
                source,
                amount,
                plan
        );

        vickyeskillcounter$LOGGER.debug("[HitboxMixins] Routed? {}", accepted);

        cir.setReturnValue(accepted);
    }
}