package io.github.vickye2.kcounter.data;

import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import static io.github.vickye2.kcounter.KillCounter.MODID;

public class Entities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    public static final RegistryObject<EntityType<HitboxEntity>> HITBOX =
            ENTITY_TYPES.register("kc_hitbox", () ->
                    EntityType.Builder.of(HitboxEntity::new, MobCategory.MISC)
                            .updateInterval(1)
                            .sized(0.1F, 0.1F) // you change this per hitbox
                            .clientTrackingRange(65)
                            .noSave()
                            .noSummon()
                            .build("kc_hitbox")
            );

    public static AttributeSupplier registerAttributes() {
        AttributeSupplier.Builder builder = LivingEntity.createLivingAttributes();
        builder.add(Attributes.MAX_HEALTH, 1.0D);
        builder.add(Attributes.MOVEMENT_SPEED, 0.0D);
        return builder.build();
    }
}
