package io.github.vickye2.kcounter.teams;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static io.github.vickye2.kcounter.KillCounterConfig.allowFriendlyFire;

@Mod.EventBusSubscriber(modid = io.github.vickye2.kcounter.KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TeamEvents {
    @SubscribeEvent
    public static void onEntityHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide) return;

        LivingEntity target = event.getEntity();
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) return;

        // only apply for player vs player (adjust if you want mob teams)
        if (!(attacker instanceof Player attackerPlayer)) return;
        if (!(target instanceof Player targetPlayer)) return;

        ServerPlayer attackerSP = (ServerPlayer) attackerPlayer;
        ServerPlayer targetSP = (ServerPlayer) targetPlayer;

        var capOpt = attackerSP.level().getCapability(TeamCapabilityRegistration.TEAM_CAP);
        capOpt.ifPresent(cap -> {
            var attackerTeam = cap.getTeamForPlayer(attackerSP.getUUID());
            var targetTeam = cap.getTeamForPlayer(targetSP.getUUID());

            if (attackerTeam.isPresent() && targetTeam.isPresent() && attackerTeam.get().getId().equals(targetTeam.get().getId())) {
                // same team
                if (!attackerTeam.get().isFriendlyFire() && !allowFriendlyFire) {
                    event.setCanceled(true);
                }
            }
        });
    }
}