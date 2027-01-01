package io.github.vickye2.kcounter.client.ui.render;

/**
 * Convex panel geometry: a rectangle with optional 45 degree corner cuts (chamfers) and an
 * optional horizontal shear (slant). Fills and borders are built from the same shape, so the
 * double border stays parallel to the edge.
 *
 * <p>Vertices are produced clockwise in screen space, 8 points (two per corner; a corner with
 * no cut yields two coincident points):</p>
 * <pre>
 *   0 ---- 1
 *  7        2
 *  |        |
 *  6        3
 *   5 ---- 4
 * </pre>
 *
 * <p>Shapes are created with {@link #inBounds}, so the <em>bounding box</em> of a slanted shape
 * equals the rectangle you pass in and slanted shapes never leak outside their layout slot.</p>
 */
public final class PanelShape {

    /** How much a 45 degree chamfer shrinks per unit of inset: {@code 2 - sqrt(2)}. */
    private static final float CHAMFER_INSET_FACTOR = 2f - (float) Math.sqrt(2.0);

    private final float x, y, w, h;
    private final float tl, tr, br, bl;
    private final float slope;

    private PanelShape(float x, float y, float w, float h,
                       float tl, float tr, float br, float bl, float slope) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.tl = tl;
        this.tr = tr;
        this.br = br;
        this.bl = bl;
        this.slope = slope;
    }

    /**
     * Creates a shape whose bounding box is the given rectangle.
     *
     * @param bx    bounding box left
     * @param by    bounding box top
     * @param bw    bounding box width (includes the slant overhang)
     * @param bh    bounding box height
     * @param cuts  corner cuts {@code [topLeft, topRight, bottomRight, bottomLeft]}
     * @param slope horizontal shift per unit of height; positive leans right ("/")
     * @return the shape
     */
    public static PanelShape inBounds(float bx, float by, float bw, float bh, float[] cuts, float slope) {
        if (bh <= 0f) slope = 0f;
        float shift = Math.abs(slope) * bh;
        float maxShift = bw * 0.6f;
        if (shift > maxShift && bh > 0f) {
            slope = Math.copySign(maxShift / bh, slope);
            shift = maxShift;
        }
        float w = Math.max(1f, bw - shift);
        float x = bx + shift / 2f;
        float maxCut = Math.min(w, bh) / 2f;
        return new PanelShape(x, by, w, bh,
                Math.min(cuts[0], maxCut), Math.min(cuts[1], maxCut),
                Math.min(cuts[2], maxCut), Math.min(cuts[3], maxCut), slope);
    }

    /**
     * Shrinks the shape by {@code d} on every side, keeping the slant angle and reducing the
     * chamfers so inner outlines stay parallel to the outer one.
     *
     * @return the inset shape, or null if it would collapse
     */
    public PanelShape inset(float d) {
        float nw = w - 2f * d;
        float nh = h - 2f * d;
        if (nw < 1f || nh < 1f) return null;
        float k = CHAMFER_INSET_FACTOR * d;
        return new PanelShape(x + d, y + d, nw, nh,
                Math.max(0f, tl - k), Math.max(0f, tr - k),
                Math.max(0f, br - k), Math.max(0f, bl - k), slope);
    }

    /** @return the 8 outline vertices as {@code x0,y0,x1,y1,...} */
    public float[] vertices() {
        float[] v = {
                x + tl, y,
                x + w - tr, y,
                x + w, y + tr,
                x + w, y + h - br,
                x + w - br, y + h,
                x + bl, y + h,
                x, y + h - bl,
                x, y + tl
        };
        for (int i = 0; i < v.length; i += 2) {
            v[i] += slope * (y + h * 0.5f - v[i + 1]);
        }
        return v;
    }

    /** @return the unsheared left edge */
    public float x() {
        return x;
    }

    /** @return the top edge */
    public float y() {
        return y;
    }

    /** @return the unsheared width */
    public float w() {
        return w;
    }

    /** @return the height */
    public float h() {
        return h;
    }

    /** @return total horizontal overhang between the top and bottom edges */
    public float shift() {
        return Math.abs(slope) * h;
    }

    /**
     * Left edge of a safe content area for text centred around the middle of the shape.
     *
     * @param pad extra padding
     */
    public float contentLeft(float pad) {
        return x + shift() * 0.35f + pad;
    }

    /**
     * Right edge of a safe content area for text centred around the middle of the shape.
     *
     * @param pad extra padding
     */
    public float contentRight(float pad) {
        return x + w - shift() * 0.35f - pad;
    }
}
