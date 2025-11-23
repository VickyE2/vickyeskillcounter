package io.github.vickye2.kcounter;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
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
    private static ForgeConfigSpec.ConfigValue<ServerConfig.KillBroadcastType> cfgBroadcastKills;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgAllowFriendlyFire;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> cfgKillCountTypes; // stored as names

    private static ForgeConfigSpec.ConfigValue<ClientConfig.Alignment> cfgClientCounterAlignment;
    private static ForgeConfigSpec.ConfigValue<Boolean> cfgClientShowCounter;
    private static ForgeConfigSpec.ConfigValue<List<? extends String>> cfgClientCounterKDAColors;
    private static ForgeConfigSpec.ConfigValue<List<? extends Boolean>> cfgClientCounterKDAShow;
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
    public static ServerConfig.KillBroadcastType broadcastKills;
    public static List<ServerConfig.KillCountType> killCountTypes;

    public static ClientConfig.Alignment clientCounterAlignment;
    public static boolean clientShowCounter;
    public static List<String> clientCounterKDAColors;          // ["#RRGGBB", "#RRGGBB", "#RRGGBB"]
    public static List<Boolean> clientCounterKDAShow;          // [kill, assist, death] exactly 3
    public static List<Double> clientKillHUDPositionAndSize;         // [x,y,z,scale] exactly 4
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
            ANIMALS
        }

        public ServerConfig(ForgeConfigSpec.Builder builder) {
            builder.push("General");
            cfgEnableKillCounter = builder
                    .comment("Enable the kill counter system on this server.")
                    .define("enableKillCounter", true);

            cfgModifyTabList = builder
                    .comment("Whether server should override the tab list rendering (sort by K/D/A, etc).")
                    .define("modifyTabList", true);

            cfgResetOnDeath = builder
                    .comment("Whether a player's K/D/A resets when they die.")
                    .define("resetOnDeath", false);

            cfgPersistAcrossSessions = builder
                    .comment("Persist player counters across sessions (stores in world folder).")
                    .define("persistAcrossSessions", false);

            cfgAllowFriendlyFire = builder
                    .comment("Weather teams can harm each other.")
                    .define("allowFriendlyFire", false);

            cfgTicksForAssistExpire = builder
                    .comment("Ticks until an assist on the same target expires.")
                    .defineInRange("ticksForAssistExpire", 120, 1, Integer.MAX_VALUE);

            cfgBroadcastKills = builder
                    .comment("How kills should be broadcast to players.")
                    .comment(Arrays.stream(KillBroadcastType.values()).map(Enum::name).collect(Collectors.joining(", ")))
                    .defineEnum("broadcastKills", KillBroadcastType.ALL);

            // store enum names as strings in the config; validator checks that the name maps to enum
            cfgKillCountTypes = builder
                    .comment("What counts as a kill in the kill counter. Provide enum names, e.g. PLAYERS, MOBS")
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

            cfgClientShowCounter = builder
                    .comment("Whether to show the counter HUD on the client.")
                    .define("clientShowCounter", true);

            // colors: store as strings "#RRGGBB"
            cfgClientCounterKDAColors = builder
                    .comment("Colors for [kill, assist, death] parts of the counter. Use #RRGGBB format.")
                    .defineList("clientCounterKDAColors",
                            Arrays.asList("#00AA22", "#AABB00", "#990000"),
                            obj -> (obj instanceof String) && HEX_COLOR.matcher((String) obj).matches());

            // booleans for which parts to show
            cfgClientCounterKDAShow = builder
                    .comment("Show each part [kill, assist, death]. Must be 3 booleans.")
                    .defineList("clientCounterKDAShow",
                            Arrays.asList(true, true, true),
                            obj -> obj instanceof Boolean);

            // position & scale lists - 4 doubles
            cfgKillHUDPositionAndSize = builder
                    .comment("Kills HUD: [x, y, z, scale] - four numbers")
                    .defineList("killHUDPositionAndSize",
                            Arrays.asList(0.0, 0.0, 0.0, 1.0),
                            obj -> obj instanceof Number);

            cfgAssistHUDPositionAndSize = builder
                    .comment("Assists HUD: [x, y, z, scale] - four numbers")
                    .defineList("assistHUDPositionAndSize",
                            Arrays.asList(10.0, 0.0, 0.0, 1.0),
                            obj -> obj instanceof Number);

            cfgDeathHUDPositionAndSize = builder
                    .comment("Deaths HUD: [x, y, z, scale] - four numbers")
                    .defineList("deathHUDPositionAndSize",
                            Arrays.asList(20.0, 0.0, 0.0, 1.0),
                            obj -> obj instanceof Number);

            builder.pop();
        }

        // helper used inside ClientConfig if needed
        static boolean isDouble(Object s) {
            if (s instanceof Number) return true;
            try {
                Double.parseDouble(s.toString());
                return true;
            } catch (Exception e) {
                return false;
            }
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
        clientShowCounter = cfgClientShowCounter.get();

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
        clientKillHUDPositionAndSize = read4Doubles(cfgKillHUDPositionAndSize.get(), Arrays.asList(0.0, 0.0, 0.0, 0.5));
        clientAssistHUDPositionAndSize = read4Doubles(cfgAssistHUDPositionAndSize.get(), Arrays.asList(10.0, 0.0, 0.0, 0.5));
        clientDeathHUDPositionAndSize = read4Doubles(cfgDeathHUDPositionAndSize.get(), Arrays.asList(20.0, 0.0, 0.0, 0.5));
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
    }

    private static List<Double> read4Doubles(List<? extends Double> rawList, List<Double> fallback) {
        List<Double> out = new ArrayList<>();
        if (rawList != null) {
            for (Object o : rawList) {
                if (o instanceof Number n) out.add(((Number) n).doubleValue());
                else {
                    try { out.add(Double.parseDouble(o.toString())); } catch (Exception ignored) { }
                }
            }
        }
        if (out.size() != 4) return List.copyOf(fallback);
        return Collections.unmodifiableList(out);
    }
}