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
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.GameType;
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

        List<String> colors = KillCounterConfig.clientKillBannerColors != null
                ? KillCounterConfig.clientKillBannerColors
                : Arrays.asList("#48ECEE", "#BB1111", "#AAAA44", "#CCCC00", "#FFFFFF");

        var BANNER_WIDTH = 240;
        var BANNER_HEIGHT = 25;
        var PLAYER_HEAD_SIZE = BANNER_HEIGHT - 2;
        var SPACING = 5;
        List<Double> bannerCfg = clientKillBannerHUDPositionAndSize != null ?
                clientKillBannerHUDPositionAndSize : Arrays.asList(0.0, 40.0, 1.0);
        var pos = getAlignedPos(clientKillBannerAlignment,
                (int) (BANNER_WIDTH * bannerCfg.get(2)), (int) (BANNER_HEIGHT * bannerCfg.get(2)));

        Iterator<ClientStatsCache.TimedBanner> iter = currentBanners.iterator();
        while (iter.hasNext()) {
            ClientStatsCache.TimedBanner tb = iter.next();

            if (!mc.isPaused()) {
                tb.ticksLeft--;
                if (tb.ticksLeft <= 0) {
                    iter.remove();
                }
            }
        }

        if (ClientStatsCache.hasNextBanner()) {
            if (!(currentBanners.size() >= clientMaxShownBannerCount)) {
                var pkt = ClientStatsCache.getNextBanner();
                currentBanners.add(pkt);
            }
        }

        int index = 0;

        // move origin to your HUD position, then scale all drawing
        float SCALE = (float) bannerCfg.get(2).doubleValue();
        gfx.pose().pushPose();
        gfx.pose().translate(pos.x, pos.y, 0);
        gfx.pose().scale(SCALE, SCALE, SCALE);

        for (ClientStatsCache.TimedBanner pkt : currentBanners) {
            var teamColor = parseHexColorOrDefault(colors.get(0), 0xFF48ECEE);
            var enemyColor = parseHexColorOrDefault(colors.get(1), 0xFFBB1111);
            var assistColor = parseHexColorOrDefault(colors.get(2), 0xFFAAAA44);
            var enemyIsMobColor = parseHexColorOrDefault(colors.get(3), 0xFFCCCC00);
            var weaponColor = parseHexColorOrDefault(colors.get(4), 0xFFFFFFFF);

            var leftIsEnemy = true;
            var rightIsEnemy = true;

            var rightIsMe = false;
            var leftIsMe = false;

            var rightIsMob = true;
            var leftIsMob = true;

            final int fadeInStartTick = (int) (pkt.ticksStarted * clientBannerFadeStart);
            final int fadeInEndTick = 0;
            int ticksInFadeWindow = pkt.ticksLeft - fadeInEndTick;
            int fadeDuration = fadeInStartTick - fadeInEndTick;
            float rawAlpha = (float) ticksInFadeWindow / (float) fadeDuration;
            float BANNER_ALPHA = Mth.clamp(rawAlpha, 0.0f, 1.0f);

            int xPos = (int) bannerCfg.get(0).doubleValue();
            int yPos = (int) (bannerCfg.get(1) + ((BANNER_HEIGHT + SPACING) * index));

            if (playerTeam.isPresent()) {
                rightIsEnemy = !playerTeam.get().hasMember(pkt.pkt.victimId());
                leftIsEnemy = !playerTeam.get().hasMember(pkt.pkt.killerId());
            }
            rightIsMob = pkt.pkt.victimIsMob();
            leftIsMob = pkt.pkt.killerIsMob();
            rightIsMe = pkt.pkt.victimId() == mc.player.getUUID();
            leftIsMe = pkt.pkt.killerId() == mc.player.getUUID();

            RenderSystem.setShaderColor(1f, 1f, 1f, BANNER_ALPHA);

            drawTriSplitRect(gfx, xPos, yPos,
                    BANNER_WIDTH, BANNER_HEIGHT,
                    leftIsMe ? teamColor : leftIsMob ? enemyIsMobColor : leftIsEnemy ? enemyColor : teamColor,
                    rightIsMe ? teamColor : rightIsMob ? enemyIsMobColor : leftIsEnemy && rightIsEnemy ? enemyColor & 0xFF444444 : rightIsEnemy ? enemyColor : teamColor);

            {
                var killerP = mc.level.getPlayerByUUID(pkt.pkt.killerId());
                if (killerP != null) {
                    var killerProfile = killerP.getGameProfile();
                    drawPlayerFace(gfx, mc.getSkinManager().getInsecureSkinLocation(killerProfile),
                            true, false, xPos + 1, yPos + 1, PLAYER_HEAD_SIZE, BANNER_ALPHA
                    );

                    RenderSystem.setShaderColor(1f, 1f, 1f, BANNER_ALPHA);
                    gfx.drawString(mc.font, killerP.getName(), xPos + 50,
                            yPos + (BANNER_HEIGHT / 2) - 5, 0xFFFFFFFF);
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                } else {
                    if (!leftIsMob) {
                        drawPlayerFace(gfx, DefaultPlayerSkin.getDefaultSkin(pkt.pkt.killerId()),
                                true, false, xPos + 1, yPos + 1, PLAYER_HEAD_SIZE, BANNER_ALPHA
                        );
                    }
                    RenderSystem.setShaderColor(1f, 1f, 1f, BANNER_ALPHA);
                    gfx.drawString(mc.font, pkt.pkt.mobName(), xPos + 50,
                            yPos + (BANNER_HEIGHT / 2) - 5, 0xFFFFFFFF);
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                }
            }
            {
                var victimP = mc.level.getPlayerByUUID(pkt.pkt.victimId());
                if (victimP != null) {
                    var victimProfile = victimP.getGameProfile();
                    drawPlayerFace(gfx, mc.getSkinManager().getInsecureSkinLocation(victimProfile),
                            true, false, xPos + BANNER_WIDTH - PLAYER_HEAD_SIZE - 1,
                            yPos + 1, PLAYER_HEAD_SIZE, BANNER_ALPHA
                    );
                    RenderSystem.setShaderColor(1f, 1f, 1f, BANNER_ALPHA);
                    gfx.drawString(mc.font, victimP.getName(), xPos + BANNER_WIDTH - 50,
                            yPos + (BANNER_HEIGHT / 2) - 5, 0xFFFFFFFF);
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                } else {
                    if (!rightIsMob) {
                        drawPlayerFace(gfx, DefaultPlayerSkin.getDefaultSkin(pkt.pkt.victimId()),
                                true, false, xPos + BANNER_WIDTH - PLAYER_HEAD_SIZE - 1,
                                yPos + 1, PLAYER_HEAD_SIZE, BANNER_ALPHA
                        );
                    }
                    RenderSystem.setShaderColor(1f, 1f, 1f, BANNER_ALPHA);
                    gfx.drawString(mc.font, pkt.pkt.mobName(), xPos + BANNER_WIDTH - 50,
                            yPos + (BANNER_HEIGHT / 2) - 5, 0xFFFFFFFF);
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                }
            }

            {
                AtomicInteger indexP = new AtomicInteger(1);
                AtomicInteger xPosYInc = new AtomicInteger(0);

                pkt.pkt.assists().forEach(assister -> {
                    var assisterP = mc.level.getPlayerByUUID(assister);

                    var size = (BANNER_HEIGHT / 2) - 2;

                    if (indexP.get() % 2 == 1 && indexP.get() != 1) {
                        xPosYInc.addAndGet(size + 4);
                    }

                    var xPosP = xPos - ((size + 2) + (xPosYInc.get()));
                    var yPosP = yPos + (indexP.get() % 2 == 0 ? 2 : 0);
                    RenderSystem.setShaderColor(1f, 1f, 1f, BANNER_ALPHA);
                    gfx.fill(xPosP - 1, yPosP, xPosP + size + 1, yPosP + size + 2,
                            assistColor);
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

                    if (assisterP != null) {
                        var assisterProfile = assisterP.getGameProfile();
                        drawPlayerFace(gfx, mc.getSkinManager().getInsecureSkinLocation(assisterProfile),
                                true, false,
                                xPosP, yPosP + 1, size, BANNER_ALPHA
                        );
                    } else {
                        drawPlayerFace(gfx, DefaultPlayerSkin.getDefaultSkin(assister),
                                true, false,
                                xPosP, yPosP + 1, size, BANNER_ALPHA
                        );
                    }
                    indexP.getAndIncrement();
                });
            }

            float itemScale = 1.4f;
            gfx.pose().pushPose();


            gfx.pose().translate(xPos + (BANNER_WIDTH / 2f), yPos + (BANNER_HEIGHT / 2f), 100f);
            gfx.pose().scale(itemScale, itemScale, itemScale);

            Lighting.setupForFlatItems();
            RenderSystem.enableDepthTest();

            int color = weaponColor;
            float ignored = ((color >> 24) & 0xFF) / 255f;
            float r = ((color >> 16) & 0xFF) / 255f;
            float g = ((color >> 8) & 0xFF) / 255f;
            float b = (color & 0xFF) / 255f;
            if (((color >> 24) & 0xFF) == 0) ignored = 1.0f;

            RenderSystem.setShaderColor(r, g, b, BANNER_ALPHA);

            ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
            BakedModel model = itemRenderer.getModel(pkt.pkt.weaponUsed(), null, null, 0);

            int packedLight = 15728880;
            itemRenderer.render(pkt.pkt.weaponUsed(), ItemDisplayContext.GUI,
                    false, gfx.pose(), gfx.bufferSource(), packedLight, OverlayTexture.NO_OVERLAY, model);

            gfx.bufferSource().endBatch();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            gfx.pose().popPose();


            index++;
        }
        gfx.pose().popPose();
    }

    private static void drawPlayerFace(
            GuiGraphics gui,
            ResourceLocation tex,
            boolean hat,
            boolean upsideDown,
            int x, int y,
            int size,
            float alpha
    ) {
        // size is the desired on-screen pixel size (square). Skin face is 8x8 in texture.
        float scale = size / 8f;

        gui.pose().pushPose();

        // scale first (so subsequent translate uses "unscaled" units)
        gui.pose().scale(scale, scale, 1f);

        // translate in unscaled space
        gui.pose().translate(x / scale, y / scale, 0);

        // optional debug: draw the destination rect in unscaled coords (uncomment to debug)
        // gui.fill(0, 0, 8, 8, 0x44FF0000);

        drawFaceAndHat(gui, tex, 0, 0, hat, upsideDown, alpha);

        gui.pose().popPose();
    }

    private static void drawFaceAndHat(GuiGraphics gui,
                                       ResourceLocation tex,
                                       int destX, int destY,
                                       boolean hat,
                                       boolean upsideDown,
                                       float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);

        int textureWidth = 64; // Standard Minecraft skin width
        int textureHeight = 64; // Standard Minecraft skin height
        int regionSize = 8; // The size of the face/hat region

        // Face UV (u=8, v=8)
        int faceU = 8, faceV = 8;
        // Hat overlay UV (u=40, v=8)
        int hatU = 40, hatV = 8;

        if (!upsideDown) {
            // Use the overload with explicit texture dimensions (srcX, srcY, srcWidth, srcHeight, destWidth, destHeight, textureWidth, textureHeight)
            // Wait, no, GuiGraphics blit overloads are different. They assume 256x256 by default.
            // You need to use gui.blit with 8 arguments:
            // gui.blit(tex, destX, destY, u, v, width, height, textureWidth, textureHeight)

            // Let's assume the simpler 8-argument overload is what you need:
            gui.blit(tex, destX, destY, faceU, faceV, regionSize, regionSize, textureWidth, textureHeight);
            if (hat) {
                gui.blit(tex, destX, destY, hatU, hatV, regionSize, regionSize, textureWidth, textureHeight);
            }

        } else {
            // The upside-down logic gets more complex with explicit texture dimensions using blit
            // You might need to use the more flexible drawTexture method if the standard blit is limiting.

            // If you want to keep the upside-down logic, you will likely need to manage the projection matrix yourself
            // or use a different rendering utility that handles UV mapping better with scaling.

            // For the non-upside down case:
            // gui.blit(tex, destX, destY, u, v, width, height, textureWidth, textureHeight);
        }

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }



    @SubscribeEvent
    public static void onRenderName(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (player == Minecraft.getInstance().player) return;

        var teamOpt = getTeam(player);
        var stats = ClientStatsCache.get(player.getUUID());
        event.setContent(
                Component.literal(event.getContent().getString())
                        .append("   ")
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
        if (mc.level == null) return;

        List<PlayerInfo> playerInfos = mc.getConnection().getOnlinePlayers().stream().toList();
        int screenWidth = mc.getWindow().getGuiScaledWidth();

        // 1) Measure name widths and (optional) score widths like vanilla
        int nameMax = 0;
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
        int rowHeight = 25;

        // If you have header/footer strings, you should compute them and expand l1 like vanilla.
        // For simplicity we skip header/footer handling here — add if you need it.

        // 4) Draw background box (similar to vanilla)
        int bgLeft = startX - 1;
        int bgTop = startY - 1;
        int bgRight = startX + slotWidth * cols + (cols - 1) * 5 + 1;
        int bgBottom = startY + rows * rowHeight;
        gfx.fill(bgLeft, bgTop, bgRight, bgBottom, Integer.MIN_VALUE);

        // 5) Iterate and render each entry at computed grid positions
        for (int index = 0; index < total; ++index) {
            int colIndex = index / rows;
            int rowIndex = index % rows;

            int x = startX + colIndex * slotWidth + colIndex * 5;
            int y = startY + rowIndex * rowHeight;

            PlayerInfo info = sorted.get(index);
            UUID uuid = info.getProfile().getId();

            // background for the slot
            int bg = getTeamColorForInfo(info, mc);
            gfx.fill(x, y, x + slotWidth, y + rowHeight - 1, bg);
            y += 3;
            // avatar
            var team = getTeam(mc.level.getPlayerByUUID(info.getProfile().getId()));
            int avatarX = x + 3;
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

            kdaLayout.renderAt(gfx, x + 3, y + 10);

            renderPingIcon(gfx, slotWidth, x - 3, y, info, showAvatar);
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
        gfx.blit(ResourceLocation.parse("textures/gui/icons.png"), x + slotWidth - 10, y, 0, 176 + i * 8, 10, 8);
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
