package io.github.vickye2.kcounter.client.ui.theme;

import io.github.vickye2.kcounter.client.ui.theme.TacticalLayout.CornerStyle;

import java.util.List;

/**
 * A complete visual identity: {@link TacticalPalette} plus {@link TacticalLayout}.
 *
 * <p>Themes are hardcoded presets. To add one, declare another constant, add it to {@link #ALL}
 * and the selector in the KillCam settings panel lists it automatically.</p>
 *
 * @param id          stable identifier (for later persistence)
 * @param displayName name shown in the settings panel
 * @param tagline     one-line description
 * @param palette     colour tokens
 * @param layout      geometry and typography tokens
 */
public record TacticalTheme(String id, String displayName, String tagline,
                            TacticalPalette palette, TacticalLayout layout) {

    /** Valorant: crimson red on midnight navy, bone-white lines, cut TL/BR corners. */
    public static final TacticalTheme VALORANT_CRIMSON = new TacticalTheme(
            "valorant_crimson", "Valorant Crimson", "Crimson on midnight",
            new TacticalPalette(
                    0xFFFF4655, 0xFFECE8E1, 0xFFFF7C87, 0xFFE8283A,
                    0xFF3DD1C6, 0xFFFF4655, 0xFFFFC857,
                    0xFF3DD1C6, 0xFFFF4655, 0xFFB784F5,
                    0xE60F1923, 0xF01F2B37, 0xF2091017,
                    0xB3ECE8E1, 0x55ECE8E1,
                    0xFFECE8E1, 0xFFBDB9B3, 0xFF7E8B96, 0xFF0F1923,
                    0x55200A12),
            new TacticalLayout(
                    CornerStyle.TL_BR, 8f, 4f, 6f,
                    1, 2, 1,
                    6f, 4f, 16f, 17f,
                    0.75f, 1f, 1.25f, 1.75f,
                    true, false));

    /** Call of Duty Mobile: gold and silver on gunmetal, cut TR/BL corners, opposite lean. */
    public static final TacticalTheme COD_GOLD_SILVER = new TacticalTheme(
            "cod_gold_silver", "CoD Mobile Gold & Silver", "Gold and silver on gunmetal",
            new TacticalPalette(
                    0xFFF2B21B, 0xFFC3C9D1, 0xFFFFD25E, 0xFFE5483A,
                    0xFFF2B21B, 0xFFE5483A, 0xFFC3C9D1,
                    0xFF58B7FF, 0xFFFF5A36, 0xFFB5E04A,
                    0xE6101214, 0xF01C1F23, 0xF20A0B0D,
                    0xCCC3C9D1, 0x66F2B21B,
                    0xFFF4F4F2, 0xFFC3C9D1, 0xFF7C828A, 0xFF111111,
                    0x55101010),
            new TacticalLayout(
                    CornerStyle.TR_BL, 7f, 3f, -5f,
                    1, 3, 1,
                    6f, 4f, 16f, 17f,
                    0.75f, 1f, 1.25f, 1.6f,
                    true, true));

    private static final List<TacticalTheme> ALL = List.of(VALORANT_CRIMSON, COD_GOLD_SILVER);

    /** @return all themes in display order */
    public static List<TacticalTheme> all() {
        return ALL;
    }

    /** @return the theme with that id, or {@link #VALORANT_CRIMSON} */
    public static TacticalTheme byId(String id) {
        for (TacticalTheme t : ALL) {
            if (t.id.equals(id)) return t;
        }
        return VALORANT_CRIMSON;
    }

    /** @return the next theme in {@link #all()}, wrapping around */
    public TacticalTheme next() {
        return ALL.get((ALL.indexOf(this) + 1) % ALL.size());
    }
}
