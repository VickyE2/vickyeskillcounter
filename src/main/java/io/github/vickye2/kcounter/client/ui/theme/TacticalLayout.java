package io.github.vickye2.kcounter.client.ui.theme;

/**
 * Geometry, spacing and typography tokens of a {@link TacticalTheme}.
 *
 * <h2>Units</h2>
 * <ul>
 *   <li><b>Design units</b> ({@code chamfer}, {@code padding}, {@code rowHeight}, ...): GUI-scaled
 *       units at the reference viewport (480x270). They shrink with
 *       {@link io.github.vickye2.kcounter.client.ui.render.UiMetrics#fit} on small viewports.</li>
 *   <li><b>Hairlines</b> ({@code borderThickness}, {@code borderGap}, {@code innerBorderThickness}):
 *       multiples of one hairline, the thinnest line that stays crisp at the current GUI scale.</li>
 *   <li><b>Font scales</b>: multipliers on the vanilla font, adjusted for the viewport.</li>
 * </ul>
 *
 * @param chamferCorners       which corners of large panels are cut
 * @param chamfer              cut size of large panels (design units)
 * @param chamferSmall         cut size of widgets, cards and chips
 * @param slant                horizontal offset of a {@value #REF_SLANT_HEIGHT}-unit-tall slanted element;
 *                             the sign picks the lean direction and every slanted element shares the angle
 * @param borderThickness      outer border thickness (hairlines)
 * @param borderGap            gap between outer and inner border (hairlines); 0 hides the gap
 * @param innerBorderThickness inner border thickness (hairlines); 0 disables the inner border
 * @param padding              default panel padding (design units)
 * @param gap                  default gap between siblings (design units)
 * @param headerHeight         header bar height (design units)
 * @param rowHeight            table row height (design units)
 * @param fontLabel            small caption scale
 * @param fontBody             body text scale
 * @param fontTitle            title scale
 * @param fontDisplay          display scale (big banners)
 * @param uppercaseLabels      whether labels are upper-cased
 * @param textShadow           whether text uses the vanilla drop shadow
 */
public record TacticalLayout(
        CornerStyle chamferCorners, float chamfer, float chamferSmall, float slant,
        int borderThickness, int borderGap, int innerBorderThickness,
        float padding, float gap, float headerHeight, float rowHeight,
        float fontLabel, float fontBody, float fontTitle, float fontDisplay,
        boolean uppercaseLabels, boolean textShadow) {

    /** Height in design units for which {@link #slant()} is defined. */
    public static final float REF_SLANT_HEIGHT = 24f;

    /** @return horizontal shift per unit of height; negative leans left */
    public float slope() {
        return slant / REF_SLANT_HEIGHT;
    }

    /** Which corners of a panel are chamfered. */
    public enum CornerStyle {
        /** Plain rectangle. */
        NONE,
        /** Top-left and bottom-right cut (the Valorant look). */
        TL_BR,
        /** Top-right and bottom-left cut. */
        TR_BL,
        /** All four corners cut (octagon). */
        ALL;

        /**
         * @param size cut size
         * @return cut sizes ordered {@code [topLeft, topRight, bottomRight, bottomLeft]}
         */
        public float[] cuts(float size) {
            return switch (this) {
                case NONE -> new float[]{0f, 0f, 0f, 0f};
                case TL_BR -> new float[]{size, 0f, size, 0f};
                case TR_BL -> new float[]{0f, size, 0f, size};
                case ALL -> new float[]{size, size, size, size};
            };
        }
    }
}
