package io.github.vickye2.kcounter.client.ui.widget;

import io.github.vickye2.kcounter.client.ui.render.Colors;
import io.github.vickye2.kcounter.client.ui.render.PanelShape;
import io.github.vickye2.kcounter.client.ui.render.TacticalRenderer;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/**
 * A themed, slanted button. It reads the active theme every frame, so a theme change restyles
 * it without being rebuilt.
 *
 * <p>States: normal (dark fill, tinted border), hovered/focused or {@link #setSelected selected}
 * (filled with the style colour), and inactive (muted).</p>
 */
public class TacticalButton extends AbstractWidget {

    /** Colour role of a button. */
    public enum Style {
        /** Brand colour. */
        PRIMARY,
        /** Supporting colour. */
        SECONDARY,
        /** Warning colour. */
        DANGER
    }

    private final Runnable onPress;
    private Style style;
    private boolean selected;

    /**
     * @param x       left
     * @param y       top
     * @param width   width (includes the slant overhang)
     * @param height  height
     * @param label   caption
     * @param style   colour role
     * @param onPress action run on click
     */
    public TacticalButton(int x, int y, int width, int height, Component label, Style style, Runnable onPress) {
        super(x, y, width, height, label);
        this.style = style;
        this.onPress = onPress;
    }

    /** Marks the button as the active choice in a group. */
    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    /** Changes the colour role. */
    public void setStyle(Style style) {
        this.style = style;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        if (onPress != null) onPress.run();
    }

    @Override
    public void playDownSound(@NotNull SoundManager sounds) {
        super.playDownSound(sounds);
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        TacticalRenderer r = TacticalRenderer.of(gui);
        TacticalPalette p = r.palette();
        int accent = switch (style) {
            case PRIMARY -> p.primary();
            case SECONDARY -> p.secondary();
            case DANGER -> p.danger();
        };
        boolean hot = active && (isHoveredOrFocused() || selected);

        int fill;
        int border;
        int inner;
        int text;
        if (!active) {
            fill = p.surfaceDeep();
            border = p.borderDim();
            inner = Colors.alpha(p.borderDim(), 0.5f);
            text = p.textMuted();
        } else if (hot) {
            fill = accent;
            border = Colors.mix(accent, 0xFFFFFFFF, 0.35f);
            inner = Colors.alpha(p.textOnAccent(), 0.45f);
            text = p.textOnAccent();
        } else {
            fill = p.surface();
            border = Colors.alpha(accent, 0.85f);
            inner = Colors.alpha(accent, 0.35f);
            text = p.textPrimary();
        }

        PanelShape shape = r.plateShape(getX(), getY(), width, height);
        r.frame(shape, fill, border, inner);

        String label = r.label(getMessage().getString());
        float maxW = shape.contentRight(r.uf(4)) - shape.contentLeft(r.uf(4));
        float scale = r.fitScale(label, maxW, r.ts(r.layout().fontBody()), true);
        float tw = r.textWidth(label, scale, true);
        float cx = shape.x() + shape.w() / 2f;
        r.text(label, cx - tw / 2f, r.centeredTextY(getY(), height, scale), text, scale, true);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
