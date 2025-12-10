package io.github.vickye2.kcounter.client.util;

import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

public class DrawUtil {
    public static int lerpColorList(float progress, List<Integer> colors) {
        if (colors == null || colors.isEmpty()) return 0xFFFFFFFF;
        if (colors.size() == 1) return colors.get(0);

        // clamp p 0..1
        progress = Math.max(0f, Math.min(1f, progress));

        int size = colors.size();
        float segment = 1f / (size - 1);

        // which segment are we in?
        int index = (int) (progress / segment);
        index = Math.min(index, size - 2);

        float localT = (progress - (index * segment)) / segment;

        return lerpColor(colors.get(index), colors.get(index + 1), localT);
    }

    public static int lerpColor(int c1, int c2, float t) {
        // clamp t
        t = Math.max(0f, Math.min(1f, t));

        int a1 = (c1 >> 24) & 0xFF;
        int r1 = (c1 >> 16) & 0xFF;
        int g1 = (c1 >> 8) & 0xFF;
        int b1 = c1 & 0xFF;

        int a2 = (c2 >> 24) & 0xFF;
        int r2 = (c2 >> 16) & 0xFF;
        int g2 = (c2 >> 8) & 0xFF;
        int b2 = c2 & 0xFF;

        int a = (int)(a1 + (a2 - a1) * t);
        int r = (int)(r1 + (r2 - r1) * t);
        int g = (int)(g1 + (g2 - g1) * t);
        int b = (int)(b1 + (b2 - b1) * t);

        return (a << 24) | (r << 16) | (g << 8) | b;
    }


    public static void drawOutlinedBar(
            GuiGraphics gui,
            int outerX, int outerY,          // top-left of the OUTER outline rect
            int innerWidth, int innerHeight, // width/height of the inner cavity (space inside the outline)
            int outlineThickness,            // thickness of the outer frame
            int innerPadding,                // space between the inner cavity edge and the actual bar
            float progress,                  // 0..1 (1 = full, 0 = empty)
            int outlineColor,                // ARGB
            int innerBgColor,                // ARGB background inside the frame
            int fillColor,                   // ARGB color of the shrinking bar
            boolean rightToLeft              // if true, bar fills/shrinks from right side
    ) {
        // clamp progress
        progress = Math.max(0f, Math.min(1f, progress));

        // outer rect (outline) coordinates
        int outerW = innerWidth + outlineThickness * 2;
        int outerH = innerHeight + outlineThickness * 2;
        int outerX2 = outerX + outerW;
        int outerY2 = outerY + outerH;

        // Draw the outline as a filled rectangle
        for (int i = 0; i < outlineThickness; i++) {
            // top border
            gui.fill(outerX + i, outerY + i, outerX2 - i, outerY + i + 1, outlineColor);

            // bottom border
            gui.fill(outerX + i, outerY2 - i - 1, outerX2 - i, outerY2 - i, outlineColor);

            // left border
            gui.fill(outerX + i, outerY + i, outerX + i + 1, outerY2 - i, outlineColor);

            // right border
            gui.fill(outerX2 - i - 1, outerY + i, outerX2 - i, outerY2 - i, outlineColor);
        }

        // inner cavity coordinates (inside the outline)
        int innerX = outerX + outlineThickness;
        int innerY = outerY + outlineThickness;
        int innerX2 = innerX + innerWidth;
        int innerY2 = innerY + innerHeight;

        // Fill the inner cavity with the background color (creates the "space" between outline and bar)
        gui.fill(innerX, innerY, innerX2, innerY2, innerBgColor);

        // compute actual bar area inside the cavity after padding
        int barLeft = innerX + innerPadding;
        int barTop = innerY + innerPadding;
        int barRight = innerX2 - innerPadding;
        int barBottom = innerY2 - innerPadding;

        int barTotalW = Math.max(0, barRight - barLeft);

        // width of the filled portion
        int filledW = (int) (barTotalW * progress);

        if (barTotalW <= 0 || filledW <= 0) return; // nothing to draw

        if (!rightToLeft) {
            // left-to-right fill
            gui.fill(barLeft, barTop, barLeft + filledW, barBottom, fillColor);
        } else {
            // right-to-left fill
            gui.fill(barRight - filledW, barTop, barRight, barBottom, fillColor);
        }
    }

}
