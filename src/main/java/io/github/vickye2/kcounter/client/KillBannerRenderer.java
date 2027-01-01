package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.KillCounter;
import io.github.vickye2.kcounter.client.ui.render.Colors;
import io.github.vickye2.kcounter.client.ui.render.PanelShape;
import io.github.vickye2.kcounter.client.ui.render.TacticalRenderer;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import io.github.vickye2.kcounter.teams.Team;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.awt.Point;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static io.github.vickye2.kcounter.KillCounterConfig.clientBannerFadeStart;
import static io.github.vickye2.kcounter.KillCounterConfig.clientKillBannerAlignment;
import static io.github.vickye2.kcounter.KillCounterConfig.clientKillBannerHUDPositionAndSize;
import static io.github.vickye2.kcounter.KillCounterConfig.clientMaxShownBannerCount;
import static io.github.vickye2.kcounter.KillCounterConfig.clientShowCounter;

/**
 * Draws the kill feed in the shared tactical style and ages banners on the client tick.
 *
 * <h2>Layout of one banner (design size {@value #BANNER_WIDTH} x {@value #BANNER_HEIGHT})</h2>
 * <pre>
 *  [assist heads]  /[ killer face  NAME ] [weapon] [ NAME  victim face ]/
 * </pre>
 * The plate border shows involvement: accent if the local player scored the kill, death colour if
 * the local player died, neutral otherwise. Each half is tinted by its side (team, enemy or mob),
 * and a slanted cap bar marks each end.
 *
 * <h2>Timing</h2>
 * Banners age in {@link #onClientTick}, not per rendered frame, so duration no longer depends on
 * FPS. Position, scale, alignment, fade start and the maximum shown count still come from the
 * existing client config. Colours come from the active theme.
 *
 * <p>Lives in the {@code client} package because it reads {@link ClientStatsCache.TimedBanner}
 * members like {@link ClientEventHandlers} does.</p>
 */
@Mod.EventBusSubscriber(modid = KillCounter.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class KillBannerRenderer {

    /** Banner width in design units. */
    public static final int BANNER_WIDTH = 240;
    /** Banner height in design units. */
    public static final int BANNER_HEIGHT = 25;
    /** Vertical gap between stacked banners. */
    public static final int BANNER_SPACING = 5;

    private static final float INTRO_TICKS = 5f;
    private static final float SLIDE_DISTANCE = 24f;

    private KillBannerRenderer() {
    }

    /** Ages banners and admits queued ones; once per client tick. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!clientShowCounter) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;

        Iterator<ClientStatsCache.TimedBanner> it = ClientEventHandlers.currentBanners.iterator();
        while (it.hasNext()) {
            ClientStatsCache.TimedBanner tb = it.next();
            tb.ticksLeft--;
            if (tb.ticksLeft <= 0) it.remove();
        }
        if (ClientStatsCache.hasNextBanner()
                && ClientEventHandlers.currentBanners.size() < clientMaxShownBannerCount) {
            ClientEventHandlers.currentBanners.add(ClientStatsCache.getNextBanner());
        }
    }

    /**
     * Renders all active banners. Call from the HUD overlay event.
     *
     * @param gfx         graphics context
     * @param partialTick partial tick for smooth fading and the slide-in
     */
    public static void render(GuiGraphics gfx, float partialTick) {
        List<ClientStatsCache.TimedBanner> banners = ClientEventHandlers.currentBanners;
        if (banners.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        ClientLevel level = mc.level;
        if (me == null || level == null) return;

        List<Double> cfg = clientKillBannerHUDPositionAndSize != null
                ? clientKillBannerHUDPositionAndSize : Arrays.asList(0.0, 40.0, 1.0);
        float scale = (float) cfg.get(2).doubleValue();
        Point pos = ClientEventHandlers.getAlignedPos(clientKillBannerAlignment,
                (int) (BANNER_WIDTH * scale), (int) (BANNER_HEIGHT * scale));
        boolean fromRight = clientKillBannerAlignment.name().contains("RIGHT");
        Optional<Team> myTeam = Team.getTeam(me);

        TacticalRenderer r = TacticalRenderer.of(gfx);
        gfx.pose().pushPose();
        gfx.pose().translate(pos.x, pos.y, 0);
        gfx.pose().scale(scale, scale, 1f);
        r.setLocalScale(scale);

        int index = 0;
        for (ClientStatsCache.TimedBanner tb : banners) {
            float fadeWindow = tb.ticksStarted * (float) clientBannerFadeStart;
            float remaining = tb.ticksLeft - partialTick;
            float alpha = fadeWindow <= 0f ? 1f : Mth.clamp(remaining / fadeWindow, 0f, 1f);

            float age = tb.ticksStarted - tb.ticksLeft + partialTick;
            float intro = Mth.clamp(age / INTRO_TICKS, 0f, 1f);
            float eased = 1f - (1f - intro) * (1f - intro) * (1f - intro);
            alpha *= Math.min(1f, eased * 1.5f);

            float x = (float) cfg.get(0).doubleValue() + (1f - eased) * SLIDE_DISTANCE * (fromRight ? 1f : -1f);
            float y = (float) (cfg.get(1) + (BANNER_HEIGHT + BANNER_SPACING) * index);

            if (alpha > 0.02f) {
                r.setAlpha(alpha);
                drawBanner(r, gfx, mc, level, me, myTeam, tb, x, y);
            }
            index++;
        }
        r.setAlpha(1f);
        gfx.pose().popPose();
    }

    private static void drawBanner(TacticalRenderer r, GuiGraphics gfx, Minecraft mc, ClientLevel level,
                                   LocalPlayer me, Optional<Team> possibleTeam, ClientStatsCache.TimedBanner tb,
                                   float x, float y) {
        var p = tb.pkt;
        TacticalPalette pal = r.palette();
        final int killerId = p.killerId();
        final int victimId = p.victimId();

        boolean killerMe = me.getId() == killerId;
        boolean victimMe = me.getId() == victimId;
        boolean killerMob = p.killerIsMob();
        boolean victimMob = p.victimIsMob();
        boolean killerEnemy = possibleTeam.map(t -> !t.hasMember(level, killerId)).orElse(true);
        boolean victimEnemy = possibleTeam.map(t -> !t.hasMember(level, victimId)).orElse(true);

        int killerColor = sideColor(pal, killerMe, killerMob, killerEnemy);
        int victimColor = sideColor(pal, victimMe, victimMob, victimEnemy);

        final float w = BANNER_WIDTH;
        final float h = BANNER_HEIGHT;

        // Plate: double border coloured by involvement.
        int border = victimMe ? pal.death() : killerMe ? pal.accent() : pal.border();
        int inner = victimMe ? Colors.alpha(pal.death(), 0.45f)
                : killerMe ? Colors.alpha(pal.accent(), 0.45f) : pal.borderDim();
        PanelShape plate = r.plateShape(x, y, w, h);
        r.frame(plate, pal.surfaceDeep(), border, inner);

        // Half tints and end caps.
        float inset = r.frameInset() + 1f;
        float iy = y + inset;
        float ih = h - 2f * inset;
        float centreChipHalf = 18f;
        r.fillShape(r.slantShape(x + 6f, iy, w / 2f - centreChipHalf - 8f, ih), Colors.alpha(killerColor, 0.20f));
        r.fillShape(r.slantShape(x + w / 2f + centreChipHalf + 2f, iy, w / 2f - centreChipHalf - 8f, ih),
                Colors.alpha(victimColor, 0.20f));
        r.fillShape(r.slantShape(x + 4f, iy, 8f, ih), killerColor);
        r.fillShape(r.slantShape(x + w - 12f, iy, 8f, ih), victimColor);

        // Centre weapon chip.
        float chipW = centreChipHalf * 2f;
        float chipX = x + w / 2f - centreChipHalf;
        PanelShape chip = r.plateShape(chipX, y + 3f, chipW, h - 6f);
        r.fillShape(chip, pal.surfaceRaised());
        r.outline(chip, pal.borderDim());
        r.item(p.weaponUsed(), chipX + (chipW - 18f) / 2f, y + (h - 18f) / 2f, 18f);

        // Faces / mob glyphs and names.
        float face = 19f;
        float faceY = y + (h - face) / 2f;
        float killerFaceX = x + 13f;
        float victimFaceX = x + w - 13f - face;
        float nameMax = (chipX - 4f) - (killerFaceX + face + 5f);
        float bodyScale = Math.min(0.95f, r.ts(r.layout().fontBody()));

        String killerName;
        Entity killerRaw = level.getEntity(killerId);
        if (killerRaw instanceof Player killerP) {
            killerName = killerP.getName().getString();
            r.face(mc.getSkinManager().getInsecureSkinLocation(killerP.getGameProfile()),
                    killerFaceX, faceY, face, killerColor);
        } else if (killerRaw instanceof LivingEntity killerE) {
            killerName = killerE.getName().getString();
            drawMobGlyph(r, killerFaceX, faceY, face, killerColor, killerName);
        } else {
            killerName = p.mobName();
            drawMobGlyph(r, killerFaceX, faceY, face, killerColor, killerName);
        }
        r.textFit(killerName, killerFaceX + face + 5f, r.centeredTextY(y, h, bodyScale), nameMax,
                killerMe ? pal.accent() : killerMob ? pal.mob() : pal.textPrimary(), bodyScale, killerMe);

        String victimName;
        Entity victimRaw = level.getEntity(victimId);
        if (victimRaw instanceof Player victimP) {
            victimName = victimP.getName().getString();
            r.face(mc.getSkinManager().getInsecureSkinLocation(victimP.getGameProfile()),
                    victimFaceX, faceY, face, victimColor);
        } else if (victimRaw instanceof LivingEntity victimE) {
            victimName = victimE.getName().getString();
            drawMobGlyph(r, killerFaceX, faceY, face, killerColor, killerName);
        } else {
            victimName = p.mobName();
            drawMobGlyph(r, killerFaceX, faceY, face, killerColor, killerName);
        }

        float vScale = r.fitScale(victimName, nameMax, bodyScale, victimMe);
        r.textRight(victimName, victimFaceX - 5f, r.centeredTextY(y, h, vScale),
                victimMe ? pal.death() : victimMob ? pal.mob() : pal.textPrimary(), vScale, victimMe);

        // Assist heads: stacked two per column, growing leftwards outside the plate.
        float size = h / 2f - 2f;
        int i = 0;
        for (UUID assister : p.assists()) {
            int col = i / 2;
            int row = i % 2;
            float ax = x - (size + 3f) * (col + 1);
            float ay = y + 1f + row * (size + 1f);
            Player ap = level.getPlayerByUUID(assister);
            ResourceLocation skin = ap != null
                    ? mc.getSkinManager().getInsecureSkinLocation(ap.getGameProfile())
                    : DefaultPlayerSkin.getDefaultSkin(assister);
            r.face(skin, ax, ay, size, pal.assist());
            i++;
        }
    }

    /** Picks the side colour: local player and teammates use the team colour. */
    private static int sideColor(TacticalPalette pal, boolean isMe, boolean isMob, boolean isEnemy) {
        if (isMe) return pal.team();
        if (isMob) return pal.mob();
        return isEnemy ? pal.enemy() : pal.team();
    }

    /** Placeholder for combatants without a skin: a cut plate with the first letter of the name. */
    private static void drawMobGlyph(TacticalRenderer r, float x, float y, float size, int color, String name) {
        PanelShape s = r.cutRect(x, y, size, size, 3f);
        r.fillShape(s, Colors.alpha(color, 0.30f));
        r.outline(s, color);
        String letter = (name == null || name.isEmpty()) ? "?" : name.substring(0, 1).toUpperCase();
        float scale = 1.25f;
        r.textCentered(letter, x + size / 2f, r.centeredTextY(y, size, scale), r.palette().textPrimary(), scale, true);
    }
}