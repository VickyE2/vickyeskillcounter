package io.github.vickye2.kcounter.client.ui.render;

/** Small ARGB helpers used by the tactical renderer. */
public final class Colors {

    private Colors() {
    }

    /**
     * Multiplies the alpha channel.
     *
     * @param argb colour
     * @param mul  alpha multiplier, clamped to 0..1
     * @return colour with scaled alpha
     */
    public static int alpha(int argb, float mul) {
        float m = Math.max(0f, Math.min(1f, mul));
        int a = Math.round(((argb >>> 24) & 0xFF) * m);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Replaces the alpha channel with {@code a} (0..255). */
    public static int withAlpha(int argb, int a) {
        return ((a & 0xFF) << 24) | (argb & 0xFFFFFF);
    }

    /**
     * Linear per-channel blend including alpha.
     *
     * @param c1 colour at t = 0
     * @param c2 colour at t = 1
     * @param t  blend factor, clamped to 0..1
     * @return blended colour
     */
    public static int mix(int c1, int c2, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = (int) (((c1 >>> 24) & 0xFF) + (((c2 >>> 24) & 0xFF) - ((c1 >>> 24) & 0xFF)) * t);
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
