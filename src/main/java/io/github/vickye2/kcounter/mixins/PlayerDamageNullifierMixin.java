package io.github.vickye2.kcounter.mixins;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class PlayerDamageNullifierMixin {

    /**
     * 1. Block ALL damage to real player.
     */
    @Inject(method = "canBeHitByProjectile", at = @At("HEAD"), cancellable = true)
    private void noProjHit(CallbackInfoReturnable<Boolean> cir) {
        Entity e = (Entity) (Object) this;
        if (e instanceof Player) {
            cir.setReturnValue(false);
        }
    }

    // @Inject(method = "getBoundingBox", at = @At("HEAD"), cancellable = true)
    private void noBB(CallbackInfoReturnable<AABB> cir) {
        Entity e = (Entity)(Object)this;
        if (e instanceof Player) {
            cir.setReturnValue(AABB.ofSize(e.position(), 0.01, 0.01, 0.01));
        }
    }

    /**
     * 2. Disable being targeted by melee or mob attacks.
     */
    @Inject(method = "isAttackable", at = @At("HEAD"), cancellable = true)
    private void noAttackable(CallbackInfoReturnable<Boolean> cir) {
        Entity e = (Entity) (Object) this;
        if (e instanceof Player) {
            cir.setReturnValue(false);
        }
    }

    /**
     * 3. Disable old-style interaction attacks.
     */
    @Inject(method = "skipAttackInteraction", at = @At("HEAD"), cancellable = true)
    private void skipAttack(CallbackInfoReturnable<Boolean> cir) {
        Entity e = (Entity) (Object) this;
        if (e instanceof Player) {
            cir.setReturnValue(true);
        }
    }

    /**
     * 5. Disable collision damage + shove physics.
     */
    @Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true)
    private void noCollide(CallbackInfoReturnable<Boolean> cir) {
        Entity e = (Entity) (Object) this;
        if (e instanceof Player) {
            cir.setReturnValue(false);
        }
    }

    /**
     * 6. Disable raytrace selection (can't be picked).
     */
    // @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void noPick(CallbackInfoReturnable<Boolean> cir) {
        Entity e = (Entity) (Object) this;
        if (e instanceof Player) {
            cir.setReturnValue(false);
        }
    }
}
