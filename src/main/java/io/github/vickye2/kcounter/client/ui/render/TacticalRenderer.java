package io.github.vickye2.kcounter.client.ui.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.vickye2.kcounter.client.ui.theme.TacticalLayout;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import io.github.vickye2.kcounter.client.ui.theme.TacticalTheme;
import io.github.vickye2.kcounter.client.ui.theme.ThemeManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * The drawing toolkit every tactical screen and HUD element is built from.
 *
 * <p>A renderer binds a {@link GuiGraphics}, the active {@link TacticalTheme} and the current
 * {@link UiMetrics}. It exposes theme-aware primitives (frames, headers, pills, chips, bars,
 * text) and never hardcodes a colour or size, so re-theming happens entirely in
 * {@code io.github.vickye2.kcounter.client.ui.theme}.</p>
 *
 * <h2>Crispness</h2>
 * Polygons are drawn straight to the tesselator in float GUI units. Every coordinate is snapped
 * to the physical pixel grid and line thickness is a multiple of {@link UiMetrics#hairline()},
 * so borders stay one or two physical pixels wide at any GUI scale. When a caller applies its
 * own pose scale, it must tell the renderer through {@link #setLocalScale(float)}.
 *
 * <h2>Typical use</h2>
 * <pre>{@code
 * TacticalRenderer r = TacticalRenderer.of(gui);
 * PanelShape s = r.panelShape(x, y, w, h);
 * r.frame(s, r.palette().surface(), r.palette().border(), r.palette().borderDim());
 * r.headerBar(x + 4, y + 4, w - 8, 16, "Title", "right text");
 * }</pre>
 */
public final class TacticalRenderer {

    /** Visible height of a vanilla glyph line in font units (the font reports 9 with spacing). */
    private static final float GLYPH_HEIGHT = 8f;

    private final GuiGraphics gui;
    private final TacticalTheme theme;
    private final UiMetrics metrics;
    private final Font font;
    private float alpha = 1f;
    private float localScale = 1f;

    private TacticalRenderer(GuiGraphics gui, TacticalTheme theme, UiMetrics metrics) {
        this.gui = gui;
        this.theme = theme;
        this.metrics = metrics;
        this.font = Minecraft.getInstance().font;
    }

    /** @return a renderer for the active theme and the live window */
    public static TacticalRenderer of(GuiGraphics gui) {
        return new TacticalRenderer(gui, ThemeManager.current(), UiMetrics.current());
    }

    /** @return a renderer with an explicit theme and metrics (previews, tests) */
    public static TacticalRenderer of(GuiGraphics gui, TacticalTheme theme, UiMetrics metrics) {
        return new TacticalRenderer(gui, theme, metrics);
    }

    // ------------------------------------------------------------------ accessors

    /** @return the wrapped graphics context */
    public GuiGraphics gfx() {
        return gui;
    }

    /** @return the theme in use */
    public TacticalTheme theme() {
        return theme;
    }

    /** @return the palette of the theme in use */
    public TacticalPalette palette() {
        return theme.palette();
    }

    /** @return the layout tokens of the theme in use */
    public TacticalLayout layout() {
        return theme.layout();
    }

    /** @return the viewport metrics */
    public UiMetrics metrics() {
        return metrics;
    }

    /** Sets a global alpha multiplier (0..1) applied to everything drawn afterwards. */
    public void setAlpha(float alpha) {
        this.alpha = Math.max(0f, Math.min(1f, alpha));
    }

    /** @return the global alpha multiplier */
    public float alpha() {
        return alpha;
    }

    /**
     * Declares an extra uniform pose scale applied by the caller, so pixel snapping and hairlines
     * remain correct inside a scaled pose. Reset to 1 when leaving the scaled region.
     */
    public void setLocalScale(float scale) {
        this.localScale = scale <= 0f ? 1f : scale;
    }

    // ------------------------------------------------------------------ units

    /** @return a design size scaled by the viewport fit factor */
    public float uf(float design) {
        return metrics.uf(design);
    }

    /** @return {@code n} hairlines in the current local units */
    public float hair(int n) {
        return n * metrics.hairline() / localScale;
    }

    /** @return {@code v} snapped to the physical pixel grid in current local units */
    public float snap(float v) {
        double k = metrics.guiScale * localScale;
        return (float) (Math.round(v * k) / k);
    }

    /** @return the effective text scale for a font token such as {@code layout().fontBody()} */
    public float ts(float token) {
        return metrics.textScale(token);
    }

    /** @return the space a frame's borders occupy from the outer edge inward */
    public float frameInset() {
        TacticalLayout l = layout();
        return hair(l.borderThickness() + l.borderGap() + l.innerBorderThickness());
    }

    // ------------------------------------------------------------------ shapes

    /** @return a large panel shape: big chamfer in the theme's corner style, no slant */
    public PanelShape panelShape(float x, float y, float w, float h) {
        TacticalLayout l = layout();
        return PanelShape.inBounds(x, y, w, h, l.chamferCorners().cuts(uf(l.chamfer())), 0f);
    }

    /** @return a card shape: small chamfer, no slant */
    public PanelShape chamferShape(float x, float y, float w, float h) {
        TacticalLayout l = layout();
        return PanelShape.inBounds(x, y, w, h, l.chamferCorners().cuts(uf(l.chamferSmall())), 0f);
    }

    /** @return a plate shape: small chamfer plus the theme slant */
    public PanelShape plateShape(float x, float y, float w, float h) {
        TacticalLayout l = layout();
        return PanelShape.inBounds(x, y, w, h, l.chamferCorners().cuts(uf(l.chamferSmall())), l.slope());
    }

    /** @return a slanted bar: the theme slant, square corners */
    public PanelShape slantShape(float x, float y, float w, float h) {
        return PanelShape.inBounds(x, y, w, h, new float[4], layout().slope());
    }

    /** @return a rectangle with all four corners cut by {@code cut} */
    public PanelShape cutRect(float x, float y, float w, float h, float cut) {
        return PanelShape.inBounds(x, y, w, h, new float[]{cut, cut, cut, cut}, 0f);
    }

    // ------------------------------------------------------------------ fills and strokes

    /** Fills a shape with a flat colour. */
    public void fillShape(PanelShape s, int color) {
        if (s == null) return;
        drawFan(s.vertices(), color);
    }

    /** Strokes a shape's outline inward with the given thickness (GUI units). */
    public void strokeShape(PanelShape s, float thickness, int color) {
        if (s == null) return;
        PanelShape in = s.inset(thickness);
        if (in == null) {
            fillShape(s, color);
            return;
        }
        drawRing(s.vertices(), in.vertices(), color);
    }

    /** Strokes a shape with one hairline. */
    public void outline(PanelShape s, int color) {
        strokeShape(s, hair(1), color);
    }

    /**
     * Draws a shape with the theme's double border: fill, outer border, gap, inner border.
     *
     * @param s           outer shape
     * @param bg          fill colour
     * @param borderColor outer border colour
     * @param innerColor  inner border colour
     */
    public void frame(PanelShape s, int bg, int borderColor, int innerColor) {
        TacticalLayout l = layout();
        fillShape(s, bg);
        float t1 = hair(l.borderThickness());
        strokeShape(s, t1, borderColor);
        if (l.innerBorderThickness() > 0) {
            PanelShape inner = s.inset(t1 + hair(l.borderGap()));
            if (inner != null) strokeShape(inner, hair(l.innerBorderThickness()), innerColor);
        }
    }

    /** Fills an axis-aligned rectangle snapped to the pixel grid. */
    public void fillRect(float x, float y, float w, float h, int color) {
        drawFan(new float[]{x, y, x + w, y, x + w, y + h, x, y + h}, color);
    }

    /** Strokes an axis-aligned rectangle outline. */
    public void strokeRect(float x, float y, float w, float h, float t, int color) {
        fillRect(x, y, w, t, color);
        fillRect(x, y + h - t, w, t, color);
        fillRect(x, y + t, t, h - 2 * t, color);
        fillRect(x + w - t, y + t, t, h - 2 * t, color);
    }

    /** Draws a horizontal hairline divider. */
    public void divider(float x, float y, float w, int color) {
        fillRect(x, y, w, hair(1), color);
    }

    /** Draws four L-shaped corner brackets around a rectangle. */
    public void cornerBrackets(float x, float y, float w, float h, float len, int color) {
        float t = hair(2);
        fillRect(x, y, len, t, color);
        fillRect(x, y, t, len, color);
        fillRect(x + w - len, y, len, t, color);
        fillRect(x + w - t, y, t, len, color);
        fillRect(x, y + h - t, len, t, color);
        fillRect(x, y + h - len, t, len, color);
        fillRect(x + w - len, y + h - t, len, t, color);
        fillRect(x + w - t, y + h - len, t, len, color);
    }

    // ------------------------------------------------------------------ text

    /** @return the string upper-cased when the theme asks for it */
    public String label(String s) {
        return layout().uppercaseLabels() ? s.toUpperCase(Locale.ROOT) : s;
    }

    /** @return the rendered width of a string in local units */
    public float textWidth(String s, float scale, boolean bold) {
        return font.width(styled(s, bold)) * scale;
    }

    /** @return y for a glyph line of {@code scale} centred in a box starting at {@code y} */
    public float centeredTextY(float y, float h, float scale) {
        return y + (h - GLYPH_HEIGHT * scale) / 2f;
    }

    /**
     * Draws text with its top-left at {@code (x, y)}.
     *
     * @return the drawn width
     */
    public float text(String s, float x, float y, int color, float scale, boolean bold) {
        Component c = styled(s, bold);
        float w = font.width(c) * scale;
        int argb = Colors.alpha(color, alpha);
        if ((argb >>> 24) >= 4) { // vanilla treats alpha below 4 as opaque
            PoseStack ps = gui.pose();
            ps.pushPose();
            ps.translate(snap(x), snap(y), 0f);
            ps.scale(scale, scale, 1f);
            gui.drawString(font, c, 0, 0, argb, layout().textShadow());
            ps.popPose();
        }
        return w;
    }

    /** Draws text centred horizontally on {@code cx}. */
    public void textCentered(String s, float cx, float y, int color, float scale, boolean bold) {
        text(s, cx - textWidth(s, scale, bold) / 2f, y, color, scale, bold);
    }

    /** Draws text whose right edge is {@code rx}. */
    public void textRight(String s, float rx, float y, int color, float scale, boolean bold) {
        text(s, rx - textWidth(s, scale, bold), y, color, scale, bold);
    }

    /**
     * Draws text shrunk (never enlarged) so it fits {@code maxWidth}.
     *
     * @return the scale used
     */
    public float textFit(String s, float x, float y, float maxWidth, int color, float maxScale, boolean bold) {
        float scale = fitScale(s, maxWidth, maxScale, bold);
        text(s, x, y, color, scale, bold);
        return scale;
    }

    /** @return the largest scale up to {@code maxScale} at which the string fits {@code maxWidth} */
    public float fitScale(String s, float maxWidth, float maxScale, boolean bold) {
        float base = font.width(styled(s, bold));
        if (base <= 0f || maxWidth <= 0f) return maxScale;
        return Math.min(maxScale, maxWidth / base);
    }

    /** @return the string cut with "..." so it fits {@code maxWidth} at {@code scale} */
    public String ellipsize(String s, float maxWidth, float scale) {
        int maxPx = (int) (maxWidth / scale);
        if (font.width(s) <= maxPx) return s;
        return font.plainSubstrByWidth(s, Math.max(0, maxPx - font.width("..."))) + "...";
    }

    private static Component styled(String s, boolean bold) {
        MutableComponent c = Component.literal(s);
        return bold ? c.withStyle(ChatFormatting.BOLD) : c;
    }

    // ------------------------------------------------------------------ components

    /**
     * Draws a tactical header bar: slanted raised surface, primary accent block on the left,
     * title text, optional right-aligned caption and a hairline underline.
     */
    public void headerBar(float x, float y, float w, float h, String title, String rightText) {
        TacticalPalette p = palette();
        PanelShape bar = slantShape(x, y, w, h);
        fillShape(bar, p.surfaceRaised());
        float block = uf(6) + bar.shift();
        fillShape(slantShape(x, y, block, h), p.primary());
        float scale = ts(layout().fontLabel() * 1.25f);
        float ty = centeredTextY(y, h, scale);
        float tx = x + block + uf(5);
        text(label(title), tx, ty, p.textPrimary(), scale, true);
        if (rightText != null && !rightText.isEmpty()) {
            textRight(label(rightText), x + w - bar.shift() - uf(5), ty, p.textMuted(), ts(layout().fontLabel()), false);
        }
        fillRect(x + bar.shift() * 0.5f, y + h - hair(1), w - bar.shift(), hair(1), p.borderDim());
    }

    /**
     * Draws a slanted pill sized to its text.
     *
     * @return the pill width
     */
    public float pill(float x, float y, String text, int bg, int fg, float scale) {
        String t = label(text);
        float tw = textWidth(t, scale, true);
        float h = font.lineHeight * scale + uf(4);
        float w = pillWidth(text, scale);
        fillShape(plateShape(x, y, w, h), bg);
        text(t, x + (w - tw) / 2f, centeredTextY(y, h, scale), fg, scale, true);
        return w;
    }

    /** @return the width {@link #pill} will use for this text, for right-aligning pills */
    public float pillWidth(String text, float scale) {
        float h = font.lineHeight * scale + uf(4);
        return textWidth(label(text), scale, true) + uf(10) + Math.abs(layout().slope()) * h;
    }

    /** Draws a label/value chip: muted caption on the left, bold value on the right. */
    public void statChip(float x, float y, float w, float h, String label, String value, int valueColor) {
        TacticalPalette p = palette();
        PanelShape s = plateShape(x, y, w, h);
        fillShape(s, p.surfaceDeep());
        outline(s, p.borderDim());
        float ls = ts(layout().fontLabel());
        float vs = ts(layout().fontBody());
        text(label(label), s.contentLeft(uf(4)), centeredTextY(y, h, ls), p.textMuted(), ls, false);
        textRight(value, s.contentRight(uf(4)), centeredTextY(y, h, vs), valueColor, vs, true);
    }

    /**
     * Draws a keyboard hint: a bordered key cap followed by its description.
     *
     * @return the total width
     */
    public float keyCap(float x, float y, String key, String description) {
        TacticalPalette p = palette();
        float ks = ts(layout().fontLabel());
        float h = font.lineHeight * ks + uf(4);
        float kw = textWidth(key, ks, true) + uf(8);
        PanelShape cap = chamferShape(x, y, kw, h);
        fillShape(cap, p.surfaceRaised());
        outline(cap, p.border());
        text(key, x + uf(4), centeredTextY(y, h, ks), p.textPrimary(), ks, true);
        float dx = x + kw + uf(4);
        String d = label(description);
        text(d, dx, centeredTextY(y, h, ks), p.textSecondary(), ks, false);
        return kw + uf(4) + textWidth(d, ks, false);
    }

    /**
     * Draws a thin slanted progress bar.
     *
     * @param progress    0..1 fill ratio
     * @param rightToLeft anchor the fill to the right edge instead of the left
     */
    public void progressBar(float x, float y, float w, float h, float progress, int fill, int bg, boolean rightToLeft) {
        TacticalPalette p = palette();
        PanelShape box = slantShape(x, y, w, h);
        fillShape(box, bg);
        strokeShape(box, hair(1), p.border());
        float pad = hair(2);
        float ix = x + pad;
        float iy = y + pad;
        float iw = w - 2 * pad;
        float ih = h - 2 * pad;
        float fw = iw * Math.max(0f, Math.min(1f, progress));
        if (fw <= 0.5f || ih <= 0f) return;
        fillShape(slantShape(rightToLeft ? ix + iw - fw : ix, iy, fw, ih), fill);
    }

    // ------------------------------------------------------------------ images and items

    /** Draws a player's 8x8 face (with hat layer) at the given size, optionally outlined. */
    public void face(ResourceLocation skin, float x, float y, float size, int borderColor) {
        int ix = Math.round(x);
        int iy = Math.round(y);
        int is = Math.max(4, Math.round(size));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        PlayerFaceRenderer.draw(gui, skin, ix, iy, is, true, false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if ((borderColor >>> 24) != 0) {
            strokeRect(ix - hair(1), iy - hair(1), is + 2 * hair(1), is + 2 * hair(1), hair(1), borderColor);
        }
    }

    /** Draws a whole texture (any pixel size) scaled to {@code size} x {@code size}. */
    public void icon(ResourceLocation tex, float x, float y, float size) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        gui.blit(tex, Math.round(x), Math.round(y), Math.round(size), Math.round(size), 0f, 0f, 1, 1, 1, 1);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** Draws an item stack scaled so it occupies {@code size} GUI units. */
    public void item(ItemStack stack, float x, float y, float size) {
        if (stack == null || stack.isEmpty()) return;
        PoseStack ps = gui.pose();
        ps.pushPose();
        ps.translate(x, y, 0f);
        float s = size / 16f;
        ps.scale(s, s, 1f);
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        gui.renderItem(stack, 0, 0);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        ps.popPose();
    }

    // ------------------------------------------------------------------ raw polygon drawing

    private BufferBuilder begin(VertexFormat.Mode mode) {
        gui.flush(); // keep ordering with buffered vanilla draws
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(mode, DefaultVertexFormat.POSITION_COLOR);
        return builder;
    }

    private void end() {
        Tesselator.getInstance().end();
        RenderSystem.enableCull();
    }

    private void drawFan(float[] v, int color) {
        int c = Colors.alpha(color, alpha);
        int a = c >>> 24;
        if (a == 0) return;
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        BufferBuilder builder = begin(VertexFormat.Mode.TRIANGLE_FAN);
        Matrix4f mat = gui.pose().last().pose();
        for (int i = 0; i < v.length; i += 2) {
            builder.vertex(mat, snap(v[i]), snap(v[i + 1]), 0f).color(r, g, b, a).endVertex();
        }
        end();
    }

    private void drawRing(float[] outer, float[] inner, int color) {
        int c = Colors.alpha(color, alpha);
        int a = c >>> 24;
        if (a == 0) return;
        int r = (c >> 16) & 0xFF;
        int g = (c >> 8) & 0xFF;
        int b = c & 0xFF;
        BufferBuilder builder = begin(VertexFormat.Mode.QUADS);
        Matrix4f mat = gui.pose().last().pose();
        int n = outer.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            builder.vertex(mat, snap(outer[2 * i]), snap(outer[2 * i + 1]), 0f).color(r, g, b, a).endVertex();
            builder.vertex(mat, snap(outer[2 * j]), snap(outer[2 * j + 1]), 0f).color(r, g, b, a).endVertex();
            builder.vertex(mat, snap(inner[2 * j]), snap(inner[2 * j + 1]), 0f).color(r, g, b, a).endVertex();
            builder.vertex(mat, snap(inner[2 * i]), snap(inner[2 * i + 1]), 0f).color(r, g, b, a).endVertex();
        }
        end();
    }
}
