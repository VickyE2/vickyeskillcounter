package io.github.vickye2.kcounter.player;

import io.github.vickye2.kcounter.damage.DamageTicket;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DelegatedHitboxDamageSource extends DamageSource {

    private final DamageSource original;
    public static final String HITBOX_KEY = "delegated_hitbox";
    private final @Nullable DamageTicket ticket;

    public static DelegatedHitboxDamageSource createFrom(DamageSource original) {
        if (original instanceof DelegatedHitboxDamageSource) {
            throw new IllegalStateException("Cannot delegate an already delegated damage source.");
        }

        return new DelegatedHitboxDamageSource(original, null);
    }

    public static DelegatedHitboxDamageSource createFrom(DamageSource original, DamageTicket ticket) {
        if (original instanceof DelegatedHitboxDamageSource) {
            throw new IllegalStateException("Cannot delegate an already delegated damage source.");
        }

        return new DelegatedHitboxDamageSource(original, ticket);
    }

    private DelegatedHitboxDamageSource(DamageSource original, @Nullable DamageTicket ticket) {
        super(original.typeHolder());
        this.original = original;
        this.ticket = ticket;
    }

    public @Nullable DamageTicket getTicket() {
        return ticket;
    }

    public DamageSource getOriginal() {
        return original;
    }

    @Override
    public boolean isIndirect() {
        return original.isIndirect();
    }

    @Override
    public boolean is(@NotNull TagKey<DamageType> p_270890_) {
        return original.is(p_270890_);
    }

    @Override
    public @NotNull String getMsgId() {
        return HITBOX_KEY;
    }

    @Override
    public boolean isCreativePlayer() {
        return original.isCreativePlayer();
    }

    @Override
    public @NotNull Component getLocalizedDeathMessage(@NotNull LivingEntity p_19343_) {
        return original.getLocalizedDeathMessage(p_19343_);
    }

    @Override
    public @Nullable Vec3 sourcePositionRaw() {
        return original.sourcePositionRaw();
    }

    @Override
    public float getFoodExhaustion() {
        return original.getFoodExhaustion();
    }

    @Override
    public boolean is(@NotNull ResourceKey<DamageType> p_276108_) {
        return original.is(p_276108_);
    }

    @Override
    public @NotNull Holder<DamageType> typeHolder() {
        return original.typeHolder();
    }

    @Override
    public @NotNull DamageType type() {
        return original.type();
    }

    @Override
    public boolean scalesWithDifficulty() {
        return original.scalesWithDifficulty();
    }

    @Override
    public Vec3 getSourcePosition() {
        return original.getSourcePosition();
    }

    @Override
    public Entity getEntity() {
        return original.getEntity();
    }

    @Override
    public Entity getDirectEntity() {
        return original.getDirectEntity();
    }

}
