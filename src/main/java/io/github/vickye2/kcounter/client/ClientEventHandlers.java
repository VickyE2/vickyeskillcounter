package io.github.vickye2.kcounter.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.logging.LogUtils;
import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.teams.Team;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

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

    public static final List<ClientStatsCache.TimedBanner> currentBanners = new ArrayList<>();
    private static final Logger LOGGER = LogUtils.getLogger();


    @SubscribeEvent
    public static void onHud(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() != VanillaGuiOverlay.CROSSHAIR.type()) return;
        if (!clientShowCounter) return;

        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;

        var stats = ClientStatsCache.get(player.getUUID());
        var gfx = event.getGuiGraphics();
        var playerTeam = getTeam(player);

        renderAligned(gfx, playerTeam, stats.kills(), stats.assists(), stats.deaths(), clientCounterAlignment);

        // Kill banners: tactical-style renderer (ticks and draws banners).
        KillBannerRenderer.render(gfx, event.getPartialTick());
    }

    @SubscribeEvent
    public static void onRenderName(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player == Minecraft.getInstance().player) return;

        var teamOpt = getTeam(player);
        var stats = ClientStatsCache.get(player.getUUID());
        MutableComponent content = event.getContent().copy()
                .append("   ")
                .append(
                        Component.literal("K: ")
                                .setStyle(Style.EMPTY.withColor(
                                        TextColor.parseColor(clientCounterKDAColors.get(0))
                                ))
                                .append(String.valueOf(stats.kills()))
                )
                .append(
                        Component.literal("A: ")
                                .setStyle(Style.EMPTY.withColor(
                                        TextColor.parseColor(clientCounterKDAColors.get(1))
                                ))
                                .append(String.valueOf(stats.assists()))
                )
                .append(
                        Component.literal("D: ")
                                .setStyle(Style.EMPTY.withColor(
                                        TextColor.parseColor(clientCounterKDAColors.get(2))
                                ))
                                .append(String.valueOf(stats.deaths()))
                );

        event.setContent(content);


        teamOpt.ifPresent(team ->
                drawTeamIcon(event, player, team.getIcon())
        );
    }

    private static void drawTeamIcon(
            RenderNameTagEvent event,
            Player player,
            ResourceLocation texture
    ) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();

        try {
            // Match vanilla's nameplate position.
            poseStack.translate(
                    0.0D,
                    player.getNameTagOffsetY(),
                    0.0D
            );

            // Face the camera.
            poseStack.mulPose(
                    mc.getEntityRenderDispatcher().cameraOrientation()
            );

            // Match vanilla's nameplate scaling.
            poseStack.scale(-0.025F, -0.025F, 0.025F);

            // Icon dimensions are now in font pixels.
            float size = 8.0F;
            float gap = 2.0F;

            // Position the icon after the entire nameplate text.
            float x = mc.font.width(event.getContent()) / 2.0F + gap;
            float y = 0.0F;

            var matrix = poseStack.last().pose();
            var normal = poseStack.last().normal();

            VertexConsumer buffer = event.getMultiBufferSource()
                    .getBuffer(RenderType.entityTranslucent(texture));

            int light = event.getPackedLight();

            // Top-left
            buffer.vertex(matrix, x, y, 0)
                    .color(255, 255, 255, 255)
                    .uv(0, 0)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light)
                    .normal(normal, 0, 0, 1)
                    .endVertex();

            // Bottom-left
            buffer.vertex(matrix, x, y + size, 0)
                    .color(255, 255, 255, 255)
                    .uv(0, 1)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light)
                    .normal(normal, 0, 0, 1)
                    .endVertex();

            // Bottom-right
            buffer.vertex(matrix, x + size, y + size, 0)
                    .color(255, 255, 255, 255)
                    .uv(1, 1)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light)
                    .normal(normal, 0, 0, 1)
                    .endVertex();

            // Top-right
            buffer.vertex(matrix, x + size, y, 0)
                    .color(255, 255, 255, 255)
                    .uv(1, 0)
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light)
                    .normal(normal, 0, 0, 1)
                    .endVertex();

        } finally {
            poseStack.popPose();
        }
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


    // Helper: convert ARGB int to normalized floats
    private static float[] intToRGBA(int argb) {
        float a = ((argb >> 24) & 0xFF) / 255f;
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        return new float[]{r, g, b, a};
    }

    /**
     * Draw a rectangle split into two colors with a triangular divider pointing right.
     *
     * @param gui        GuiGraphics from render()
     * @param x          left
     * @param y          top
     * @param width      full width
     * @param height     full height
     * @param leftColor  ARGB int color for left side
     * @param rightColor ARGB int color for right side
     */
    public static void drawTriSplitRect(GuiGraphics gui, int x, int y, int width,
                                        int height, int leftColor, int rightColor) {
        // sanity
        if (width <= 0 || height <= 0) return;

        // 1) Draw whole background as right color
        gui.fill(x, y, x + width, y + height, rightColor);

        // 2) Draw left rectangular half
        int midX = x + width / 2;
        gui.fill(x, y, midX, y + height, leftColor);

        // 3) Draw the triangular "tongue" that points right
        // triangle points: topMid, apex, bottomMid
        float topMidX = midX;
        float topMidY = y;
        float bottomMidX = midX;
        float bottomMidY = y + height;
        float apexX = x + (int) (width * 0.75f);         // 3/4 of the width -> adjust shape
        float apexY = y + (height / 2f);

        // Get RGBA floats for left color (triangle will be same as left fill)
        float[] rgba = intToRGBA(leftColor);

        // Prepare renderer for POSITION_COLOR triangles
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        PoseStack pose = gui.pose();
        Matrix4f mat = pose.last().pose(); // com.mojang.math.Matrix4f

        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        // triangle vertex 1: topMid
        builder.vertex(mat, topMidX, topMidY, 0)
                .color(rgba[0], rgba[1], rgba[2], rgba[3]).endVertex();

        // triangle vertex 2: apex
        builder.vertex(mat, apexX, apexY, 0)
                .color(rgba[0], rgba[1], rgba[2], rgba[3]).endVertex();

        // triangle vertex 3: bottomMid
        builder.vertex(mat, bottomMidX, bottomMidY, 0)
                .color(rgba[0], rgba[1], rgba[2], rgba[3]).endVertex();

        Tesselator.getInstance().end();

        // restore default shader color (defensive)
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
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
        TeamTabRenderer.render(gfx);
    }

    private static final int BASE_ICON_PX = 16;
    private static final int ICON_TEXT_GAP = 4;
    private static final int PART_GAP = 6; // gap between K / A / D parts

    /** Small struct representing one rendered part (icon + text + sizes). */
    public static final class PartInfo {
        public final ResourceLocation icon;
        public final String text;
        public final int color;      // ARGB int
        public final List<Double> XYS;

        private PartInfo(ResourceLocation icon, String text, int color, List<Double> XYS) {
            this.icon = icon;
            this.text = text;
            this.color = color;
            this.XYS = XYS;
        }

        public int[] calculateWidthAndHeight() {
            double scale = XYS.get(2); // your "S" (scale) index

            int partWidth = (int) XYS.get(0).doubleValue();
            int partHeight = 0;

            // icon width/height (example: 16x16)
            if (icon != null) {
                int iconW = (int) (BASE_ICON_PX * scale);
                int iconH = (int) (BASE_ICON_PX * scale);
                partWidth += iconW + ICON_TEXT_GAP; // small padding
                partHeight = Math.max(partHeight, iconH);
            }

            var mc = Minecraft.getInstance();
            // text width/height
            if (!text.isEmpty()) {
                int tw = (int) (mc.font.width(text) * scale);
                int th = (int) (mc.font.lineHeight * scale);
                partWidth += tw;
                partHeight = Math.max(partHeight, th);
            }

            return new int[]{partWidth, partHeight};
        }

        @Override
        public String toString() {
            int[] size = calculateWidthAndHeight();

            return "PartInfo{" +
                    "icon='" + (icon != null ? icon.toString() : "null") + '\'' +
                    ", text='" + text + '\'' +
                    ", color=#" + String.format("%08X", color) +
                    ", XYS=" + XYS +
                    ", width=" + size[0] +
                    ", height=" + size[1] +
                    '}';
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

            for (int i = 0; i < parts.size(); i++) {
                PartInfo p = parts.get(i);

                double scale = p.XYS.get(2);
                double offsetX = p.XYS.get(0);
                double offsetY = p.XYS.get(1);

                int[] size = p.calculateWidthAndHeight();
                int partWidth = size[0];

                // Position this part
                int drawX = (int)(cursorX + offsetX);
                int drawY = (int)(y + offsetY);

                gfx.pose().pushPose();
                gfx.pose().translate(drawX, drawY, 0);
                gfx.pose().scale((float)scale, (float)scale, 1f);

                // draw icon
                gfx.blit(
                        p.icon,
                        0, 0,
                        BASE_ICON_PX, BASE_ICON_PX,
                        0, 0,
                        BASE_ICON_PX, BASE_ICON_PX,
                        BASE_ICON_PX, BASE_ICON_PX
                );

                // draw text
                int textX = BASE_ICON_PX + ICON_TEXT_GAP;
                int textY = Math.max(0, (BASE_ICON_PX - mc.font.lineHeight) / 2);

                gfx.drawString(mc.font, p.text, textX, textY, p.color);

                gfx.pose().popPose();

                // Move cursor for next part
                cursorX += partWidth + PART_GAP;
            }
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder("Layout{");
            sb.append("width=").append(width)
                    .append(", height=").append(height)
                    .append(", parts=").append(parts.size())
                    .append(" [\n");

            for (PartInfo p : parts) {
                sb.append("  ").append(p).append("\n");
            }
            sb.append("]}");
            return sb.toString();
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
        List<Double> killCfg = !usePositions ? Arrays.asList(0.0, 0.0, 0.5) :
                KillCounterConfig.clientKillHUDPositionAndSize != null ?
                KillCounterConfig.clientKillHUDPositionAndSize : Arrays.asList(0.0, 0.0, 0.5);
        List<Double> assistCfg = !usePositions ? Arrays.asList(0.0, 0.0, 0.5) :
                KillCounterConfig.clientAssistHUDPositionAndSize != null ?
                KillCounterConfig.clientAssistHUDPositionAndSize : Arrays.asList(10.0, 0.0, 0.5);
        List<Double> deathCfg = !usePositions ? Arrays.asList(0.0, 0.0, 0.5) :
                KillCounterConfig.clientDeathHUDPositionAndSize != null ?
                KillCounterConfig.clientDeathHUDPositionAndSize : Arrays.asList(20.0, 0.0, 0.5);

        // Build parts list in order K, A, D but skip parts disabled by config
        List<PartInfo> parts = new ArrayList<>();
        Function<TripleInput, PartInfo> makePart = getTripleInputPartInfoFunction(mc);
        List<TripleInput> raw;

        raw = team.map(value -> Arrays.asList(
                new TripleInput(value.getIcon(), "", toHex(value.getColorARGB()), Arrays.asList(0.0, 0.0, 1.0), true),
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

        if (parts.isEmpty()) {
            return new Layout(parts, 0, 0);
        }

        int totalWidth = 0;
        int maxHeight = 0;
        var iterator = parts.iterator();
        while (iterator.hasNext()) {
            var p = iterator.next();

            var size = p.calculateWidthAndHeight();
            totalWidth += size[0];
            maxHeight += size[1];

            if (iterator.hasNext()) totalWidth += PART_GAP;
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
            String text = triple.label;
            int color = parseHexColorOrDefault(triple.colorHex, 0xFFFFFFFF);
            return new PartInfo(triple.icon, text, color, triple.cfg);
        };
    }

    static boolean hasPrinted = false;

    /**
     * Convenience: compute layout and immediately render it aligned according to alignment enum.
     *
     * This uses AlignmentHelper.getAlignedPos(alignment, layout.width, layout.height)
     * (implement or paste the getAlignedPos function you already have).
     */
    public static void renderAligned(GuiGraphics gfx, Optional<Team> team, int kills, int assists, int deaths, KillCounterConfig.ClientConfig.Alignment alignment) {
        Layout layout = prepareLayout(team, kills, assists, deaths);
        if (layout.width == 0 || layout.height == 0) {
            if (!hasPrinted) {
                LOGGER.warn("The layout has no width and height so will be skipped: \n" + layout);
            }
            hasPrinted = !hasPrinted;
            return;
        }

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