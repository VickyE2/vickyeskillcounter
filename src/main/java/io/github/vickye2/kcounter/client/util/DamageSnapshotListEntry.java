package io.github.vickye2.kcounter.client.util;

import io.github.vickye2.kcounter.client.ui.render.Colors;
import io.github.vickye2.kcounter.client.ui.render.PanelShape;
import io.github.vickye2.kcounter.client.ui.render.TacticalRenderer;
import io.github.vickye2.kcounter.client.ui.render.UiMetrics;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import io.github.vickye2.kcounter.damage.DamageTracker;
import io.github.vickye2.kcounter.damage.DamageTracker.PlayerDamageProfile.DamageSummary;
import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * One row of the KillCam damage report in the tactical style.
 *
 * <p>{@code combined[0]} is damage <em>received</em> from this source and {@code combined[1]} is
 * damage <em>dealt</em> to it; either may be null (for example a target you hit that never hit
 * you), and the identity falls back to whichever exists.</p>
 *
 * <h2>Layout (designed at {@value #DESIGN_WIDTH} units wide, scaled to the row width)</h2>
 * <pre>
 *  [ DEALT figure + total ] [ face/mob  NAME  weapon ] [ total + TAKEN figure ]
 *                           [        N HITS / KILLING BLOW        ]
 * </pre>
 * Each figure shades its six hitbox regions by share of that figure's peak hits and prints the
 * region total. Hovering a hit region queues a tooltip with the damage-type breakdown, drawn by
 * {@link #renderPendingTooltip}. Everything is drawn in design space under a uniform pose scale, so a row
 * keeps its proportions on any panel width.
 */
public class DamageSnapshotListEntry extends ContainerObjectSelectionList.Entry<DamageSnapshotListEntry> {

    /** Design width of a row in design units. */
    public static final float DESIGN_WIDTH = 230f;
    /** Design height of a row (excluding the 4-unit list gap). */
    public static final float DESIGN_HEIGHT = 56f;

    private static final float ZONE_WIDTH = 66f;
    private static final float FIG_W = 36f;
    private static final float FIG_H = 44f;
    private static final int TOOLTIP_MAX_ROWS = 8;

    /** One clickable/hoverable hitbox part, positioned relative to the figure origin. */
    private record Part(HitboxEntity.Region region, String title, float x, float y, float w, float h) {
    }

    /** Single source of truth for drawing and hit-testing the six regions. */
    private static final Part[] PARTS = {
            new Part(HitboxEntity.Region.HEAD, "Head", 13f, 0f, 10f, 10f),
            new Part(HitboxEntity.Region.TORSO, "Torso", 10f, 11f, 16f, 16f),
            new Part(HitboxEntity.Region.ARM_LEFT, "Left arm", 0f, 11f, 9f, 16f),
            new Part(HitboxEntity.Region.ARM_RIGHT, "Right arm", 27f, 11f, 9f, 16f),
            new Part(HitboxEntity.Region.LEG_LEFT, "Left leg", 10f, 28f, 7.5f, 16f),
            new Part(HitboxEntity.Region.LEG_RIGHT, "Right leg", 18.5f, 28f, 7.5f, 16f)
    };

    /**
     * Immutable, precomputed view of one figure: per-part hit totals, their compact labels and the
     * damage-type breakdown sorted by hits (descending). Built once per summary so the per-frame
     * path does no stream work or allocation.
     */
    private static final class FigureData {
        final int[] totals = new int[PARTS.length];
        final String[] labels = new String[PARTS.length];
        final List<List<Map.Entry<String, Integer>>> breakdown = new ArrayList<>(PARTS.length);
        int max = 1;

        FigureData(Map<HitboxEntity.Region, Map<String, Integer>> regions) {
            for (int i = 0; i < PARTS.length; i++) {
                Map<String, Integer> byType = regions == null ? null : regions.get(PARTS[i].region());
                List<Map.Entry<String, Integer>> rows = new ArrayList<>();
                int sum = 0;
                if (byType != null) {
                    for (Map.Entry<String, Integer> e : byType.entrySet()) {
                        Integer hits = e.getValue();
                        if (hits == null || hits <= 0) continue;
                        rows.add(Map.entry(prettify(e.getKey()), hits));
                        sum += hits;
                    }
                    rows.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()));
                }
                breakdown.add(rows);
                totals[i] = sum;
                labels[i] = sum > 0 ? compact(sum) : "";
                max = Math.max(max, sum);
            }
        }
    }

    /** What the hovered part shows; drawn after the list so it is not clipped or overdrawn. */
    private record Tip(String side, String title, List<Map.Entry<String, Integer>> rows, int total, int accent) {
    }

    private static Tip pendingTip;

    public final DamageSummary[] combined;
    private final UUID otherPlayer;
    private final DamageSnapshotList list;
    private final UUID mainOwner;
    private ResourceLocation skinTex;
    private Entity killerEntity;
    private boolean resolved;

    // Computed once in prepare(); the per-frame path only reads these.
    private boolean prepared;
    private FigureData dealtFig;
    private FigureData takenFig;
    private String dealtText = "";
    private String takenText = "";
    private String nameUpper = "";
    private String statusText = "";
    private ItemStack weaponStack = ItemStack.EMPTY;
    private String damageTypeLabel;

    /**
     * @param otherPlayer the other party of the exchange
     * @param combined    {@code [received, dealt]} summaries
     * @param owner       the player the report belongs to
     * @param list        the owning list
     */
    public DamageSnapshotListEntry(UUID otherPlayer, DamageSummary[] combined, UUID owner, DamageSnapshotList list) {
        this.otherPlayer = otherPlayer;
        this.combined = combined;
        this.list = list;
        this.mainOwner = owner;
    }

    private DamageSummary primary() {
        return combined[0] != null ? combined[0] : combined[1];
    }

    private void resolveEntity(Minecraft mc) {
        if (resolved || mc.level == null) return;
        resolved = true;
        DamageSummary s = primary();
        if (s == null) return;
        if (s.entityIsPlayer && s.entityUuid != null) {
            killerEntity = mc.level.getPlayerByUUID(s.entityUuid);
        }
        if (killerEntity == null && s.entityType != null && !s.entityType.isEmpty()) {
            try {
                ResourceLocation typeId = ResourceLocation.parse(s.entityType);
                EntityType<?> et = ForgeRegistries.ENTITY_TYPES.getValue(typeId);
                if (et != null) {
                    Entity tmp = et.create(mc.level);
                    if (tmp instanceof LivingEntity living) {
                        living.setCustomName(Component.literal(
                                s.entityName != null && !s.entityName.isEmpty() ? s.entityName : "MOB"));
                        killerEntity = living;
                    }
                }
            } catch (Exception ignored) {
                // unknown entity type: fall back to a text-only row
            }
        }
    }

    /** Builds every value that does not change between frames. */
    private void prepare(boolean self) {
        if (prepared) return;
        prepared = true;
        DamageSummary primary = primary();
        if (combined[1] != null) {
            dealtFig = new FigureData(combined[1].regionsHit);
            dealtText = compact(combined[1].totalDamage);
        }
        if (combined[0] != null) {
            takenFig = new FigureData(combined[0].regionsHit);
            takenText = compact(combined[0].totalDamage);
        }
        nameUpper = resolveName(self).toUpperCase(Locale.ROOT);
        boolean killingBlow = combined[0] != null && combined[0].wasKillingShot;
        statusText = killingBlow ? "Killing blow"
                : self ? "Self damage"
                  : primary.totalHits + (primary.totalHits == 1 ? " hit" : " hits");
        var last = lastOrNull(primary.damageList);
        if (last != null) {
            if (last.weaponUsed != null && !last.weaponUsed.isEmpty()) {
                weaponStack = last.weaponUsed.copy();
                weaponStack.setCount(1);
            } else if (last.damageType != null) {
                damageTypeLabel = last.damageType.toUpperCase(Locale.ROOT);
            }
        }
    }

    @Override
    public void renderBack(@NotNull GuiGraphics gui, int index, int y, int x, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTicks) {
        // intentionally empty: the card is drawn in render()
    }

    @Override
    public void render(@NotNull GuiGraphics gui, int index, int top, int left, int width, int height,
                       int mouseX, int mouseY, boolean hovered, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        resolveEntity(mc);
        DamageSummary primary = primary();
        if (primary == null || mc.level == null) return;
        boolean self = otherPlayer.equals(mainOwner);
        prepare(self);

        TacticalRenderer r = TacticalRenderer.of(gui);
        TacticalPalette pal = r.palette();

        float s = width / DESIGN_WIDTH;
        float w = DESIGN_WIDTH;
        float h = height / s;
        boolean killingBlow = combined[0] != null && combined[0].wasKillingShot;

        gui.pose().pushPose();
        gui.pose().translate(left, top, 0f);
        gui.pose().scale(s, s, 1f);
        r.setLocalScale(s);

        // ---- card -------------------------------------------------------------
        PanelShape card = r.chamferShape(0, 0, w, h);
        int bg = self ? Colors.mix(pal.surfaceDeep(), pal.team(), 0.22f)
                : hovered ? pal.surfaceRaised() : pal.surfaceDeep();
        r.fillShape(card, bg);
        r.strokeShape(card, r.hair(1), killingBlow ? pal.death() : self ? pal.team() : pal.borderDim());

        float cx = w / 2f;
        float figY = (h - FIG_H) / 2f;

        // ---- zones: dealt (left) and taken (right) ----------------------------------
        // Mouse in design space; only meaningful while this row is the hovered one.
        float mx = (mouseX - left) / s;
        float my = (mouseY - top) / s;

        if (!self && dealtFig != null) {
            float figX = 6f;
            drawFigure(r, dealtFig, figX, figY, pal.kill(), hovered, mx, my, "Dealt");
            r.text("DEALT", figX + FIG_W + 3f, figY + 2f, pal.textMuted(), 0.6f, false);
            r.text(dealtText, figX + FIG_W + 3f, figY + 12f, pal.kill(), 1.0f, true);
        }
        if (takenFig != null) {
            float figX = w - 6f - FIG_W;
            drawFigure(r, takenFig, figX, figY, pal.death(), hovered, mx, my, "Taken");
            r.textRight("TAKEN", figX - 3f, figY + 2f, pal.textMuted(), 0.6f, false);
            r.textRight(takenText, figX - 3f, figY + 12f, pal.death(), 1.0f, true);
        }

        // ---- centre: name, face / mob, weapon, status -------------------------------
        float centreW = w - 2f * ZONE_WIDTH - 4f;
        float nameScale = r.fitScale(nameUpper, centreW, 1.0f, true);
        r.textCentered(nameUpper, cx, 5f, self ? pal.team() : pal.textPrimary(), nameScale, true);

        float faceSize = 24f;
        float faceX = cx - 28f;
        float faceY = 17f;
        if (!self && killerEntity instanceof Player p) {
            if (skinTex == null) skinTex = mc.getSkinManager().getInsecureSkinLocation(p.getGameProfile());
            r.face(skinTex, faceX, faceY, faceSize, pal.borderDim());
        } else if (!self && killerEntity instanceof LivingEntity living) {
            drawMob(gui, living, left, top, width, height, cx - 16f, 46f);
        } else if (!self && primary.entityIsPlayer && primary.entityUuid != null) {
            r.face(DefaultPlayerSkin.getDefaultSkin(primary.entityUuid), faceX, faceY, faceSize, pal.borderDim());
        }

        float itemX = cx + 6f;
        if (!weaponStack.isEmpty()) {
            r.item(weaponStack, itemX, 18f, 22f);
        } else if (damageTypeLabel != null) {
            r.textFit(damageTypeLabel, itemX - 4f, 25f, 34f, pal.textMuted(), 0.75f, false);
        }

        float ps = 0.7f;
        float pw = r.pillWidth(statusText, ps);
        r.pill(cx - pw / 2f, h - 14f, statusText, killingBlow ? pal.death() : pal.surfaceRaised(),
                killingBlow ? pal.textOnAccent() : pal.textSecondary(), ps);

        r.setLocalScale(1f);
        gui.pose().popPose();
    }

    private String resolveName(boolean self) {
        if (self) return "SELF";
        if (killerEntity != null) return killerEntity.getName().getString();
        DamageSummary s = primary();
        if (s.entityName != null && !s.entityName.isEmpty()) return s.entityName;
        var last = lastOrNull(s.damageList);
        return last != null && last.damageType != null ? last.damageType : "UNKNOWN";
    }

    private static <T> T lastOrNull(List<T> l) {
        return l == null || l.isEmpty() ? null : l.get(l.size() - 1);
    }

    /**
     * Draws a front-facing hitbox figure, shades each region by its share of the figure's peak,
     * outlines the hovered region and queues its tooltip.
     *
     * @param hovered whether the mouse is over this row (gates hit-testing)
     * @param mx      mouse x in row design space
     * @param my      mouse y in row design space
     * @param side    "Dealt" or "Taken", shown in the tooltip
     */
    private static void drawFigure(TacticalRenderer r, FigureData fig, float x, float y, int accent,
                                   boolean hovered, float mx, float my, String side) {
        TacticalPalette pal = r.palette();
        for (int i = 0; i < PARTS.length; i++) {
            Part p = PARTS[i];
            float px = x + p.x();
            float py = y + p.y();
            int value = fig.totals[i];
            float t = value / (float) fig.max;
            int fill = value <= 0
                    ? Colors.alpha(pal.surfaceRaised(), 0.8f)
                    : Colors.mix(Colors.mix(pal.surfaceRaised(), accent, 0.3f), accent, t);
            r.fillShape(r.cutRect(px, py, p.w(), p.h(), 1.2f), fill);

            if (value > 0) {
                String text = fig.labels[i];
                float scale = r.fitScale(text, p.w() - 1.5f, 0.6f, true);
                r.textCentered(text, px + p.w() / 2f, r.centeredTextY(py, p.h(), scale),
                        t > 0.55f ? pal.textOnAccent() : pal.textPrimary(), scale, true);

                if (hovered && mx >= px && mx < px + p.w() && my >= py && my < py + p.h()) {
                    r.strokeShape(r.cutRect(px, py, p.w(), p.h(), 1.2f), r.hair(1), pal.textPrimary());
                    pendingTip = new Tip(side, p.title(), fig.breakdown.get(i), value, accent);
                }
            }
        }
    }

    /**
     * Draws the tooltip queued by the hovered figure part, then clears it. Call once per frame
     * from the owning screen after the list has rendered, so it is not clipped by the list's
     * scissor or covered by later rows.
     *
     * @param gui    graphics context
     * @param mouseX mouse x in GUI units
     * @param mouseY mouse y in GUI units
     */
    public static void renderPendingTooltip(GuiGraphics gui, int mouseX, int mouseY) {
        Tip tip = pendingTip;
        pendingTip = null;
        if (tip == null) return;

        TacticalRenderer r = TacticalRenderer.of(gui);
        TacticalPalette pal = r.palette();
        float ls = r.ts(r.layout().fontLabel());
        float bs = r.ts(r.layout().fontBody());
        float pad = r.uf(6);
        float inset = r.frameInset();
        float headH = r.uf(14);
        float rowH = r.uf(11);
        float colGap = r.uf(12);

        int shown = Math.min(TOOLTIP_MAX_ROWS, tip.rows().size());
        int extra = tip.rows().size() - shown;

        String title = r.label(tip.side() + " / " + tip.title());
        String totalText = tip.total() + (tip.total() == 1 ? " hit" : " hits");
        float contentW = r.textWidth(title, ls, true) + colGap + r.textWidth(r.label(totalText), ls, false);
        for (int i = 0; i < shown; i++) {
            var e = tip.rows().get(i);
            contentW = Math.max(contentW,
                    r.textWidth(e.getKey(), bs, false) + colGap + r.textWidth("x" + e.getValue(), bs, true));
        }

        float w = contentW + 2f * (pad + inset);
        float h = 2f * (pad + inset) + headH + r.uf(3) + shown * rowH + (extra > 0 ? rowH : 0f);
        UiMetrics m = r.metrics();
        float x = mouseX + r.uf(10);
        float y = mouseY + r.uf(10);
        if (x + w > m.width - m.margin) x = mouseX - w - r.uf(6);
        x = Math.max(m.margin, x);
        y = Math.max(m.margin, Math.min(y, m.height - m.margin - h));

        gui.pose().pushPose();
        gui.pose().translate(0f, 0f, 400f); // above items and rows

        PanelShape panel = r.chamferShape(x, y, w, h);
        r.frame(panel, pal.surfaceDeep(), pal.border(), pal.borderDim());

        float cx = x + inset + pad;
        float cw = w - 2f * (inset + pad);
        float cy = y + inset + pad;
        r.fillShape(r.slantShape(cx, cy, cw, headH), pal.surfaceRaised());
        r.fillShape(r.slantShape(cx, cy, r.uf(4) + r.layout().slope() * headH, headH), tip.accent());
        float hy = r.centeredTextY(cy, headH, ls);
        r.text(title, cx + r.uf(9), hy, pal.textPrimary(), ls, true);
        r.textRight(r.label(totalText), cx + cw - r.uf(3), hy, pal.textMuted(), ls, false);

        float ry = cy + headH + r.uf(3);
        for (int i = 0; i < shown; i++) {
            var e = tip.rows().get(i);
            float share = e.getValue() / (float) tip.total();
            r.fillRect(cx, ry, cw * share, rowH - r.hair(1), Colors.alpha(tip.accent(), 0.22f));
            float ty = r.centeredTextY(ry, rowH, bs);
            r.text(e.getKey(), cx + r.uf(3), ty, pal.textPrimary(), bs, false);
            r.textRight("x" + e.getValue(), cx + cw - r.uf(3), ty, tip.accent(), bs, true);
            ry += rowH;
        }
        if (extra > 0) {
            r.text("+" + extra + " more", cx + r.uf(3), r.centeredTextY(ry, rowH, ls), pal.textMuted(), ls, false);
        }
        gui.pose().popPose();
    }

    /** "minecraft:player_attack" becomes "Player Attack". */
    private static String prettify(String raw) {
        if (raw == null || raw.isEmpty()) return "Unknown";
        String s = raw.substring(raw.lastIndexOf(':') + 1).replace('_', ' ').replace('.', ' ').trim();
        if (s.isEmpty()) return "Unknown";
        StringBuilder out = new StringBuilder(s.length());
        boolean up = true;
        for (char c : s.toCharArray()) {
            out.append(up ? Character.toUpperCase(c) : c);
            up = c == ' ';
        }
        return out.toString();
    }

    /** Renders a mob model sized to roughly 28 design units, clipped to the row. */
    private static void drawMob(GuiGraphics gui, LivingEntity entity, int left, int top, int width, int height,
                                float dx, float feetY) {
        float entityHeight = Math.max(0.4f, entity.getBbHeight());
        int scale = (int) Math.max(6f, Math.min(24f, 28f / entityHeight));
        gui.enableScissor(left, top, left + width, top + height);
        InventoryScreen.renderEntityInInventoryFollowsAngle(gui, Math.round(dx), Math.round(feetY),
                scale, 0f, 0f, entity);
        gui.disableScissor();
    }

    /** 0..999 as is (one decimal below 100 when fractional), then "1k", "1M". */
    private static String compact(float v) {
        if (v >= 1_000_000f) return (int) (v / 1_000_000f) + "M";
        if (v >= 1000f) return (int) (v / 1000f) + "k";
        if (v >= 100f || v == (float) Math.floor(v)) return Integer.toString(Math.round(v));
        return String.format(Locale.ROOT, "%.1f", v);
    }

    @Override
    public @NotNull List<? extends GuiEventListener> children() {
        return Collections.emptyList();
    }

    @Override
    public @NotNull List<? extends NarratableEntry> narratables() {
        return Collections.emptyList();
    }

    /** Advances per-tick state (none currently). */
    public void tick() {
    }
}