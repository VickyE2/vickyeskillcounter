package io.github.vickye2.kcounter.handler;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.capabilitator.KillCounterProvider;
import io.github.vickye2.kcounter.capabilitator.KillCounterStorage;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.ServerStashes;
import io.github.vickye2.kcounter.network.packets.AddKillBannerPacket;
import io.github.vickye2.kcounter.network.packets.ClearAllStatsPacket;
import io.github.vickye2.kcounter.network.packets.SyncConfigsPacket;
import io.github.vickye2.kcounter.network.packets.SyncTeamPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

import static io.github.vickye2.kcounter.KillCounterConfig.*;
import static io.github.vickye2.kcounter.teams.TeamCommands.getLevelCap;

/**
 * Server-side event handlers for kills/assists/deaths.
 * MUST be registered on the FORGE bus so LivingHurt/LivingDeath fire.
 */
@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EventHandlers {

    static final Logger LOGGER = LoggerFactory.getLogger(EventHandlers.class);
    public static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, "kill_counter");

    // ----- DAMAGE / ASSIST TRACKING -----
    @SubscribeEvent
    public static void onDamageEntity(final LivingHurtEvent event) {
        // run server-side only
        if (event.getEntity().level().isClientSide) return;

        var victim = event.getEntity();
        if (victim == null) return;

        Entity sourceEntity = event.getSource().getEntity();
        if (sourceEntity == null) {
            sourceEntity = event.getSource().getDirectEntity();
        }
        // Assistants must be players, not mobs or projectiles.
        if (!(sourceEntity instanceof ServerPlayer attacker)) return;

        // Build allowed victim types from config (deduplicated)
        Set<Class<? extends LivingEntity>> allowedVictimTypes = buildAllowedTypes();

        // If the victim is not of a type we care about, ignore
        boolean victimAllowed = allowedVictimTypes.stream().anyMatch(cls -> cls.isInstance(victim));
        if (!victimAllowed) {
            LOGGER.debug("This victim type is not allowed [DAMAGE]");
            return;
        }

        // Record damage snapshot for assist tracking
        UUID victimId = victim.getUUID();
        UUID attackerId = attacker.getUUID();

        if (attacker.getUUID().equals(victim.getUUID())) return;

        // Note: AssistTracker should record by victim (so you can lookup assists for a victim on death)
        AssistTracker.addAssist(victimId, attackerId, event.getAmount(), true);
    }

    // ----- DEATH HANDLING: kills, deaths, assists -----
    @SubscribeEvent(
            priority = EventPriority.NORMAL,
            receiveCanceled = true
    )
    public static void onDeathEntity(final LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;

        LivingEntity victim = event.getEntity();

        // Determine the actual living attacker.
        Entity sourceEntity = event.getSource().getEntity();
        Entity directEntity = event.getSource().getDirectEntity();

        LivingEntity killer = sourceEntity instanceof LivingEntity living
                ? living
                : directEntity instanceof LivingEntity living
                  ? living
                  : null;

        // Don't attribute self-inflicted damage as a separate kill.
        if (killer == victim) {
            killer = null;
        }

        UUID killerUUID = killer != null ? killer.getUUID() : null;
        UUID victimUUID = victim.getUUID();

        // Validate victim type.
        Set<Class<? extends LivingEntity>> allowedVictimTypes =
                buildAllowedTypes();

        if (!(victim instanceof Player) &&
                allowedVictimTypes.stream().noneMatch(cls -> cls.isInstance(victim))) {
            AssistTracker.clearVictim(victimUUID);
            LOGGER.debug("This victim type is not allowed [DEATH]");
            return;
        }

        /*
         * Build a clean list:
         * - Never include the victim.
         * - Never include the final killer.
         * - Remove duplicates.
         *
         * The damage handler now records only ServerPlayer attackers.
         */
        List<UUID> assistants = AssistTracker.getAssistsOn(victimUUID)
                .stream()
                .filter(Objects::nonNull)
                .filter(id -> !id.equals(victimUUID))
                .filter(id -> !Objects.equals(id, killerUUID))
                .distinct()
                .toList();

        // Award assists.
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();

        if (server != null) {
            for (UUID aid : assistants) {
                ServerPlayer assistant =
                        server.getPlayerList().getPlayer(aid);

                if (assistant == null) continue;

                KillCounterStorage assistStorage = getStorageFor(assistant);
                assistStorage.addAssist();
                SyncUtils.syncPlayerStatsToAll(assistant);
            }
        }

        // Award player kills.
        if (killer instanceof ServerPlayer killerPlayer) {
            KillCounterStorage killerStorage = getStorageFor(killerPlayer);
            killerStorage.addKill();

            LOGGER.debug(
                    "Added kill to player {}",
                    killerPlayer.getScoreboardName()
            );

            SyncUtils.onStatsChanged(killerPlayer);
        }

        // Award player deaths.
        if (victim instanceof ServerPlayer victimPlayer) {
            KillCounterStorage victimStorage = getStorageFor(victimPlayer);
            victimStorage.addDeath();

            LOGGER.debug(
                    "Added death to player {}, {}",
                    victimPlayer.getScoreboardName(),
                    victimStorage.getDeaths()
            );

            if (KillCounterConfig.resetOnDeath) {
                victimStorage.resetAll();
            }

            SyncUtils.onStatsChanged(victimPlayer);
        }

        // Broadcast using the resolved killer and filtered assistants.
        if (killer != null) {
            maybeBroadcastKill(killer, victim, assistants);
        }

        AssistTracker.clearVictim(victimUUID);
    }

    // Build the set of allowed victim classes (deduplicated)
    private static Set<Class<? extends LivingEntity>> buildAllowedTypes() {
        if (killCountTypes == null) return Set.of(); // safeguard

        return killCountTypes.stream()
                .map(type -> switch (type) {
                    case ANIMALS -> Animal.class;
                    case BOSSES, MOBS -> Monster.class;
                    case PLAYERS -> Player.class;
                })
                .collect(Collectors.toSet());
    }

    // Safe capability access by ServerPlayer
    @NotNull
    public static KillCounterStorage getStorageFor(ServerPlayer player) {
        Objects.requireNonNull(player, "Requested storage for a null player");

        return player.getCapability(KillCounterProvider.KDAT_CAPABILITY)
                .orElseGet(() -> ServerStashes.POST_MORTAL_KCS.get(player.getUUID().toString()));
    }

    // Overload: get storage by UUID (returns null if player not online or capability missing)
    public static KillCounterStorage getStorageFor(UUID playerId) {
        if (playerId == null) return null;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            ServerPlayer p = server.getPlayerList().getPlayer(playerId);
            if (p == null) return null;
            return getStorageFor(p);
        }
        return null;
    }

    private static AddKillBannerPacket createKillBanner(
            LivingEntity killer,
            LivingEntity victim,
            List<UUID> assists
    ) {
        boolean victimIsMob = !(victim instanceof Player);
        boolean killerIsMob = !(killer instanceof Player);

        String entityName = killer instanceof Mob mob
                ? mob.getName().getString()
                : victim instanceof Mob mob
                  ? mob.getName().getString()
                  : "???";

        return new AddKillBannerPacket(
                victim.getId(),
                killer.getId(),
                killer.getMainHandItem(),
                assists,
                victimIsMob,
                killerIsMob,
                entityName
        );
    }

    // Broadcast helper (example, respects config)
    private static void maybeBroadcastKill(LivingEntity killer, LivingEntity victim, List<UUID> assists) {
        switch (KillCounterConfig.broadcastKills) {
            case ALL -> {
                PacketHandler.INSTANCE.send(
                        PacketDistributor.ALL.noArg(),
                        createKillBanner(killer, victim, assists)
                );
            }
            case SELF -> {
                if (killer instanceof ServerPlayer sp) {
                    PacketHandler.INSTANCE.send(
                            PacketDistributor.PLAYER.with(() -> sp),
                            createKillBanner(killer, victim, assists)
                    );
                }
            }
            case INVOLVED -> {
                List<Connection> spL = new ArrayList<>();
                if (killer instanceof ServerPlayer sp)
                    spL.add(sp.connection.connection);
                if (victim instanceof ServerPlayer sp)
                    spL.add(sp.connection.connection);
                assists.forEach(uuid -> {
                    MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                    if (server != null) {
                        var playerPossible =
                                server.getPlayerList().getPlayer(uuid);
                        if (playerPossible != null)
                            spL.add(playerPossible.connection.connection);
                    }
                });
                PacketHandler.INSTANCE.send(
                        PacketDistributor.NMLIST.with(() -> spL),
                        createKillBanner(killer, victim, assists)
                );
            }
            case NONE -> {}
        }
    }

    @SubscribeEvent
    public void onChatMessage(ClientChatReceivedEvent event) {
        String message = event.getMessage().getString();
        if (message.startsWith("[someverytoughimagekey]")) {
            // Custom logic to render image instead of plain text
            renderImageInChat(ResourceLocation.parse(message.replace("[someverytoughimagekey]", "")));
            event.setCanceled(true); // prevent normal text display
        }
    }

    private void renderImageInChat(ResourceLocation rl) {
        try {
            // Request the texture resource from MC’s resource manager
            Resource resource = Minecraft.getInstance()
                    .getResourceManager()
                    .getResource(rl)
                    .orElse(null);

            if (resource == null) {
                Minecraft.getInstance().gui.getChat().addMessage(Component.literal("Missing texture: " + rl));
                return;
            }

            // Read as NativeImage (supports PNG with transparency)
            NativeImage img = NativeImage.read(resource.open());

            for (int y = 0; y < img.getHeight(); y++) {
                MutableComponent line = Component.literal("");
                for (int x = 0; x < img.getWidth(); x++) {
                    int pixel = img.getPixelRGBA(x, y);

                    // Simple transparency skip (optional)
                    int alpha = (pixel >> 24) & 0xFF;
                    if (alpha < 20) {
                        line.append(" ");
                        continue;
                    }

                    TextColor color = TextColor.fromRgb(pixel & 0xFFFFFF);
                    line.append(Component.literal("█").withStyle(style -> style.withColor(color)));
                }
                Minecraft.getInstance().gui.getChat().addMessage(line);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> sp),
                new ClearAllStatsPacket());
        PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> sp),
                new SyncTeamPacket(getLevelCap(sp).getTeams()));
        PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> sp),
                new SyncConfigsPacket(waitForUserIntervention, dimBeforeSwitchingCamera,
                        dimTimeTicks, spectateLineUpOnKillCam));
        SyncUtils.syncAllToPlayer(sp);
        SyncUtils.onStatsChanged(sp);
    }

    @SubscribeEvent
    public static void onAttachCapabilitiesPlayer(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof Player player)) return;
        if (player.level().isClientSide()) return;

        event.addCapability(ID, new KillCounterProvider());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return;
        LOGGER.debug("STASH keys before remove: {} - {}", ServerStashes.POST_MORTAL_KCS.keySet(), event.getOriginal().getUUID());
        KillCounterStorage stash = ServerStashes.POST_MORTAL_KCS.remove(event.getOriginal().getUUID().toString());

        if (stash != null) {
            LOGGER.debug("Restoring kill counter from STASH for {}", event.getOriginal().getName().getString());

            event.getEntity().getCapability(KillCounterProvider.KDAT_CAPABILITY).ifPresent(newStore -> {
                newStore.updateFrom(stash);
                LOGGER.debug("Restored kill counter from old player on death: {}", stash);
            });
        }
        else if (event.getOriginal().getPersistentData().contains(
                "KDAT_CAPABILITY",
                Tag.TAG_COMPOUND
        )) {

            CompoundTag presDt = event.getOriginal().getPersistentData().getCompound("KDAT_CAPABILITY");

            event.getEntity()
                    .getCapability(KillCounterProvider.KDAT_CAPABILITY)
                    .ifPresent(store -> {
                        store.loadNBT(presDt);
                        LOGGER.debug("Restored kill counter from PERSISTENT: {}", presDt);
                    });

        }
        else {
            LOGGER.warn(
                    "No saved kill counter data found for {}",
                    event.getOriginal().getUUID()
            );
        }
    }
}
