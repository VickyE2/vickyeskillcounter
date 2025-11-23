package io.github.vickye2.kcounter.teams;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.vickye2.kcounter.client.ClientStatsCache;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.SyncTeamPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.command.EnumArgument;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber(modid = io.github.vickye2.kcounter.KillCounter.MODID)
public class TeamCommands {
    public enum AvaIco {
        RED_FOX("textures/team_logos/red_fox.png"),
        CREEPERS("textures/team_logos/creepers.png"),
        VAMPS("textures/team_logos/vamps.png"),;

        public final String res;

        AvaIco(String res) {
            this.res = res;
        }
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        d.register(Commands.literal("kc_team")
                .then(Commands.literal("create")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .then(Commands.argument("color", StringArgumentType.word())
                                        .then(Commands.argument("icon", EnumArgument.enumArgument(AvaIco.class))
                                                .executes(ctx -> {
                                                    CommandSourceStack src = ctx.getSource();

                                                    if (!(src.getEntity() instanceof ServerPlayer p)) {
                                                        src.sendFailure(Component.literal("Only players can run this command."));
                                                        return 0;
                                                    }

                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    String color = StringArgumentType.getString(ctx, "color");
                                                    AvaIco icon = ctx.getArgument("icon", AvaIco.class);

                                                    int colorInt = parseColor(color);
                                                    LevelTeamCapability cap = getLevelCap(p);
                                                    Team team = cap.createTeam(name, colorInt, icon.res, false);
                                                    cap.addPlayerToTeam(team.getId(), p.getUUID());

                                                    src.sendSuccess(() -> Component.literal("Created team " + name), false);
                                                    PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                                    return 1;
                                                })))))
                .then(Commands.literal("join")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    CommandSourceStack src = ctx.getSource();
                                    if (!(src.getEntity() instanceof ServerPlayer p)) {
                                        src.sendFailure(Component.literal("Only players can run this command."));
                                        return 0;
                                    }
                                    String name = StringArgumentType.getString(ctx, "name");
                                    LevelTeamCapability cap = getLevelCap(p);
                                    if (cap.getTeamForPlayer(p.getUUID()).isPresent()) {
                                        src.sendFailure(Component.literal("You are already in a team."));
                                    }
                                    Optional<Team> opt = cap.findTeamByName(name);
                                    if (opt.isEmpty()) {
                                        src.sendFailure(Component.literal("Team not found."));
                                        return 0;
                                    }
                                    cap.addPlayerToTeam(opt.get().getId(), p.getUUID());
                                    src.sendSuccess(() -> Component.literal("Joined team " + name), false);
                                    PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                    return 1;
                                })))
                .then(Commands.literal("leave")
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            if (!(src.getEntity() instanceof ServerPlayer p)) {
                                src.sendFailure(Component.literal("Only players can run this command."));
                                return 0;
                            }
                            LevelTeamCapability cap = getLevelCap(p);
                            Optional<Team> t = cap.getTeamForPlayer(p.getUUID());
                            if (t.isEmpty()) {
                                src.sendFailure(Component.literal("You are not in a team."));
                                return 0;
                            }
                            cap.removePlayerFromTeam(t.get().getId(), p.getUUID());
                            src.sendSuccess(() -> Component.literal("Left team " + t.get().getName()), false);
                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                            return 1;
                        }))
                .then(Commands.literal("list")
                        .executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            if (!(src.getEntity() instanceof ServerPlayer p)) {
                                src.sendFailure(Component.literal("Only players can run this command."));
                                return 0;
                            }

                            LevelTeamCapability cap = getLevelCap(p);
                            List<Team> teams = cap.getTeams();

                            if (teams.isEmpty()) {
                                src.sendSuccess(() -> Component.literal("No teams have been created yet."), false);
                                return 1;
                            }

                            for (Team team : teams) {
                                // Build the team header with icon + name
                                MutableComponent teamHeader = Component.literal(team.getName())
                                        .withStyle(style -> style.withColor(team.getColorARGB())); // apply team color

                                src.sendSuccess(() -> Component.literal("[someverytoughimagekey]" + team.getIcon()), false);
                                src.sendSuccess(() -> teamHeader, false);

                                List<UUID> sortedMembers = team.getMembers().stream()
                                        .sorted(Comparator.comparingInt((UUID u) -> ClientStatsCache.get(u).kills()).reversed())
                                        .toList();
                                for (UUID memberUUID : sortedMembers) {
                                    Player member = p.level().getPlayerByUUID(memberUUID);
                                    if (member == null) continue;

                                    var stats = ClientStatsCache.get(memberUUID);
                                    String kdaText = " §cK§r/§aA§r/§bD§r: §c" + stats.kills() + "§r/§a" + stats.assists() + "§r/§b" + stats.deaths();

                                    MutableComponent memberLine = Component.literal("  - " + member.getName().getString() + kdaText);
                                    src.sendSuccess(() -> memberLine, false);
                                }

                                // Add an empty line between teams
                                src.sendSuccess(() -> Component.literal(""), false);
                            }

                            return 1;
                        })
                )
                .then(Commands.literal("disband")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    CommandSourceStack src = ctx.getSource();
                                    if (!(src.getEntity() instanceof ServerPlayer p)) {
                                        src.sendFailure(Component.literal("Only players can run this command."));
                                        return 0;
                                    }
                                    String name = StringArgumentType.getString(ctx, "name");
                                    LevelTeamCapability cap = getLevelCap(p);
                                    Optional<Team> opt = cap.findTeamByName(name);
                                    if (opt.isEmpty()) {
                                        src.sendFailure(Component.literal("Team not found."));
                                        return 0;
                                    }
                                    cap.disbandTeam(opt.get().getId());
                                    src.sendSuccess(() -> Component.literal("Disbanded team " + name), false);
                                    PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                    return 1;
                                })))
        );
    }

    public static LevelTeamCapability getLevelCap(ServerPlayer player) {
        return player.level().getCapability(TeamCapabilityRegistration.TEAM_CAP).orElseThrow(IllegalStateException::new);
    }

    private static int parseColor(String hex) {
        if (hex.startsWith("#")) hex = hex.substring(1);
        try {
            int rgb = Integer.parseInt(hex, 16) & 0xFFFFFF;
            return 0xFF000000 | rgb;
        } catch (Exception e) {
            return 0xFFFFFFFF;
        }
    }
}