package io.github.vickye2.kcounter.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.teams.Team;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.GameType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.NotNull;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Function;

import org.joml.Matrix4f;

import static io.github.vickye2.kcounter.KillCounterConfig.*;
import static io.github.vickye2.kcounter.teams.Team.getTeam;

@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientEventHandlers {
    public static final ResourceLocation K =
            ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, "textures/icons/kills.png");

    public static final ResourceLocation D =
            ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, "textures/icons/deaths.png");

    public static final ResourceLocation A =
            ResourceLocation.fromNamespaceAndPath(KillCounter.MODID, "textures/icons/assists.png");


    @SubscribeEvent
    public static void onHud(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.CROSSHAIR.type()) return;
        if (!clientShowCounter) return;

        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;

        var stats = ClientStatsCache.get(player.getUUID());
        var gfx = event.getGuiGraphics();

        renderAligned(gfx, getTeam(player), stats.kills(), stats.assists(), stats.deaths(), clientCounterAlignment);
    }

    @SubscribeEvent
    public static void onRenderName(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        // if (player == Minecraft.getInstance().player) return;

        var teamOpt = getTeam(player);
        var stats = ClientStatsCache.get(player.getUUID());
        event.setContent(
                Component.literal(event.getContent().getString())
                        .append("\n")
                        .append(Component.literal("K: ")
                                .setStyle(Style.EMPTY.withColor(TextColor.parseColor(clientCounterKDAColors.get(0))))
                                .append("" + stats.kills()))
                        .append(Component.literal("A: ")
                                .setStyle(Style.EMPTY.withColor(TextColor.parseColor(clientCounterKDAColors.get(1))))
                                .append("" + stats.assists()))
                        .append(Component.literal("D: ")
                                .setStyle(Style.EMPTY.withColor(TextColor.parseColor(clientCounterKDAColors.get(2))))
                                .append("" + stats.deaths()))
        );

        if (teamOpt.isEmpty()) return;
        ResourceLocation icon = teamOpt.get().getIcon(); // your icon resource
        PoseStack poseStack = event.getPoseStack();

        int size = 16; // icon size in pixels
        drawTextureCentered(poseStack, icon, size);

        poseStack.popPose();
    }

    /**
     * Draws a square texture centered at the current PoseStack origin.
     *
     * @param poseStack the PoseStack from the render event (push before calling, pop after)
     * @param texture   the ResourceLocation to draw (e.g. new ResourceLocation("mymod", "textures/icons/red.png"))
     * @param pixelSize size in screen pixels for the quad (will be transformed by your scale)
     */
    public static void drawTextureCentered(PoseStack poseStack, ResourceLocation texture, int pixelSize) {
        // Bind texture & shader
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);

        // Enable blending (for PNG alpha)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Get matrix from pose stack (the current transform)
        Matrix4f mat = poseStack.last().pose();

        Tesselator t = Tesselator.getInstance();
        BufferBuilder buf = t.getBuilder();

        float half = pixelSize / 2f;
        // texture coordinates px: 0..1
        float u0 = 0f, v0 = 0f, u1 = 1f, v1 = 1f;

        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buf.vertex(mat, -half, -half, 0f).uv(u0, v0).endVertex();
        buf.vertex(mat,  half, -half, 0f).uv(u1, v0).endVertex();
        buf.vertex(mat,  half,  half, 0f).uv(u1, v1).endVertex();
        buf.vertex(mat, -half,  half, 0f).uv(u0, v1).endVertex();
        t.end();

        RenderSystem.disableBlend();
    }

    @SubscribeEvent
    public static void onTab(RenderGuiOverlayEvent.@NotNull Pre event) {
        if (event.getOverlay() != VanillaGuiOverlay.PLAYER_LIST.type()) return;
        if (!KillCounterConfig.modifyTabList) return;

        var minecraft = Minecraft.getInstance();
        if (!minecraft.options.keyPlayerList.isDown()) return;

        var conn = minecraft.getConnection();
        if (conn == null) return;

        // Stop vanilla drawing the TAB list
        event.setCanceled(true);

        // Draw your custom tab with KDA included
        drawCustomTab(event.getGuiGraphics());
    }

    private static void drawCustomTab(@NotNull GuiGraphics gfx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) return;

        List<PlayerInfo> playerInfos = mc.getConnection().getOnlinePlayers().stream().toList();
        int screenWidth = mc.getWindow().getGuiScaledWidth();

        // 1) Measure name widths and (optional) score widths like vanilla
        int nameMax = 0;
        int scoreMax = 0;
        for (PlayerInfo info : playerInfos) {
            int nameW = mc.font.width(getNameForDisplay(info));
            nameMax = Math.max(nameMax, nameW);

            // if scoreboard objective exists, measure its width as vanilla does
            // you may have an Objective instance to pass if you want score rendering.
            // For now we assume no objective (scoreMax stays 0), but you can plug one in.
        }

        // 2) Build sorted list: group by teamName, then by kills desc
        List<PlayerInfo> sorted = playerInfos.stream()
                .sorted((a, b) -> {
                    // get team name (fallback empty)
                    String ta = getTeamNameForInfo(a, mc);
                    String tb = getTeamNameForInfo(b, mc);
                    int cmp = ta.compareToIgnoreCase(tb);
                    if (cmp != 0) return cmp;

                    // same team -> compare kills descending
                    int ka = ClientStatsCache.get(a.getProfile().getId()).kills();
                    int kb = ClientStatsCache.get(b.getProfile().getId()).kills();
                    return Integer.compare(kb, ka); // descending
                })
                .toList();

        // 3) Column math copied/adapted from vanilla PlayerTabOverlay.render()
        int total = sorted.size();
        int rows = total;
        int cols;
        for (cols = 1; rows > 20; rows = (total + cols - 1) / cols) {
            ++cols;
        }

        boolean showAvatar = mc.isLocalServer() || mc.getConnection().getConnection().isEncrypted();

        int scoreWidth = 40; // if you have an Objective, set accordingly
        int slotWidth = Math.min(cols * ((showAvatar ? 9 : 0) + nameMax + scoreWidth + 13), screenWidth - 50) / cols;
        int startX = screenWidth / 2 - (slotWidth * cols + (cols - 1) * 5) / 2;
        int startY = 10;
        int rowHeight = 20;

        // If you have header/footer strings, you should compute them and expand l1 like vanilla.
        // For simplicity we skip header/footer handling here — add if you need it.

        // 4) Draw background box (similar to vanilla)
        int bgLeft = startX - 1;
        int bgTop = startY - 1;
        int bgRight = startX + slotWidth * cols + (cols - 1) * 5 + 1;
        int bgBottom = startY + rows * rowHeight;
        gfx.fill(bgLeft, bgTop, bgRight, bgBottom, Integer.MIN_VALUE);
        int shouldAdd = 0;

        // 5) Iterate and render each entry at computed grid positions
        for (int index = 0; index < total; ++index) {
            int colIndex = index / rows;
            int rowIndex = index % rows;

            if (colIndex == 0) shouldAdd = 0;

            int x = startX + colIndex * slotWidth + colIndex * 5;
            int y = startY + rowIndex * rowHeight + shouldAdd;

            PlayerInfo info = sorted.get(index);
            UUID uuid = info.getProfile().getId();

            // background for the slot
            int bg = getTeamColorForInfo(info, mc);
            gfx.fill(x, y, x + slotWidth, y + rowHeight - 1, bg);
            // avatar
            var team = getTeam(mc.level.getPlayerByUUID(info.getProfile().getId()));
            int avatarX = x;
            if (team.isPresent()) {
                gfx.blit(
                        team.get().getIcon(),
                        avatarX, y,
                        8, 8,
                        0, 0,
                        9, 9, 9, 9
                );
                avatarX += 11;
            }
            if (showAvatar) {
                boolean upsideDown = false;
                Player playerEntity = (mc.level != null) ? mc.level.getPlayerByUUID(uuid) : null;
                if (playerEntity != null) {
                    upsideDown = LivingEntityRenderer.isEntityUpsideDown(playerEntity);
                }
                boolean showHat = (playerEntity != null) && playerEntity.isModelPartShown(PlayerModelPart.HAT);
                // draw player face (uses vanilla helper)
                PlayerFaceRenderer.draw(gfx, info.getSkinLocation(), avatarX, y, 8, showHat, upsideDown);
                avatarX += 9;
            }

            // name (may color by team)
            String displayName = getNameForDisplay(info);
            int nameX = avatarX;
            int teamColor = -1; // default white

            Player maybePlayer = (mc.level != null) ? mc.level.getPlayerByUUID(uuid) : null;
            if (maybePlayer != null) {
                // if you store full Team object per player, fetch color here
                var teamOpt = getTeam(maybePlayer); // your method returning Optional<Team>
                if (teamOpt != null && teamOpt.isPresent()) {
                    teamColor = teamOpt.get().getColorARGB() & 0xFFFFFF; // strip alpha for draw
                }
            }

            int nameColor = (info.getGameMode() == GameType.SPECTATOR) ? -1862270977 : (teamColor | 0xFF333333);
            gfx.drawString(mc.font, displayName, nameX, y, nameColor);

            var stats = ClientStatsCache.get(uuid);
            Layout kdaLayout = prepareLayout(Optional.empty(),
                    stats.kills(), stats.assists(), stats.deaths(), false, false);

            shouldAdd = 10;
            kdaLayout.renderAt(gfx, x + 5, y + shouldAdd);

            renderPingIcon(gfx, slotWidth, x, y, info, showAvatar);
        }
    }

    private static void renderPingIcon(GuiGraphics gfx, int slotWidth, int x, int y, PlayerInfo info, boolean showAvatar) {
        int i;
        int latency = info.getLatency();
        if (latency < 0) i = 5;
        else if (latency < 150) i = 0;
        else if (latency < 300) i = 1;
        else if (latency < 600) i = 2;
        else if (latency < 1000) i = 3;
        else i = 4;

        int iconOffset = showAvatar ? 9 : 0;

        gfx.pose().pushPose();
        gfx.pose().translate(0.0F, 0.0F, 100.0F);
        // draw the ping icon relative to the right edge of the slot minus the icon width
        gfx.blit(new ResourceLocation("textures/gui/icons.png"), x + slotWidth - 10, y, 0, 176 + i * 8, 10, 8);
        gfx.pose().popPose();
    }

    /** Helper used above: get name for display (same logic as vanilla's PlayerTabOverlay#getNameForDisplay). */
    private static String getNameForDisplay(PlayerInfo info) {
        // If you customized names or want prefixes, modify here.
        return info.getTabListDisplayName() != null ? info.getTabListDisplayName().getString() : info.getProfile().getName();
    }

    /** Helper: try to fetch the Team name for a PlayerInfo using the client world player entity; fallback "" */
    private static String getTeamNameForInfo(PlayerInfo info, Minecraft mc) {
        if (mc.level == null) return "";
        Player p = mc.level.getPlayerByUUID(info.getProfile().getId());
        if (p == null) return "";
        var teamOpt = getTeam(p); // your existing getTeam(Player) that returns Optional<Team>
        return teamOpt.isPresent() ? teamOpt.get().getName() : "";
    }

    /** Helper: try to fetch the Team name for a PlayerInfo using the client world player entity; fallback "" */
    private static int getTeamColorForInfo(PlayerInfo info, Minecraft mc) {
        if (mc.level == null) return mc.options.getBackgroundColor(553648127);
        Player p = mc.level.getPlayerByUUID(info.getProfile().getId());
        if (p == null) return mc.options.getBackgroundColor(553648127);
        var teamOpt = getTeam(p); // your existing getTeam(Player) that returns Optional<Team>
        return teamOpt.map(Team::getColorARGB).orElse(mc.options.getBackgroundColor(553648127));
    }

    private static final int BASE_ICON_PX = 16;
    private static final int ICON_TEXT_GAP = 4;
    private static final int PART_GAP = 6; // gap between K / A / D parts

    /** Small struct representing one rendered part (icon + text + sizes). */
    public static final class PartInfo {
        public final ResourceLocation icon;
        public final String text;
        public final int color;      // ARGB int
        public final int iconSizePx; // how big icon should be in pixels
        public final int textWidth;  // measured text width using Minecraft font
        public final int width;      // iconSizePx + ICON_TEXT_GAP + textWidth
        public final int height;     // max(iconSizePx, fontHeight)

        private PartInfo(ResourceLocation icon, String text, int color, int iconSizePx, int textWidth, int height) {
            this.icon = icon;
            this.text = text;
            this.color = color;
            this.iconSizePx = iconSizePx;
            this.textWidth = textWidth;
            this.width = iconSizePx + ICON_TEXT_GAP + textWidth;
            this.height = height;
        }
    }

    /** Layout returned by prepareLayout(). Call renderAt(gfx, x, y) to draw it. */
    public static final class Layout {
        public final List<PartInfo> parts;
        public final int width;
        public final int height;

        private Layout(List<PartInfo> parts, int width, int height) {
            this.parts = parts;
            this.width = width;
            this.height = height;
        }

        /** Render this layout at absolute screen coords x,y (top-left). */
        public void renderAt(GuiGraphics gfx, int x, int y) {
            Minecraft mc = Minecraft.getInstance();
            int cursorX = x;
            int baseY = y;

            for (int i = 0; i < parts.size(); i++) {
                PartInfo p = parts.get(i);

                int size = p.iconSizePx;      // onscreen size (scaled)
                int tex = BASE_ICON_PX;       // original pixel size (likely 16)

                gfx.blit(
                        p.icon,
                        cursorX, baseY,
                        size, size,        // <-- OUTPUT SIZE (scaled rectangle)
                        0, 0,              // u, v
                        tex, tex,          // region width/height = full texture
                        tex, tex           // full texture size
                );

                // Draw text vertically centered relative to icon
                int textX = cursorX + p.iconSizePx + ICON_TEXT_GAP;
                int textY = baseY + Math.max(0, (p.iconSizePx - mc.font.lineHeight) / 2);

                gfx.drawString(mc.font, p.text, textX, textY, p.color);

                cursorX += p.width;

                // add gap between parts except after the last one
                if (i < parts.size() - 1) cursorX += PART_GAP;
            }
        }
    }

    // Helper: parse "#RRGGBB" -> ARGB int with full alpha
    private static int parseHexColorOrDefault(String hex, int defaultColor) {
        if (hex == null) return defaultColor;
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        try {
            int rgb = Integer.parseInt(h, 16) & 0xFFFFFF;
            return 0xFF000000 | rgb;
        } catch (Exception e) {
            return defaultColor;
        }
    }

    /**
     * Build a layout for the given stats.
     * This only *measures* and returns a Layout; it does not perform alignment or draw.
     *
     * @param kills   kill count
     * @param assists assist count
     * @param deaths  death count
     * @return Layout containing measured sizes and a renderAt(...) function
     */
    public static Layout prepareLayout(Optional<Team> team, int kills, int assists, int deaths) {
        return prepareLayout(team, kills, assists, deaths, true, true);
    }

    /**
     * Build a layout for the given stats.
     * This only *measures* and returns a Layout; it does not perform alignment or draw.
     *
     * @param kills   kill count
     * @param assists assist count
     * @param deaths  death count
     * @param headers weather or not it writes definitions infront of icons
     * @return Layout containing measured sizes and a renderAt(...) function
     */
    public static Layout prepareLayout(Optional<Team> team, int kills, int assists, int deaths, boolean headers, boolean usePositions) {
        Minecraft mc = Minecraft.getInstance();

        // Read config copies (typed lists)
        List<String> colors = KillCounterConfig.clientCounterKDAColors != null
                ? KillCounterConfig.clientCounterKDAColors
                : Arrays.asList("#00AA22", "#AABB00", "#990000");
        List<Boolean> showFlags = KillCounterConfig.clientCounterKDAShow != null
                ? KillCounterConfig.clientCounterKDAShow
                : Arrays.asList(true, true, true);

        // Per-part position/scale lists; we'll only read scale (index 3).
        List<Double> killCfg = !usePositions ? Arrays.asList(0.0, 0.0, 0.0, 0.5) :
                KillCounterConfig.clientKillHUDPositionAndSize != null ?
                        KillCounterConfig.clientKillHUDPositionAndSize : Arrays.asList(0.0, 0.0, 0.0, 0.5);
        List<Double> assistCfg = !usePositions ? Arrays.asList(0.0, 0.0, 0.0, 0.5) :
                KillCounterConfig.clientAssistHUDPositionAndSize != null ?
                        KillCounterConfig.clientAssistHUDPositionAndSize : Arrays.asList(10.0, 0.0, 0.0, 0.5);
        List<Double> deathCfg = !usePositions ? Arrays.asList(0.0, 0.0, 0.0, 0.5) :
                KillCounterConfig.clientDeathHUDPositionAndSize != null ?
                        KillCounterConfig.clientDeathHUDPositionAndSize : Arrays.asList(20.0, 0.0, 0.0, 0.5);

        // Build parts list in order K, A, D but skip parts disabled by config
        List<PartInfo> parts = new ArrayList<>();
        Function<TripleInput, PartInfo> makePart = getTripleInputPartInfoFunction(mc);
        List<TripleInput> raw;

        raw = team.map(value -> Arrays.asList(
                new TripleInput(value.getIcon(), "", toHex(value.getColorARGB()), Arrays.asList(-10.0, 0.0, 0.0, 1.0), true),
                new TripleInput(K, (headers ? "Kills: " : "") + kills, !colors.isEmpty() ? colors.get(0) : "#00AA22", killCfg, !showFlags.isEmpty() ? showFlags.get(0) : true),
                new TripleInput(A, (headers ? "Assists: " : "") + assists, colors.size() > 1 ? colors.get(1) : "#AABB00", assistCfg, showFlags.size() > 1 ? showFlags.get(1) : true),
                new TripleInput(D, (headers ? "Deaths: " : "") + deaths, colors.size() > 2 ? colors.get(2) : "#990000", deathCfg, showFlags.size() > 2 ? showFlags.get(2) : true)
        )).orElseGet(() -> Arrays.asList(
                new TripleInput(K, (headers ? "Kills: " : "") + kills, !colors.isEmpty() ? colors.get(0) : "#00AA22", killCfg, !showFlags.isEmpty() ? showFlags.get(0) : true),
                new TripleInput(A, (headers ? "Assists: " : "") + assists, colors.size() > 1 ? colors.get(1) : "#AABB00", assistCfg, showFlags.size() > 1 ? showFlags.get(1) : true),
                new TripleInput(D, (headers ? "Deaths: " : "") + deaths, colors.size() > 2 ? colors.get(2) : "#990000", deathCfg, showFlags.size() > 2 ? showFlags.get(2) : true)
        ));

        for (TripleInput t : raw) {
            if (!t.show) continue;
            parts.add(makePart.apply(t));
        }

        // compute totals
        int totalWidth = 0;
        int maxHeight = 0;
        for (int i = 0; i < parts.size(); i++) {
            PartInfo p = parts.get(i);
            totalWidth += p.width;
            if (i < parts.size() - 1) totalWidth += PART_GAP;
            maxHeight = Math.max(maxHeight, p.height);
        }
        if (parts.isEmpty()) {
            // nothing to show -> empty layout
            return new Layout(parts, 0, 0);
        }

        return new Layout(parts, totalWidth, maxHeight);
    }

    private static String toHex(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }

    private static @NotNull Function<TripleInput, PartInfo> getTripleInputPartInfoFunction(Minecraft mc) {
        int fontH = mc.font.lineHeight;

        // helper to create part info
        return (triple) -> {
            double scale = triple.cfg.get(3);
            int iconPx = Math.max(1, (int) Math.round(BASE_ICON_PX * scale));
            String text = triple.label;
            int textW = mc.font.width(text);
            int height = Math.max(iconPx, fontH);
            int color = parseHexColorOrDefault(triple.colorHex, 0xFFFFFFFF);
            return new PartInfo(triple.icon, text, color, iconPx, textW, height);
        };
    }

    /**
     * Convenience: compute layout and immediately render it aligned according to alignment enum.
     *
     * This uses AlignmentHelper.getAlignedPos(alignment, layout.width, layout.height)
     * (implement or paste the getAlignedPos function you already have).
     */
    public static void renderAligned(GuiGraphics gfx, Optional<Team> team, int kills, int assists, int deaths, KillCounterConfig.ClientConfig.Alignment alignment) {
        Layout layout = prepareLayout(team, kills, assists, deaths);
        if (layout.width == 0 || layout.height == 0) return;

        // compute aligned position (you must provide this helper)
        java.awt.Point pos = getAlignedPos(alignment, layout.width, layout.height);
        layout.renderAt(gfx, pos.x, pos.y);
    }

    public static Point getAlignedPos(ClientConfig.Alignment alignment, int elementWidth, int elementHeight) {
        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int x, y;
        int padding = 6; // safe space from edges

        switch (alignment) {

            case TOP_LEFT -> {
                x = padding;
                y = padding;
            }

            case TOP_RIGHT -> {
                x = screenW - elementWidth - padding;
                y = padding;
            }

            case BOTTOM_LEFT -> {
                x = padding;
                y = screenH - elementHeight - padding;
            }

            case BOTTOM_RIGHT -> {
                x = screenW - elementWidth - padding;
                y = screenH - elementHeight - padding;
            }

            case ABOVE_MAIN_HUD -> {
                // We'll put it slightly above the hotbar
                int hotbarHeight = 22;
                x = (screenW / 2) - (elementWidth / 2);
                y = screenH - hotbarHeight - elementHeight - 4;
            }

            default -> throw new IllegalStateException("Unknown alignment: " + alignment);
        }

        return new Point(x, y);
    }
    public record TripleInput(ResourceLocation icon, String label, String colorHex, List<Double> cfg, boolean show) {}
}
