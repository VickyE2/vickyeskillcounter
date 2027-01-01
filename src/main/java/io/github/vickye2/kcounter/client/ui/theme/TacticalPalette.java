package io.github.vickye2.kcounter.client.ui.theme;

/**
 * Immutable colour tokens of a {@link TacticalTheme}. Every colour is a packed
 * {@code 0xAARRGGBB} integer. Screens and HUD elements never hardcode colours; they
 * read them from the active palette so a theme swap re-colours the whole UI.
 *
 * @param primary       brand colour: header blocks, primary buttons, key highlights
 * @param secondary     supporting colour: secondary buttons, bar fills, quiet highlights
 * @param accent        bright emphasis colour: the local player, ready states, selections
 * @param danger        elimination / warning colour
 * @param kill          kills in K/D/A readouts
 * @param death         deaths in K/D/A readouts and damage taken
 * @param assist        assists in K/D/A readouts
 * @param team          friendly side (kill banner, team accents)
 * @param enemy         hostile side
 * @param mob           non-player combatants
 * @param surface       main panel background (usually translucent)
 * @param surfaceRaised raised/secondary surface: header bars, chips, alternating rows
 * @param surfaceDeep   deepest surface: wells, inactive controls, cards
 * @param border        outer border line colour
 * @param borderDim     inner (second) border line colour
 * @param textPrimary   main text
 * @param textSecondary secondary text
 * @param textMuted     labels and disabled text
 * @param textOnAccent  text drawn on {@code primary}/{@code accent} fills
 * @param screenTint    full-screen tint behind the KillCam
 */
public record TacticalPalette(
        int primary, int secondary, int accent, int danger,
        int kill, int death, int assist,
        int team, int enemy, int mob,
        int surface, int surfaceRaised, int surfaceDeep,
        int border, int borderDim,
        int textPrimary, int textSecondary, int textMuted, int textOnAccent,
        int screenTint) {
}
