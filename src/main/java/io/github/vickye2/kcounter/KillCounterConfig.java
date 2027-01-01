package io.github.vickye2.kcounter;

import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.SyncConfigsPacket;
import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.apache.commons.lang3.tuple.Pair;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * KillCounterConfig - Server + Client config handling with validation and converted fields.
 */
@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class KillCounterConfig {
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final ServerConfig SERVER;
    public static final ClientConfig CLIENT;

    static {
        final Pair<ServerConfig, ForgeConfigSpec> specPair = new ForgeConfigSpec.Builder()
                .configure(ServerConfig::new);
        final Pair<ClientConfig, ForgeConfigSpec> clientSpecPair = new ForgeConfigSpec.Builder()
                .configure(ClientConfig::new);

        SERVER = specPair.getLeft();
        SERVER_SPEC = specPair.getRight();

        CLIENT = clientSpecPair.getLeft();
        CLIENT_SPEC = clientSpecPair.getRight();
    }

    // ---- raw config holders (Forge ConfigValue fields) ----
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgEnableKillCounter;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgModifyTabList;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgResetOnDeath;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgPersistAcrossSessions;
    private static ForgeConfigSpec.ConfigValue<Integer> cfgTicksForAssistExpire;
    private static ForgeConfigSpec.ConfigValue<Integer> cfgTicksForKillCamExpire;
    private static ForgeConfigSpec.ConfigValue<ServerConfig.KillBroadcastType> cfgBroadcastKills;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgAllowFriendlyFire;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgWaitForUserIntervention;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> cfgKillCountTypes;
    private static ForgeConfigSpec.ConfigValue<List<? extends Float>> cfgHitboxDamageMultipliers;
    private static ForgeConfigSpec.ConfigValue<List<? extends Float>> cfgMobHitboxTargetPreference;
    private static ForgeConfigSpec.ConfigValue<ServerConfig.KillCamSpectateLineUp> cfgSpectateLineUpOnKillCam;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgDimBeforeSwitchingCamera;
    private static ForgeConfigSpec.ConfigValue<Integer> cfgDimTimeTicks;

    private static ForgeConfigSpec.ConfigValue<ClientConfig.Alignment> cfgClientCounterAlignment;
    private static ForgeConfigSpec.ConfigValue<ClientConfig.Alignment> cfgClientKillBannerAlignment;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgClientShowCounter;
    private static ForgeConfigSpec.ConfigValue<Integer> cfgClientMaxShownBannerCount;
    private static ForgeConfigSpec.ConfigValue<Integer> cfgClientBannerTimeTicks;
    private static ForgeConfigSpec.ConfigValue<Double> cfgClientBannerFadeStart;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> cfgClientCounterKDAColors;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> cfgClientKillBannerColors;
    private static ForgeConfigSpec.ConfigValue<List<? extends Boolean>> cfgClientCounterKDAShow;
    private static ForgeConfigSpec.ConfigValue<List<? extends Double>> cfgKillBannerHUDPositionAndSize;
    private static ForgeConfigSpec.ConfigValue<List<? extends Double>> cfgKillHUDPositionAndSize;
    private static ForgeConfigSpec.ConfigValue<List<? extends Double>> cfgDeathHUDPositionAndSize;
    private static ForgeConfigSpec.ConfigValue<List<? extends Double>> cfgAssistHUDPositionAndSize;

    // ---- converted values (typed, safe to use at runtime) ----
    public static boolean enableKillCounter;
    public static boolean allowFriendlyFire;
    public static boolean modifyTabList;
    public static boolean resetOnDeath;
    public static boolean persistAcrossSessions;
    public static int ticksForAssistExpire;
    public static int ticksForKillCamExpire;
    public static boolean waitForUserIntervention;
    public static ServerConfig.KillBroadcastType broadcastKills;
    public static List<ServerConfig.KillCountType> killCountTypes;
    public static List<Float> hitboxDamageMultipliers;
    public static List<Float> mobHitboxTargetPreference;
    public static ServerConfig.KillCamSpectateLineUp spectateLineUpOnKillCam;
    public static Boolean dimBeforeSwitchingCamera;
    public static Integer dimTimeTicks;

    public static ClientConfig.Alignment clientCounterAlignment;
    public static ClientConfig.Alignment clientKillBannerAlignment;
    public static boolean clientShowCounter;
    public static int clientMaxShownBannerCount;
    public static int clientBannerTimeTicks;
    public static double clientBannerFadeStart;
    public static List<String> clientCounterKDAColors;          // ["#RRGGBB", "#RRGGBB", "#RRGGBB"]
    public static List<String> clientKillBannerColors;          // ["#RRGGBB", "#RRGGBB", "#RRGGBB"]
    public static List<Boolean> clientCounterKDAShow;          // [kill, assist, death] exactly 3
    public static List<Double> clientKillBannerHUDPositionAndSize;         // [x,y,scale] exactly 3
    public static List<Double> clientKillHUDPositionAndSize;
    public static List<Double> clientDeathHUDPositionAndSize;
    public static List<Double> clientAssistHUDPositionAndSize;

    /* -------------------------- Server Config Definition -------------------------- */
    public static class ServerConfig {
        public enum KillBroadcastType {
            NONE,
            SELF,
            INVOLVED,
            ALL
        }

        public enum KillCountType {
            PLAYERS,
            MOBS,
            BOSSES,
            ANIMALS,
        }

        public enum KillCamSpectateLineUp {
            TEAMMATE,
            KILLER,
            KILLER_TO_TEAMMATE,
            SELF,
        }

        public ServerConfig(ForgeConfigSpec.Builder builder) {
            builder.push("General");
            cfgEnableKillCounter = builder
                    .comment("Enable the kill counter system on this server.")
                    .define("enableKillCounter", true);
            builder.pop();

            builder.push("Kill-Counter");
            cfgModifyTabList = builder
                    .comment("Whether server should override the tab list rendering (sort by K/D/A, etc).")
                    .define("modifyTabList", true);

            cfgResetOnDeath = builder
                    .comment("Whether a player's K/D/A resets when they die.")
                    .define("resetOnDeath", false);

            cfgPersistAcrossSessions = builder
                    .comment("Persist player counters across sessions (stores in world folder).")
                    .define("persistAcrossSessions", false);

            cfgBroadcastKills = builder
                    .comment("How kills should be broadcast to players.")
                    .comment(Arrays.stream(KillBroadcastType.values()).map(Enum::name).collect(Collectors.joining(", ")))
                    .defineEnum("broadcastKills", KillBroadcastType.ALL);

            cfgKillCountTypes = builder
                    .comment("What counts as a kill in the kill counter. Provide enum names, e.g. PLAYERS, MOBS")
                    .comment(Arrays.stream(KillCountType.values()).map(Enum::name).collect(Collectors.joining(", ")))
                    .defineList("killCountTypes",
                            List.of(KillCountType.PLAYERS.name()),
                            obj -> {
                                if (!(obj instanceof String)) return false;
                                try {
                                    KillCountType.valueOf((String) obj);
                                    return true;
                                } catch (IllegalArgumentException e) {
                                    return false;
                                }
                            });
            builder.pop();

            builder.push("Teams");
            cfgAllowFriendlyFire = builder
                    .comment("Weather teams can harm each other.")
                    .define("allowFriendlyFire", false);
            builder.pop();

            builder.push("Misc");
            cfgWaitForUserIntervention = builder
                    .comment("Weather or not to auto respawn the player")
                    .define("waitForUserIntervention", true);

            cfgTicksForAssistExpire = builder
                    .comment("Ticks until an assist on the same target expires.")
                    .defineInRange("ticksForAssistExpire", 120, 1, Integer.MAX_VALUE);
            builder.pop();

            builder.push("Hitboxes");
            cfgHitboxDamageMultipliers = builder
                    .comment("The damage multipliers for each hitbox's ordinal excluding NONE")
                    .comment(Arrays.stream(HitboxEntity.Region.values()).filter(it -> !it.equals(HitboxEntity.Region.IMAGINARY))
                            .map(Enum::name).collect(Collectors.joining(", ")))
                    .defineList("hitboxDamageMultipliers",
                            Arrays.asList(1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f),
                            obj -> obj instanceof Double || obj instanceof Float);

            cfgMobHitboxTargetPreference = builder
                    .comment("The mob hitbox target preference for each hitbox's ordinal excluding IMAGINARY (for a 0.0 - 1.0 scale)")
                    .comment(Arrays.stream(HitboxEntity.Region.values()).filter(it -> !it.equals(HitboxEntity.Region.IMAGINARY))
                            .map(Enum::name).collect(Collectors.joining(", ")))
                    .defineList("mobHitboxTargetPreference",
                            Arrays.asList(0.3f, 0.7f, 0.5f, 0.5f, 0.3f, 0.3f),
                            obj -> obj instanceof Double || obj instanceof Float);
            builder.pop();

            builder.push("Kill-Camera");
            cfgSpectateLineUpOnKillCam = builder
                    .comment("The spectate line up on death.")
                    .comment(Arrays.stream(KillCamSpectateLineUp.values()).map(Enum::name).collect(Collectors.joining(", ")))
                    .defineEnum("spectateLineUpOnKillCam", KillCamSpectateLineUp.KILLER_TO_TEAMMATE);

            cfgDimBeforeSwitchingCamera = builder
                    .comment("Weather the camera should stay on the player for a while before spectating the target.")
                    .define("dimBeforeSwitchingCamera", true);

            cfgDimTimeTicks = builder
                    .comment("Ticks until the kill cam dimming ends and moves to the \"to spectate\" target.")
                    .defineInRange("dimTimeTicks", 120, 1, Integer.MAX_VALUE);

            cfgTicksForKillCamExpire = builder
                    .comment("Ticks until the kill cam can be skipped or automatically respawns.")
                    .defineInRange("ticksForKillCamExpire", 40, 1, Integer.MAX_VALUE);
            builder.pop();
        }
    }

    /* -------------------------- Client Config Definition -------------------------- */
    public static class ClientConfig {
        public enum Alignment {
            TOP_RIGHT,
            TOP_LEFT,
            BOTTOM_LEFT,
            BOTTOM_RIGHT,
            ABOVE_MAIN_HUD
        }

        private static final Pattern HEX_COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");

        public ClientConfig(ForgeConfigSpec.Builder builder) {
            builder.push("Overlay");

            cfgClientCounterAlignment = builder
                    .comment("Position of the kill counter on the screen.")
                    .comment(Arrays.stream(Alignment.values()).map(Enum::name).collect(Collectors.joining(", ")))
                    .defineEnum("clientCounterAlignment", Alignment.TOP_RIGHT);

            cfgClientKillBannerAlignment = builder
                    .comment("Position of the kill list banners on the screen.")
                    .comment(Arrays.stream(Alignment.values()).map(Enum::name).collect(Collectors.joining(", ")))
                    .defineEnum("clientKillBannerAlignment", Alignment.TOP_RIGHT);

            cfgClientShowCounter = builder
                    .comment("Whether to show the counter HUD on the client.")
                    .define("clientShowCounter", true);

            cfgClientMaxShownBannerCount = builder
                    .comment("The maximum amount of banners that can be shown at a time.")
                    .define("clientMaxShownBannerCount", 5);

            cfgClientBannerTimeTicks = builder
                    .comment("The amount of time a banner lasts for.")
                    .define("clientBannerTimeTicks", 60);

            cfgClientBannerFadeStart = builder
                    .comment("The point on the banner life progress to begin to fade.")
                    .define("clientBannerFadeStart", 0.5);

            // colors: store as strings "#RRGGBB"
            cfgClientCounterKDAColors = builder
                    .comment("Colors for [kill, assist, death] parts of the counter. Use #RRGGBB format.")
                    .defineList("clientCounterKDAColors",
                            Arrays.asList("#00AA22", "#AABB00", "#990000"),
                            obj -> (obj instanceof String) && HEX_COLOR.matcher((String) obj).matches());
            
            // colors: store as strings "#RRGGBB"
            cfgClientKillBannerColors = builder
                    .comment("Colors for [Teammate, None-Teammate, Assists, Mobs and the weapon render color] parts of the kill banners. Use #RRGGBB format.")
                    .defineList("clientKillBannerColors",
                            Arrays.asList("#48ECEE", "#BB1111", "#AAAA44",  "#CCCC00", "#FFFFFF"),
                            obj -> (obj instanceof String) && HEX_COLOR.matcher((String) obj).matches());

            // booleans for which parts to show
            cfgClientCounterKDAShow = builder
                    .comment("Show each part [kill, assist, death]. Must be 3 booleans.")
                    .defineList("clientCounterKDAShow",
                            Arrays.asList(true, true, true),
                            obj -> obj instanceof Boolean);

            // position & scale lists - 4 doubles
            cfgKillBannerHUDPositionAndSize = builder
                    .comment("Kills HUD: [x, y, scale] - three numbers")
                    .defineList("killBannerHUDPositionAndSize",
                            Arrays.asList(0.0, 40.0, 1.0),
                            obj -> obj instanceof Double || obj instanceof Float);

            // position & scale lists - 4 doubles
            cfgKillHUDPositionAndSize = builder
                    .comment("Kills HUD: [x, y, scale] - three numbers")
                    .defineList("killHUDPositionAndSize",
                            Arrays.asList(0.0, 0.0, 1.0),
                            obj -> obj instanceof Double || obj instanceof Float);

            cfgAssistHUDPositionAndSize = builder
                    .comment("Assists HUD: [x, y, scale] - three numbers")
                    .defineList("assistHUDPositionAndSize",
                            Arrays.asList(10.0, 0.0, 1.0),
                            obj -> obj instanceof Double || obj instanceof Float);

            cfgDeathHUDPositionAndSize = builder
                    .comment("Deaths HUD: [x, y, scale] - three numbers")
                    .defineList("deathHUDPositionAndSize",
                            Arrays.asList(20.0, 0.0, 1.0),
                            obj -> obj instanceof Double || obj instanceof Float);

            builder.pop();
        }
    }

    /* -------------------------- load / validate -------------------------- */

    // Called on ModConfigEvent.LOADING and .RELOADING
    @SubscribeEvent
    static void onLoad(final ModConfigEvent.Loading event) {
        if (!Objects.equals(event.getConfig().getModId(), KillCounter.MODID)) return;
        if (event.getConfig().getType() == ModConfig.Type.SERVER) {
            validateAndLoadServer();
        }
        else {
            validateAndLoad();
        }
    }

    @SubscribeEvent
    static void onReload(final ModConfigEvent.Reloading event) {
        if (!Objects.equals(event.getConfig().getModId(), KillCounter.MODID)) return;
        if (event.getConfig().getType() == ModConfig.Type.SERVER) {
            validateAndLoadServer();
        }
        else {
            validateAndLoad();
        }
    }

    private static void validateAndLoad() {
        clientCounterAlignment = cfgClientCounterAlignment.get();
        clientKillBannerAlignment = cfgClientKillBannerAlignment.get();
        clientShowCounter = cfgClientShowCounter.get();
        clientMaxShownBannerCount = cfgClientMaxShownBannerCount.get();
        clientBannerTimeTicks = cfgClientBannerTimeTicks.get();
        clientBannerFadeStart = cfgClientBannerFadeStart.get();

        // colors - ensure exactly 3 hex colors
        List<?> rawColors = cfgClientCounterKDAColors.get();
        List<String> colors = new ArrayList<>();
        if (rawColors != null) {
            for (Object o : rawColors) {
                if (o instanceof String s) {
                    if (ClientConfig.HEX_COLOR.matcher(s).matches()) colors.add(s);
                }
            }
        }
        if (colors.size() != 3) {
            // fallback defaults
            colors = Arrays.asList("#00AA22", "#AABB00", "#990000");
        }
        clientCounterKDAColors = Collections.unmodifiableList(colors);

        // colors - ensure exactly 3 hex colors
        List<?> rawKBColors = cfgClientKillBannerColors.get();
        List<String> KBColors = new ArrayList<>();
        if (rawKBColors != null) {
            for (Object o : rawKBColors) {
                if (o instanceof String s) {
                    if (ClientConfig.HEX_COLOR.matcher(s).matches()) KBColors.add(s);
                }
            }
        }
        if (KBColors.size() != 5) {
            // fallback defaults
            KBColors = Arrays.asList("#48ECEE", "#BB1111", "#AAAA44", "#CCCC00", "#FFFFFF");
        }
        clientKillBannerColors = Collections.unmodifiableList(KBColors);

        // KDAShow - must be exactly 3 booleans
        List<?> rawShow = cfgClientCounterKDAShow.get();
        List<Boolean> show = new ArrayList<>();
        if (rawShow != null) {
            for (Object o : rawShow) {
                if (o instanceof Boolean b) show.add(b);
            }
        }
        if (show.size() != 3) show = Arrays.asList(true, true, true);
        clientCounterKDAShow = Collections.unmodifiableList(show);

        // HUD position lists - must be exactly 4 numbers (converted to double)
        clientKillBannerHUDPositionAndSize = read3Doubles(cfgKillBannerHUDPositionAndSize.get(), Arrays.asList(0.0, 40.0, 1.0));
        clientKillHUDPositionAndSize = read3Doubles(cfgKillHUDPositionAndSize.get(), Arrays.asList(0.0, 0.0, 0.5));
        clientAssistHUDPositionAndSize = read3Doubles(cfgAssistHUDPositionAndSize.get(), Arrays.asList(10.0, 0.0, 0.5));
        clientDeathHUDPositionAndSize = read3Doubles(cfgDeathHUDPositionAndSize.get(), Arrays.asList(20.0, 0.0, 0.5));
    }
    private static void validateAndLoadServer() {
        // Read server primitives directly from ConfigValue fields
        allowFriendlyFire = cfgAllowFriendlyFire.get();
        enableKillCounter = cfgEnableKillCounter.get();
        modifyTabList = cfgModifyTabList.get();
        resetOnDeath = cfgResetOnDeath.get();
        persistAcrossSessions = cfgPersistAcrossSessions.get();
        ticksForAssistExpire = cfgTicksForAssistExpire.get();
        broadcastKills = cfgBroadcastKills.get();
        ticksForKillCamExpire = cfgTicksForKillCamExpire.get();
        waitForUserIntervention = cfgWaitForUserIntervention.get();
        hitboxDamageMultipliers = readFloats(6, cfgHitboxDamageMultipliers.get(),
                Arrays.asList(1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f));
        mobHitboxTargetPreference = readFloats(6, cfgMobHitboxTargetPreference.get(),
                Arrays.asList(0.3f, 0.7f, 0.5f, 0.5f, 0.3f, 0.3f));
        spectateLineUpOnKillCam = cfgSpectateLineUpOnKillCam.get();
        dimBeforeSwitchingCamera = cfgDimBeforeSwitchingCamera.get();
        dimTimeTicks = cfgDimTimeTicks.get();

        // KillCountTypes: convert list of strings -> enum list, fallback to default
        List<?> rawKillTypes = cfgKillCountTypes.get();
        List<ServerConfig.KillCountType> types = new ArrayList<>();
        if (rawKillTypes != null) {
            for (Object o : rawKillTypes) {
                if (o instanceof String s) {
                    try {
                        types.add(ServerConfig.KillCountType.valueOf(s));
                    } catch (IllegalArgumentException ignored) {
                        // skip invalid value
                    }
                }
            }
        }
        if (types.isEmpty()) types = List.of(ServerConfig.KillCountType.PLAYERS);
        killCountTypes = Collections.unmodifiableList(types);

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            SyncConfigsPacket packet = new SyncConfigsPacket(
                    waitForUserIntervention,
                    dimBeforeSwitchingCamera,
                    dimTimeTicks,
                    spectateLineUpOnKillCam
            );
            server.getPlayerList().getPlayers().forEach(sp ->
                    PacketHandler.INSTANCE.send(PacketDistributor.PLAYER.with(() -> sp), packet)
            );
        }
    }

    private static List<Double> read3Doubles(List<? extends Double> rawList, List<Double> fallback) {
        List<Double> out = new ArrayList<>();
        if (rawList != null) {
            for (Object o : rawList) {
                if (o instanceof Number n) out.add(n.doubleValue());
                else {
                    try { out.add(Double.parseDouble(o.toString())); } catch (Exception ignored) { }
                }
            }
        }
        if (out.size() != 3) return List.copyOf(fallback);
        return Collections.unmodifiableList(out);
    }

    private static List<Float> readFloats(int size, List<? extends Float> rawList, List<Float> fallback) {
        List<Float> out = new ArrayList<>();
        if (rawList != null) {
            for (Object o : rawList) {
                if (o instanceof Float n) out.add(n);
                else if (o instanceof Double n) out.add((float) n.doubleValue());
                else {
                    try { out.add(Float.parseFloat(o.toString())); } catch (Exception ignored) { }
                }
            }
        }
        if (out.size() != size) return List.copyOf(fallback);
        return Collections.unmodifiableList(out);
    }
}