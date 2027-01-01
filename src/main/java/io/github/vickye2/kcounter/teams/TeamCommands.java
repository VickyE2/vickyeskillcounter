package io.github.vickye2.kcounter.teams;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.logging.LogUtils;
import io.github.vickye2.kcounter.capabilitator.KillCounterStorage;
import io.github.vickye2.kcounter.client.ClientStatsCache;
import io.github.vickye2.kcounter.handler.SyncUtils;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.SyncTeamPacket;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.command.EnumArgument;
import org.antlr.v4.runtime.misc.Pair;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.*;
import java.util.concurrent.CompletableFuture;

import static io.github.vickye2.kcounter.KillCounter.MODID;
import static io.github.vickye2.kcounter.handler.EventHandlers.getStorageFor;

@Mod.EventBusSubscriber(modid = io.github.vickye2.kcounter.KillCounter.MODID)
public class TeamCommands {
    private static final Logger LOGGER = LogManager.getLogger();
    public enum AvaIco {
        RED_FOX("textures/team_logos/red_fox.png", '\uE000'),
        CREEPERS("textures/team_logos/creepers.png", '\uE001'),
        VAMPS("textures/team_logos/vamps.png", '\uE002'),
        YELLOW_CREEPERS("textures/team_logos/yellow_creepers.png", '\uE003'),
        SCULK_CREEPERS("textures/team_logos/sculk_creepers.png", '\uE004'),
        SNOW_FOX("textures/team_logos/snowy_fox.png", '\uE005'),
        HOLLOWS("textures/team_logos/hollows.png", '\uE006'),;

        public final String res;
        public final Character glyph;

        AvaIco(String res, Character glyph) {
            this.res = res;
            this.glyph = glyph;
        }
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        d.register(Commands.literal("kc_reset")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> {
                                    ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
                                    KillCounterStorage victimStorage = getStorageFor(player);
                                    victimStorage.resetAll();

                                    SyncUtils.onStatsChanged(player);
                                    ctx.getSource().sendSuccess(() -> Component.literal("Successfully reset ")
                                            .append(player.getName())
                                            .append(" kill counter stats."), false);
                                    return 1;
                                }))
        );

        d.register(
                Commands.literal("kc_modify")
                        .then(Commands.argument("player", EntityArgument.player())

                                // No additional arguments = reset all.
                                .executes(ctx -> {
                                    ServerPlayer player =
                                            EntityArgument.getPlayer(ctx, "player");

                                    KillCounterStorage storage = getStorageFor(player);
                                    storage.resetAll();

                                    SyncUtils.onStatsChanged(player);

                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal("Successfully reset ")
                                                    .append(player.getName())
                                                    .append(" kill counter stats."),
                                            true
                                    );

                                    return 1;
                                })

                                // Optional K D A arguments.
                                .then(Commands.argument(
                                        "stats",
                                        StringArgumentType.greedyString()
                                ).executes(ctx -> {
                                    ServerPlayer player =
                                            EntityArgument.getPlayer(ctx, "player");

                                    String[] values = StringArgumentType
                                            .getString(ctx, "stats")
                                            .trim()
                                            .split("\\s+");

                                    if (values.length < 1 || values.length > 3) {
                                        ctx.getSource().sendFailure(
                                                Component.literal(
                                                        "Expected 1-3 values: [kills] [deaths] [assists]."
                                                )
                                        );
                                        return 0;
                                    }

                                    KillCounterStorage storage = getStorageFor(player);

                                    try {
                                        if (values.length >= 1) {
                                            storage.setKills(
                                                    modifyValue(values[0], storage.getKills())
                                            );
                                        }

                                        if (values.length >= 2) {
                                            storage.setDeaths(
                                                    modifyValue(values[1], storage.getDeaths())
                                            );
                                        }

                                        if (values.length >= 3) {
                                            storage.setAssists(
                                                    modifyValue(values[2], storage.getAssists())
                                            );
                                        }

                                    } catch (IllegalArgumentException e) {
                                        ctx.getSource().sendFailure(
                                                Component.literal(e.getMessage())
                                        );
                                        return 0;
                                    }

                                    SyncUtils.onStatsChanged(player);

                                    ctx.getSource().sendSuccess(
                                            () -> Component.literal("Successfully modified ")
                                                    .append(player.getName())
                                                    .append("'s KDA statistics."),
                                            true
                                    );

                                    return 1;
                                }))
                        )
        );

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

                                                            if (cap.getTeamForPlayer(p.getUUID()).isPresent()) {
                                                                src.sendFailure(Component.literal("You cannot create a team while in a team."));
                                                                return 0;
                                                            }

                                                            if (cap.findTeamByName(name).isPresent()) {
                                                                src.sendFailure(Component.literal("A team with that name already exists."));
                                                                return 0;
                                                            }

                                                            cap.createTeam(name, p.getUUID(), colorInt, icon, false);

                                                            src.sendSuccess(() -> Component.literal("Created team " + name), false);
                                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                                            return 1;
                                                        })))))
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
                                    if (cap.removePlayerFromTeam(t.get().getId(), p.getUUID())) {
                                        src.sendSuccess(() -> Component.literal("Left team " + t.get().getName()), false);
                                    }
                                    else {
                                        src.sendFailure(Component.literal("Failed to leave " + t.get().getName() + "."));
                                    }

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

                                    Iterator<Team> teamItr = teams.iterator();
                                    while (teamItr.hasNext()) {
                                        var team = teamItr.next();

                                        MutableComponent icon = Component.literal(String.valueOf(team.getAvaIcon().glyph))
                                                .withStyle(Style.EMPTY.withFont(ResourceLocation.fromNamespaceAndPath(MODID, "icons")));
                                        MutableComponent space = Component.literal("  ")
                                                .withStyle(Style.EMPTY.withFont(Style.DEFAULT_FONT));
                                        MutableComponent teamHeader = Component.literal(team.getName())
                                                .withStyle(Style.EMPTY.withFont(Style.DEFAULT_FONT)
                                                        .withColor(team.getColorARGB()));

                                        src.sendSuccess(() -> icon.append(space).append(teamHeader), false);

                                        List<UUID> sortedMembers = team.getMembers().stream()
                                                .sorted(Comparator.comparingInt((UUID u) -> ClientStatsCache.get(u).kills()).reversed())
                                                .toList();

                                        for (UUID memberUUID : sortedMembers) {
                                            Player member = p.level().getPlayerByUUID(memberUUID);
                                            if (member == null) continue;

                                            var stats = ClientStatsCache.get(memberUUID);
                                            String kdaText = " §cK§r/§aA§r/§bD§r: §c" + stats.kills() + "§r/§a" + stats.assists() + "§r/§b" + stats.deaths();

                                            MutableComponent memberLine = Component.literal("  - ");
                                            memberLine.append(Component.literal(String.valueOf(team.getRole(memberUUID).getIcon()))
                                                    .withStyle(Style.EMPTY.withFont(
                                                            ResourceLocation.fromNamespaceAndPath(MODID, "icons")
                                                    ))
                                            );
                                            memberLine.append("  ");
                                            memberLine.append(Component.literal(member.getName().getString() + kdaText));
                                            src.sendSuccess(() -> memberLine, false);
                                        }

                                        if (teamItr.hasNext())
                                            src.sendSuccess(() -> Component.literal(""), false);
                                    }

                                    return 1;
                                }))
                        .then(Commands.literal("disband")
                                .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            if (!(src.getEntity() instanceof ServerPlayer p)) {
                                                src.sendFailure(Component.literal("Only players can run this command."));
                                                return 0;
                                            }
                                            LevelTeamCapability cap = getLevelCap(p);
                                            Optional<Team> opt = cap.getTeamForPlayer(p);
                                            if (opt.isEmpty()) {
                                                src.sendFailure(Component.literal("You are not in a team."));
                                                return 0;
                                            }

                                            if (!opt.get().canDisbandTeam(p.getUUID())) {
                                                src.sendFailure(Component.literal("You dont have the permission to perform this task."));
                                                return 0;
                                            }

                                            if (cap.disbandTeam(opt.get().getId())) {
                                                src.sendSuccess(() -> Component.literal("Disbanded team " + opt.get().getName()), false);
                                            }
                                            else {
                                                src.sendFailure(Component.literal("Failed to disband team '" + opt.get().getName() + "'"));
                                            }
                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                            return 1;
                                        }))
                        .then(Commands.literal("invite")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            if (!(src.getEntity() instanceof ServerPlayer inviter)) {
                                                src.sendFailure(Component.literal("Only players can run this command."));
                                                return 0;
                                            }

                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");

                                            LevelTeamCapability cap = getLevelCap(inviter);
                                            Optional<Team> optTeam = cap.getTeamForPlayer(inviter);
                                            if (optTeam.isEmpty()) {
                                                src.sendFailure(Component.literal("You cannot invite because you arent in a team."));
                                                return 0;
                                            }
                                            Team team = optTeam.get();

                                            // permission check: inviter must be in the team (you can make stricter)
                                            if (cap.getTeamForPlayer(inviter.getUUID()).isEmpty() ||
                                                    !cap.getTeamForPlayer(inviter.getUUID()).get().getId().equals(team.getId())) {
                                                src.sendFailure(Component.literal("You must be a member of the team to invite players."));
                                                return 0;
                                            }

                                            if (!team.canInvite(inviter.getUUID())) {
                                                src.sendFailure(Component.literal("You dont have the permission to perform this task."));
                                                return 0;
                                            }

                                            if (team.hasMember(target.getUUID())) {
                                                src.sendFailure(Component.literal(target.getName().getString() + " is already in the team."));
                                                return 0;
                                            }

                                            if (team.hasInvitedMember(target.getUUID())) {
                                                src.sendFailure(Component.literal(target.getName().getString() + " is already invited."));
                                                return 0;
                                            }

                                            // Add invite
                                            cap.invitePlayerToTeam(team.getId(), target.getUUID());

                                            src.sendSuccess(() -> Component.literal("Invited " + target.getName().getString() + " to " + team.getName()), false);

                                            // Notify invited player (if online)
                                            target.sendSystemMessage(Component
                                                    .literal("You have been invited to join team " + team.getName() + ".")
                                                    .append("\n")
                                                    .append(
                                                            Component.literal("[ACCEPT]").withStyle(Style.EMPTY
                                                                            .withClickEvent(
                                                                                new ClickEvent(
                                                                                        ClickEvent.Action.RUN_COMMAND,
                                                                                        "/kc_team accept " + team.getName()
                                                                                )
                                                                            ).withColor(TextColor.parseColor("#50cc09"))))
                                                    .append(" ".repeat("You have been invited to join team".length() - "[DECLINE]".length()))
                                                    .append(
                                                            Component.literal("[DECLINE]").withStyle(Style.EMPTY
                                                                            .withClickEvent(
                                                                                new ClickEvent(
                                                                                        ClickEvent.Action.RUN_COMMAND,
                                                                                        "/kc_team decline " + team.getName()
                                                                                )
                                                                            ).withColor(TextColor.parseColor("#cd0520"))))
                                                    .append(Component.literal("You could also use /kc_team (accept / decline) <team_name>")
                                                            .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(0x444444)))));

                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                            return 1;
                                        })))
                        .then(Commands.literal("kick")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .suggests(TeamCommands::suggestAllowedUUID)
                                        .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            if (!(src.getEntity() instanceof ServerPlayer inviter)) {
                                                src.sendFailure(Component.literal("Only players can run this command."));
                                                return 0;
                                            }

                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");

                                            LevelTeamCapability cap = getLevelCap(inviter);
                                            Optional<Team> optTeam = cap.getTeamForPlayer(inviter);
                                            if (optTeam.isEmpty()) {
                                                src.sendFailure(Component.literal("You cannot kick because you arent in a team."));
                                                return 0;
                                            }
                                            Team team = optTeam.get();

                                            if (cap.getTeamForPlayer(inviter.getUUID()).isEmpty() ||
                                                    !cap.getTeamForPlayer(inviter.getUUID()).get().getId().equals(team.getId())) {
                                                src.sendFailure(Component.literal("You must be a member of the team to kick players."));
                                                return 0;
                                            }

                                            if (!team.canKick(inviter.getUUID())) {
                                                src.sendFailure(Component.literal("You dont have the permission to perform this task."));
                                                return 0;
                                            }

                                            if (!team.hasMember(target.getUUID())) {
                                                src.sendFailure(Component.literal(target.getName().getString() + " is not in the team."));
                                                return 0;
                                            }

                                            if (target.getUUID() == inviter.getUUID()) {
                                                src.sendFailure(Component.literal("You cannot kick yourself..."));
                                                return 0;
                                            }

                                            if (cap.removePlayerFromTeam(team, target.getUUID())) {
                                                src.sendSuccess(() -> Component.literal(target.getName().getString() + " has been kicked from the team."), false);
                                                PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                                return 1;
                                            }

                                            src.sendFailure(Component.literal(target.getName().getString() + " wasn't removed from the team."));
                                            return 1;
                                        })))
                        .then(Commands.literal("accept")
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
                                            Team team = opt.get();

                                            if (team.hasMember(p.getUUID())) {
                                                src.sendFailure(Component.literal("You are already in that team."));
                                                return 0;
                                            }

                                            if (!team.hasInvitedMember(p.getUUID())) {
                                                src.sendFailure(Component.literal("You do not have an invite for that team."));
                                                return 0;
                                            }

                                            // Accept: add member and remove invite
                                            cap.acceptInvite(team.getId(), p.getUUID());

                                            src.sendSuccess(() -> Component.literal("You joined team " + team.getName()), false);
                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                            return 1;
                                        })))
                        .then(Commands.literal("decline")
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
                                            Team team = opt.get();

                                            if (!team.hasInvitedMember(p.getUUID())) {
                                                src.sendFailure(Component.literal("You do not have an invite for that team."));
                                                return 0;
                                            }

                                            cap.revokeInvite(team.getId(), p.getUUID());
                                            src.sendSuccess(() -> Component.literal("Invite declined for " + team.getName()), false);
                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                            return 1;
                                        })))
                        .then(Commands.literal("pending")
                                .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            if (!(src.getEntity() instanceof ServerPlayer p)) {
                                                src.sendFailure(Component.literal("Only players can run this command."));
                                                return 0;
                                            }
                                            LevelTeamCapability cap = getLevelCap(p);

                                            var message = Component.empty();
                                            cap.getTeams().forEach(team -> {
                                                if (team.hasInvitedMember(p.getUUID())) {
                                                    message.append("\n")
                                                            .append("Pending invite from " + team.getName())
                                                            .append(
                                                                    Component.literal("[ACCEPT]").withStyle(Style.EMPTY
                                                                            .withClickEvent(
                                                                                    new ClickEvent(
                                                                                            ClickEvent.Action.RUN_COMMAND,
                                                                                            "/kc_team accept " + team.getName()
                                                                                    )
                                                                            ).withColor(TextColor.parseColor("#50cc09"))))
                                                            .append(" ".repeat("You have been invited to join team".length() - "[DECLINE]".length()))
                                                            .append(
                                                                    Component.literal("[DECLINE]").withStyle(Style.EMPTY
                                                                            .withClickEvent(
                                                                                    new ClickEvent(
                                                                                            ClickEvent.Action.RUN_COMMAND,
                                                                                            "/kc_team decline " + team.getName()
                                                                                    )
                                                                            ).withColor(TextColor.parseColor("#cd0520"))));
                                                }
                                            });

                                            if (message.getContents() != ComponentContents.EMPTY) {
                                                src.sendSuccess(() -> message, false);
                                            }
                                            else {
                                                src.sendSuccess(() -> Component.literal("You have no pending invites...")
                                                        .withStyle(Style.EMPTY.withColor(0x444444)), false);
                                            }
                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                            return 1;
                                        }))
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
                                                return 0;
                                            }
                                            Optional<Team> opt = cap.findTeamByName(name);
                                            if (opt.isEmpty()) {
                                                src.sendFailure(Component.literal("Team not found."));
                                                return 0;
                                            }

                                            Team team = opt.get();
                                            if (!team.hasInvitedMember(p.getUUID())) {
                                                src.sendFailure(Component.literal("You are not invited to that team. Ask a member to /kc_team invite " + name + " <you>"));
                                                return 0;
                                            }

                                            cap.acceptInvite(team.getId(), p.getUUID());
                                            src.sendSuccess(() -> Component.literal("Joined team " + name), false);
                                            PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams()));
                                            return 1;
                                        })))
                        .then(Commands.literal("settings")
                                // Only restrict the command to actual players here.
                                .requires(src -> src.getEntity() instanceof ServerPlayer)
                                .then(Commands.literal("name")
                                        .then(Commands.argument("newName", StringArgumentType.greedyString())
                                                .executes(ctx -> {
                                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                                    String newName = StringArgumentType.getString(ctx, "newName");
                                                    return changeName(ctx.getSource(), p, newName);
                                                })
                                        )
                                )
                                .then(Commands.literal("color")
                                        .then(Commands.argument("argb", StringArgumentType.word())
                                                .executes(ctx -> {
                                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                                    String color = StringArgumentType.getString(ctx, "argb");
                                                    LOGGER.debug("Received color {}", color);
                                                    int colorInt = parseColor(color);
                                                    LOGGER.debug("Parsed color {} to {}", color, colorInt);
                                                    return changeColor(ctx.getSource(), p, colorInt);
                                                })
                                        )
                                )
                                .then(Commands.literal("friendlyFire")
                                        .then(Commands.argument("tf", BoolArgumentType.bool())
                                                .executes(ctx -> {
                                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                                    boolean tf = BoolArgumentType.getBool(ctx, "tf");
                                                    return setFriendlyFire(ctx.getSource(), p, tf);
                                                })
                                        )
                                )
                                .then(Commands.literal("icon")
                                        .then(Commands.argument("icon", EnumArgument.enumArgument(TeamCommands.AvaIco.class))
                                                .executes(ctx -> {
                                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                                    TeamCommands.AvaIco icon =
                                                            ctx.getArgument("icon", TeamCommands.AvaIco.class);
                                                    return changeIcon(ctx.getSource(), p, icon);
                                                })
                                        )
                                )
                                .then(Commands.literal("leader")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> {
                                                    ServerPlayer executor = ctx.getSource().getPlayerOrException();
                                                    ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                                    return changeLeader(ctx.getSource(), executor, target);
                                                })
                                        )
                                )
                                .then(Commands.literal("role")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .then(Commands.argument("role", EnumArgument.enumArgument(Team.TeamRole.class))
                                                        .executes(ctx -> {
                                                            ServerPlayer executor = ctx.getSource().getPlayerOrException();
                                                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                                                            Team.TeamRole r = ctx.getArgument("role", Team.TeamRole.class);
                                                            return changeRole(ctx.getSource(), executor, target, r);
                                                        })
                                                )
                                        )
                                )
                                .then(Commands.literal("override")
                                        .then(Commands.literal("add")
                                                .then(Commands.argument("ovr", EnumArgument.enumArgument(Team.Overrides.class))
                                                        .executes(ctx -> {
                                                            ServerPlayer executor = ctx.getSource().getPlayerOrException();
                                                            Team.Overrides o = ctx.getArgument("ovr", Team.Overrides.class);
                                                            return addOverride(ctx.getSource(), executor, o);
                                                        })
                                                )
                                        )
                                        .then(Commands.literal("remove")
                                                .then(Commands.argument("ovr", EnumArgument.enumArgument(Team.Overrides.class))
                                                        .executes(ctx -> {
                                                            ServerPlayer executor = ctx.getSource().getPlayerOrException();
                                                            Team.Overrides o = ctx.getArgument("ovr", Team.Overrides.class);
                                                            return removeOverride(ctx.getSource(), executor, o);
                                                        })
                                                )
                                        )
                                        .then(Commands.literal("list")
                                                .executes(ctx -> {
                                                    ServerPlayer executor = ctx.getSource().getPlayerOrException();
                                                    return listOverride(ctx.getSource(), executor);
                                                })
                                        )
                                )
                                .then(Commands.literal("clearInvites")
                                        .executes(ctx -> {
                                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                                            return clearInvites(ctx.getSource(), p);
                                        })
                                ))
        );

    }

    public static CompletableFuture<Suggestions> suggestAllowedUUID(
            CommandContext<CommandSourceStack> ctx,
            SuggestionsBuilder builder
    ) {
        ServerPlayer p = ctx.getSource().getPlayer();

        if (p == null) {
            return builder.buildFuture();
        }

        LevelTeamCapability cap = getLevelCap(p);

        var optTeam = cap.getTeamForPlayer(p.getUUID());

        builder.restart();

       if (optTeam.isPresent()) {
           var team = optTeam.get();
           var cache = p.server.getProfileCache();

           if (cache != null) {
               for (var member : team.getMembers()) {
                   if (member == p.getUUID()) continue;
                   var optMember = cache.get(member);
                   optMember.ifPresent(gameProfile -> builder.suggest(gameProfile.getName()));
               }
           }
       }

        return builder.buildFuture();
    }


    private static int changeName(CommandSourceStack src, ServerPlayer p, String newName) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        team.setName(newName);
        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal("Team name changed to: " + newName), false);
        return 1;
    }

    private static int changeColor(CommandSourceStack src, ServerPlayer p, int col) {
        LOGGER.debug("Trying to acquire team for {}", p.getName());
        Team team = Team.getTeam(p).orElseThrow();
        LOGGER.debug("Acquired team {}", team.getName());
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        team.setColorARGB(col);
        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal("Team color updated."), false);
        return 1;
    }

    private static int setFriendlyFire(CommandSourceStack src, ServerPlayer p, boolean ff) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        team.setFriendlyFire(ff);
        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal("Team friendly fire updated."), false);
        return 1;
    }

    private static int changeIcon(CommandSourceStack src, ServerPlayer p, TeamCommands.AvaIco icon) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        team.setIcon(icon);
        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal("Team icon updated."), false);
        return 1;
    }

    private static int changeLeader(CommandSourceStack src, ServerPlayer executor, ServerPlayer newLeader) {
        Team team = Team.getTeam(executor).orElseThrow();
        UUID currentLeader = team.getLeader();

        if (!Objects.equals(currentLeader, executor.getUUID())) {
            src.sendFailure(Component.literal("Only the current leader can transfer leadership."));
            return 0;
        }

        if (!team.hasMember(newLeader.getUUID())) {
            src.sendFailure(Component.literal("That player is not in your team."));
            return 0;
        }

        team.setRole(currentLeader, Team.TeamRole.OFFICER);
        team.removeMember(newLeader.getUUID());
        team.addMember(newLeader.getUUID());
        team.setRole(newLeader.getUUID(), Team.TeamRole.LEADER);

        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal("Leadership transferred."), false);
        return 1;
    }

    private static int changeRole(CommandSourceStack src, ServerPlayer executor, ServerPlayer target, Team.TeamRole role) {
        Team team = Team.getTeam(executor).orElseThrow();
        if (!team.canManageSettings(executor.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }

        Pair<String, Boolean> result = team.setRole(target.getUUID(), role);
        if (!result.b) {
            src.sendFailure(Component.literal(result.a));
            return 0;
        }
        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal(result.a), false);
        return 1;
    }

    private static int addOverride(CommandSourceStack src, ServerPlayer p, Team.Overrides o) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        if (team.addOverride(o)) {
            saveTeam(src.getLevel(), team);
            src.sendSuccess(() -> Component.literal("Override added."), false);
        } else {
            src.sendFailure(Component.literal("Override already exists."));
        }
        return 1;
    }

    private static int removeOverride(CommandSourceStack src, ServerPlayer p, Team.Overrides o) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        if (team.removeOverride(o)) {
            saveTeam(src.getLevel(), team);
            src.sendSuccess(() -> Component.literal("Override removed."), false);
        } else {
            src.sendFailure(Component.literal("Override not present."));
        }
        return 1;
    }

    private static int listOverride(CommandSourceStack src, ServerPlayer p) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("Overrides: ")
                .append(String.join(", ", team.getOverrides()
                        .stream().map(Team.Overrides::name).toList()
                        .toArray(new String[0]))), false);
        return 1;
    }

    private static int clearInvites(CommandSourceStack src, ServerPlayer p) {
        Team team = Team.getTeam(p).orElseThrow();
        if (!team.canManageSettings(p.getUUID())) {
            src.sendFailure(Component.literal("You do not have permission."));
            return 0;
        }
        team.getInvitedMembers().clear();
        saveTeam(src.getLevel(), team);
        src.sendSuccess(() -> Component.literal("All invites cleared."), false);
        return 1;
    }

    private static void saveTeam(ServerLevel level, Team team) {
        level.getCapability(TeamCapabilityRegistration.TEAM_CAP)
                .ifPresent(cap ->
                        PacketHandler.INSTANCE.send(PacketDistributor.ALL.noArg(), new SyncTeamPacket(cap.getTeams())));
    }


    public static LevelTeamCapability getLevelCap(ServerPlayer player) {
        return player.level().getCapability(TeamCapabilityRegistration.TEAM_CAP).orElseThrow(IllegalStateException::new);
    }

    private static int parseColor(String hex) {
        if (hex == null) return 0xFFFFFFFF;
        if (hex.startsWith("#")) hex = hex.substring(1);

        try {
            if (hex.length() == 6) {
                return 0xFF000000 | Integer.parseInt(hex, 16);
            } else if (hex.length() == 8) {
                return (int) Long.parseLong(hex, 16);
            }
        } catch (NumberFormatException ignored) {
        }

        return 0xFFFFFFFF;
    }

    private static int modifyValue(String input, int current) {
        input = input.trim();

        if (input.equals("~")) {
            return current;
        }

        try {
            int result;

            if (input.startsWith("~")) {
                // Relative modification.
                String offset = input.substring(1);

                if (offset.isEmpty()) {
                    return current;
                }

                result = Math.addExact(current, Integer.parseInt(offset));

            } else {
                // Absolute assignment.
                result = Integer.parseInt(input);
            }

            if (result < 0) {
                throw new IllegalArgumentException(
                        "KDA statistics cannot be negative."
                );
            }

            return result;

        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException(
                    "Invalid statistic value: '" + input
                            + "'. Expected a number, ~, or ~offset."
            );
        }
    }
}