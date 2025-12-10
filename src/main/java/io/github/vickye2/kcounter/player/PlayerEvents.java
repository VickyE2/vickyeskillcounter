package io.github.vickye2.kcounter.player;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.handler.KillCamServer;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.AddKillBannerPacket;
import io.github.vickye2.kcounter.network.packets.KillCamPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static io.github.vickye2.kcounter.KillCounterConfig.ticksForKillCamExpire;
import static io.github.vickye2.kcounter.data.Entities.HITBOX;
import static io.github.vickye2.kcounter.player.HitboxRegistry.*;

@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerEvents {
    private static final Logger LOGGER =
            LoggerFactory.getLogger(PlayerEvents.class);

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        attachHitboxes(sp);
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.Clone ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        attachHitboxes(sp);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDies(LivingDeathEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        var info = getAndRemoveFor(sp.getUUID());
        var encounters = getEncountersAndRemoveFor(sp.getUUID());
        ev.setCanceled(true);
        PacketHandler.INSTANCE.send(
                PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> sp),
                new KillCamPacket(sp.getUUID(),
                        ev.getSource().getEntity() != null ?
                                ev.getSource().getEntity().getId() : -555,
                        ticksForKillCamExpire,
                        info, encounters
                )
        );
        KillCamServer.blockRespawn(sp);
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!KillCamServer.isRespawnBlocked(event.getEntity().getUUID())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            HitboxRegistry.resetTick();
        }
    }

    public static void attachHitboxes(ServerPlayer player) {
        LOGGER.info("Attaching hitboxes to player {}", player.getName());
        createHitbox(player, HitboxEntity.Region.HEAD, 0.45f, 0.45f);
        createHitbox(player, HitboxEntity.Region.TORSO, 0.45f, 0.68f);
        createHitbox(player, HitboxEntity.Region.ARM_LEFT, 0.22f, 0.65f);
        createHitbox(player, HitboxEntity.Region.ARM_RIGHT, 0.22f, 0.65f);
        createHitbox(player, HitboxEntity.Region.LEG_LEFT, 0.22f, 0.8f);
        createHitbox(player, HitboxEntity.Region.LEG_RIGHT, 0.22f, 0.8f);
    }

    private static void createHitbox(ServerPlayer player, HitboxEntity.Region region, float width, float height) {
        HitboxEntity hit = HITBOX.get().create(player.level());
        if (hit == null) {
            LOGGER.error("HITBOX.create returned null!");
            return;
        }
        player.level().addFreshEntity(hit);
        hit.init(player, region, width, height);
        hit.setPos(player.getX(), player.getY(), player.getZ());
        LOGGER.info("Adding hitbox at {},{},{} for {}", hit.getX(), hit.getY(), hit.getZ(), player.getName().getString());
    }
}
