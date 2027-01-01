package io.github.vickye2.kcounter.player;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.capabilitator.KillCounterProvider;
import io.github.vickye2.kcounter.damage.DamageTicket;
import io.github.vickye2.kcounter.damage.DamageTracker;
import io.github.vickye2.kcounter.handler.KillCamServer;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.ServerStashes;
import io.github.vickye2.kcounter.network.packets.KillCamPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static io.github.vickye2.kcounter.KillCounterConfig.ticksForKillCamExpire;
import static io.github.vickye2.kcounter.damage.DamageRouter.TRACKER;

@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerEvents {
    private static final Logger LOGGER =
            LoggerFactory.getLogger(PlayerEvents.class);

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        attachHitboxes(sp);
        KillCamServer.initiatePlayer(sp.getUUID());
    }

    @SubscribeEvent(
            priority = EventPriority.LOWEST,
            receiveCanceled = true
    )
    public static void onPlayerDies(LivingDeathEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;

        // Save capability BEFORE cancelling the death event.
        saveKillCounter(sp);

        if (ev.getSource() instanceof DelegatedHitboxDamageSource delegated) {
            DamageTicket ticket = delegated.getTicket();

            if (ticket != null) {
                DamageTracker.INSTANCE.finish(
                        ticket,
                        DamageTicket.DamageState.LETHAL
                );
            }
        }

        TRACKER.finishLastProcessing(
                sp.getUUID(),
                DamageTicket.DamageState.APPLIED
        );

        var info = DamageTracker.INSTANCE.getAndScheduleRemoveFor(sp.getUUID());

        ev.setCanceled(true);

        KillCamServer.startKillCam(sp);
        PacketHandler.INSTANCE.send(
                PacketDistributor.PLAYER.with(() -> sp),
                new KillCamPacket(
                        sp.getUUID(),
                        ev.getSource().getEntity() != null
                                ? ev.getSource().getEntity().getId()
                                : ev.getSource().getDirectEntity() != null
                                    ? ev.getSource().getDirectEntity().getId()
                                    : -555,
                        ticksForKillCamExpire,
                        info
                )
        );
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        // if (!KillCamServer.isRespawnBlocked(event.getEntity().getUUID())) {
        //     event.setCanceled(true);
        //     return;
        // }
        attachHitboxes(sp);
        KillCamServer.initiatePlayer(sp.getUUID());
    }

    public static void attachHitboxes(ServerPlayer player) {
        LOGGER.info("Attaching hitboxes to player {}", player.getName());
        HitboxManager.ensureAttached(player);
    }

    private static void saveKillCounter(ServerPlayer player) {
        player.getCapability(KillCounterProvider.KDAT_CAPABILITY)
                .ifPresent(store -> {
                    CompoundTag nbt = store.saveNBT();

                    String uuid = player.getUUID().toString();

                    ServerStashes.POST_MORTAL_KCS.put(uuid, store);

                    player.getPersistentData().put(
                            "KDAT_CAPABILITY",
                            nbt.copy()
                    );

                    LOGGER.debug(
                            "Saved kill counter for {} - {}",
                            player.getName().getString(),
                            nbt
                    );
                });
    }
}
