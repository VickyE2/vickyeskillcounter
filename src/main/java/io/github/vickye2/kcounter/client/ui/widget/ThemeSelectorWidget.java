package io.github.vickye2.kcounter.client.ui.widget;

import io.github.vickye2.kcounter.client.ui.render.PanelShape;
import io.github.vickye2.kcounter.client.ui.render.TacticalRenderer;
import io.github.vickye2.kcounter.client.ui.render.UiMetrics;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import io.github.vickye2.kcounter.client.ui.theme.TacticalTheme;
import io.github.vickye2.kcounter.client.ui.theme.ThemeManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The settings panel body: one card per entry of {@link TacticalTheme#all()} showing four colour
 * swatches, the name and tagline. Clicking a card calls {@link ThemeManager#set}, which re-themes
 * every screen immediately. The card list follows the registry, so a new theme appears
 * automatically.
 */
public class ThemeSelectorWidget extends AbstractWidget {

    private static final float HEADER = 16f;
    private static final float PAD = 6f;
    private static final float CARD = 28f;
    private static final float GAP = 4f;

    /**
     * @param x     left
     * @param y     top
     * @param width width; the height follows the number of themes
     */
    public ThemeSelectorWidget(int x, int y, int width) {
        super(x, y, width, heightFor(UiMetrics.current()), Component.literal("Interface Theme"));
    }

    /** @return the widget height for the current viewport */
    public static int heightFor(UiMetrics m) {
        int n = TacticalTheme.all().size();
        return Math.round(m.uf(HEADER) + 2 * m.uf(PAD) + n * m.uf(CARD) + (n - 1) * m.uf(GAP));
    }

    private float cardTop(UiMetrics m, int index) {
        return getY() + m.uf(PAD) + m.uf(HEADER) + m.uf(GAP) + index * (m.uf(CARD) + m.uf(GAP));
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        TacticalRenderer r = TacticalRenderer.of(gui);
        TacticalPalette p = r.palette();

        PanelShape panel = r.panelShape(getX(), getY(), width, height);
        r.frame(panel, p.surface(), p.border(), p.borderDim());

        float pad = r.uf(PAD);
        r.headerBar(getX() + pad, getY() + pad, width - 2 * pad, r.uf(HEADER), "Interface theme", null);

        List<TacticalTheme> themes = TacticalTheme.all();
        for (int i = 0; i < themes.size(); i++) {
            TacticalTheme t = themes.get(i);
            float cy = cardTop(r.metrics(), i);
            float cx = getX() + pad;
            float cw = width - 2 * pad;
            float ch = r.uf(CARD);
            boolean active = t == ThemeManager.current();
            boolean hover = mouseX >= cx && mouseX <= cx + cw && mouseY >= cy && mouseY <= cy + ch;

            PanelShape card = r.chamferShape(cx, cy, cw, ch);
            r.fillShape(card, hover ? p.surfaceRaised() : p.surfaceDeep());
            r.strokeShape(card, r.hair(1), active ? p.accent() : (hover ? p.border() : p.borderDim()));

            // Swatches use the previewed theme's colours, not the active one.
            int[] swatch = {t.palette().primary(), t.palette().secondary(), t.palette().accent(), t.palette().danger()};
            float sw = r.uf(7);
            float sx = cx + r.uf(6);
            for (int s = 0; s < swatch.length; s++) {
                r.fillShape(r.slantShape(sx + s * (sw + r.uf(2)), cy + r.uf(6), sw, ch - r.uf(12)), swatch[s]);
            }

            float tx = sx + swatch.length * (sw + r.uf(2)) + r.uf(6);
            float maxW = cx + cw - tx - r.uf(8);
            r.textFit(t.displayName(), tx, cy + r.uf(6), maxW - (active ? r.uf(34) : 0),
                    p.textPrimary(), r.ts(r.layout().fontBody()), true);
            r.textFit(t.tagline(), tx, cy + r.uf(16), maxW,
                    p.textMuted(), r.ts(r.layout().fontLabel()), false);
            if (active) {
                float ps = r.ts(r.layout().fontLabel());
                float pw = r.pillWidth("Active", ps);
                r.pill(cx + cw - pw - r.uf(5), cy + r.uf(5), "Active", p.accent(), p.textOnAccent(), ps);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!visible || !active || button != 0 || !isMouseOver(mouseX, mouseY)) return false;
        UiMetrics m = UiMetrics.current();
        List<TacticalTheme> themes = TacticalTheme.all();
        for (int i = 0; i < themes.size(); i++) {
            float cy = cardTop(m, i);
            if (mouseY >= cy && mouseY <= cy + m.uf(CARD)) {
                ThemeManager.set(themes.get(i));
                playDownSound(Minecraft.getInstance().getSoundManager());
                break;
            }
        }
        return true; // swallow clicks on the panel body
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
