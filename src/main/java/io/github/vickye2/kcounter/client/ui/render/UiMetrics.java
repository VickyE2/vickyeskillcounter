package io.github.vickye2.kcounter.client.ui.render;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

/**
 * Snapshot of the current viewport and GUI scale. Create one per frame (or in {@code init()})
 * via {@link #current()}.
 *
 * <p>{@code GuiGraphics} works in GUI-scaled units, so one unit is {@link #guiScale} physical
 * pixels. This class provides:</p>
 * <ul>
 *   <li>{@link #fit}: shrink factor (0.6..1.0) from the viewport size against 480x270, so layouts
 *       designed at the reference size shrink instead of clipping on high GUI scales.</li>
 *   <li>{@link #snap(float)}: aligns a coordinate to the physical pixel grid for crisp edges.</li>
 *   <li>{@link #hairline()}: the thinnest line that looks right at this GUI scale.</li>
 * </ul>
 */
public final class UiMetrics {

    /** Reference viewport width in GUI units. */
    public static final float REF_WIDTH = 480f;
    /** Reference viewport height in GUI units. */
    public static final float REF_HEIGHT = 270f;
    /** Lower bound of {@link #fit}. */
    public static final float MIN_FIT = 0.6f;

    /** GUI-scaled viewport width. */
    public final int width;
    /** GUI-scaled viewport height. */
    public final int height;
    /** Physical pixels per GUI unit. */
    public final double guiScale;
    /** Layout shrink factor, 0.6..1.0. */
    public final float fit;
    /** Safe margin from the viewport edges. */
    public final int margin;

    private UiMetrics(int width, int height, double guiScale) {
        this.width = width;
        this.height = height;
        this.guiScale = guiScale <= 0 ? 1.0 : guiScale;
        float raw = Math.min(width / REF_WIDTH, height / REF_HEIGHT);
        this.fit = Math.max(MIN_FIT, Math.min(1f, raw));
        this.margin = Math.max(4, Math.round(Math.min(width, height) * 0.025f));
    }

    /** @return metrics for the live window */
    public static UiMetrics current() {
        Window w = Minecraft.getInstance().getWindow();
        return new UiMetrics(w.getGuiScaledWidth(), w.getGuiScaledHeight(), w.getGuiScale());
    }

    /** @return {@code design} scaled by {@link #fit}, rounded to whole GUI units */
    public int u(float design) {
        return Math.round(design * fit);
    }

    /** @return {@code design} scaled by {@link #fit}, not rounded */
    public float uf(float design) {
        return design * fit;
    }

    /** @return {@code v} snapped to the nearest physical pixel */
    public float snap(float v) {
        return (float) (Math.round(v * guiScale) / guiScale);
    }

    /** @return hairline width in physical pixels: 1 at GUI scale 1-2, 2 at 3-4, and so on */
    public int hairlinePhysical() {
        return Math.max(1, Math.round((float) guiScale / 2f));
    }

    /** @return hairline width in GUI units */
    public float hairline() {
        return (float) (hairlinePhysical() / guiScale);
    }

    /**
     * Converts a font-scale token to an effective scale: multiplied by {@link #fit}, snapped to
     * quarter steps for cleaner glyph edges, never below 0.5.
     */
    public float textScale(float token) {
        return Math.max(0.5f, Math.round(token * fit * 4f) / 4f);
    }
}
