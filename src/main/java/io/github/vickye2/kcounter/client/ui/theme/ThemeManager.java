package io.github.vickye2.kcounter.client.ui.theme;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Holds the active {@link TacticalTheme}. Renderers read {@link #current()} every frame, so
 * {@link #set(TacticalTheme)} re-themes everything immediately. The choice lasts for the
 * client session (not persisted by design).
 */
public final class ThemeManager {

    private static volatile TacticalTheme current = TacticalTheme.VALORANT_CRIMSON;
    private static final List<Consumer<TacticalTheme>> LISTENERS = new CopyOnWriteArrayList<>();

    private ThemeManager() {
    }

    /** @return the active theme, never null */
    public static TacticalTheme current() {
        return current;
    }

    /** Activates a theme and notifies listeners; null is ignored. */
    public static void set(TacticalTheme theme) {
        if (theme == null || theme == current) return;
        current = theme;
        LISTENERS.forEach(l -> l.accept(theme));
    }

    /** Activates the next theme in {@link TacticalTheme#all()}. */
    public static void cycle() {
        set(current.next());
    }

    /** Registers a callback run after the theme changes. */
    public static void addListener(Consumer<TacticalTheme> listener) {
        LISTENERS.add(listener);
    }
}
