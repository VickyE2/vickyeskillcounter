package io.github.vickye2.kcounter.handler;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.capabilitator.KillCounterProvider;
import io.github.vickye2.kcounter.capabilitator.KillCounterStorage;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.SyncTeamPacket;
import io.github.vickye2.kcounter.teams.LevelTeamCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static io.github.vickye2.kcounter.KillCounterConfig.killCountTypes;
import static io.github.vickye2.kcounter.teams.TeamCommands.getLevelCap;

/**
 * Server-side event handlers for kills/assists/deaths.
 * MUST be registered on the FORGE bus so LivingHurt/LivingDeath fire.
 */
@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EventHandlers {

    // ----- DAMAGE / ASSIST TRACKING -----
    @SubscribeEvent
    public static void onDamageEntity(final LivingHurtEvent event) {
        // run server-side only
        if (event.getEntity().level().isClientSide) return;

        var victim = event.getEntity();
        if (victim == null) return;

        var causer = event.getSource().getEntity();
        if (!(causer instanceof LivingEntity attackerEntity)) return;

        // Build allowed victim types from config (deduplicated)
        Set<Class<? extends LivingEntity>> allowedVictimTypes = buildAllowedTypes();

        // If the victim is not of a type we care about, ignore
        boolean victimAllowed = allowedVictimTypes.stream().anyMatch(cls -> cls.isInstance(victim));
        if (!victimAllowed) return;

        // Record damage snapshot for assist tracking
        UUID victimId = victim.getUUID();
        UUID attackerId = attackerEntity.getUUID();
        boolean attackerIsPlayer = attackerEntity instanceof Player;

        // Note: AssistTracker should record by victim (so you can lookup assists for a victim on death)
        AssistTracker.addAssist(victimId, attackerId, event.getAmount(), attackerIsPlayer);
    }

    // ----- DEATH HANDLING: kills, deaths, assists -----
    @SubscribeEvent
    public static void onDeathEntity(final LivingDeathEvent event) {
        // server-side only
        if (event.getEntity().level().isClientSide) return;

        LivingEntity victim = event.getEntity();
        if (victim == null) return;

        var rawKiller = event.getSource().getEntity();

        // build allowed victim types once
        Set<Class<? extends LivingEntity>> allowedVictimTypes = buildAllowedTypes();
        if (!(victim instanceof Player) && !allowedVictimTypes.stream().noneMatch(cls -> cls.isInstance(victim))) {
            AssistTracker.clearVictim(victim.getUUID());
            return;
        }

        // If killer is a player -> credit kill
        if (rawKiller instanceof ServerPlayer killerPlayer) {
            KillCounterStorage killerStorage = getStorageFor(killerPlayer);
            killerStorage.addKill();
            // sync networking / broadcast handled elsewhere (call sync/broadcast helper)
            SyncUtils.onStatsChanged(killerPlayer);
            maybeBroadcastKill(killerPlayer);
        }

        // If victim is a player -> credit death to that player's storage
        if (victim instanceof ServerPlayer victimPlayer) {
            KillCounterStorage victimStorage = getStorageFor(victimPlayer);
            victimStorage.addDeath();
            if (KillCounterConfig.resetOnDeath) {
                victimStorage.resetAll();
            }
            SyncUtils.onStatsChanged(victimPlayer);
        }

        UUID killerUUID = (rawKiller instanceof LivingEntity ka) ? ka.getUUID() : null;
        Set<UUID> assistants = AssistTracker.getAssistsOn(victim.getUUID());

        for (UUID aid : assistants) {
            // don't credit the killer as an assist
            if (killerUUID != null && killerUUID.equals(aid)) continue;

            KillCounterStorage assistStorage = getStorageFor(aid);
            if (assistStorage != null) {
                assistStorage.addAssist();
                ServerPlayer p = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(aid);
                if (p != null) SyncUtils.syncPlayerStatsToAll(p);
            }
        }

        // cleanup victim snapshots
        AssistTracker.clearVictim(victim.getUUID());
    }

    // Build the set of allowed victim classes (deduplicated)
    private static Set<Class<? extends LivingEntity>> buildAllowedTypes() {
        if (killCountTypes == null) return Set.of(); // safe guard

        return killCountTypes.stream()
                .map(type -> switch (type) {
                    case ANIMALS -> Animal.class;
                    case BOSSES, MOBS -> Monster.class;
                    case PLAYERS -> Player.class;
                })
                .collect(Collectors.toSet());
    }

    // Safe capability access by ServerPlayer
    public static KillCounterStorage getStorageFor(ServerPlayer player) {
        if (player == null) return null;
        return player.getCapability(KillCounterProvider.KDAT_CAPABILITY).orElse(null);
    }

    // Overload: get storage by UUID (returns null if player not online or capability missing)
    public static KillCounterStorage getStorageFor(UUID playerId) {
        if (playerId == null) return null;
        ServerPlayer p = ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(playerId);
        if (p == null) return null;
        return getStorageFor(p);
    }

    // Broadcast helper (example, respects config)
    private static void maybeBroadcastKill(ServerPlayer killer) {
        switch (KillCounterConfig.broadcastKills) {
            case ALL -> {
                var msg = net.minecraft.network.chat.Component.literal(
                        killer.getScoreboardName() + " reached " + Objects.requireNonNull(getStorageFor(killer)).getKills() + " kills!");
                ServerLifecycleHooks.getCurrentServer().getPlayerList().broadcastSystemMessage(msg, false);
            }
            case SELF -> {
                // Optionally message the killer only (or do nothing)
            }
            case INVOLVED, NONE -> {
                // implement other modes as desired
            }
        }
    }

    @SubscribeEvent
    public void onChatMessage(ClientChatReceivedEvent event) {
        String message = event.getMessage().getString();
        if (message.startsWith("[someverytoughimagekey]")) {
            // Custom logic to render image instead of plain text
            renderImageInChat(new ResourceLocation(message.replace("[someverytoughimagekey]", "")));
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
                new SyncTeamPacket(getLevelCap(sp).getTeams()));
        SyncUtils.syncAllToPlayer(sp);
        SyncUtils.onStatsChanged(sp);
    }

    @SubscribeEvent
    public static void onAttachCapabilitiesPlayer(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof Player player)) return;

        KillCounterProvider provider = new KillCounterProvider();
        event.addCapability(ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, "k_d_a_counter"), provider);
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        event.getOriginal().getCapability(KillCounterProvider.KDAT_CAPABILITY).ifPresent(oldStore -> {
            CompoundTag nbt = oldStore.saveNBT();
            if (event.getEntity().getCapability(KillCounterProvider.KDAT_CAPABILITY).isPresent()) {
                event.getEntity().getCapability(KillCounterProvider.KDAT_CAPABILITY).ifPresent(newStore -> newStore.loadNBT(nbt));
            } else {
                event.getEntity().getPersistentData().put("k_d_a_counter_saved", nbt);
            }
        });
    }
}
