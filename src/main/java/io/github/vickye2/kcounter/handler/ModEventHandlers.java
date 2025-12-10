package io.github.vickye2.kcounter.handler;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.capabilitator.KillCounterProvider;
import io.github.vickye2.kcounter.capabilitator.KillCounterStorage;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.ServerStashes;
import io.github.vickye2.kcounter.network.packets.ClearAllStatsPacket;
import io.github.vickye2.kcounter.network.packets.SyncTeamPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static io.github.vickye2.kcounter.KillCounterConfig.killCountTypes;
import static io.github.vickye2.kcounter.data.Entities.HITBOX;
import static io.github.vickye2.kcounter.data.Entities.registerAttributes;
import static io.github.vickye2.kcounter.teams.TeamCommands.getLevelCap;

/**
 * Server-side event handlers for mod-bus related things....
 * MUST be registered on the MOD bus so EntityAttributeCreationEvent fire.
 */
@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModEventHandlers {

    @SubscribeEvent
    public static void onAttributeRegister(EntityAttributeCreationEvent e) {
        e.put(HITBOX.get(), registerAttributes());
    }
}
