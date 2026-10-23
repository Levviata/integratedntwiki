package com.levviata.integratedntwiki.shell;

import java.util.OptionalInt;

/**
 * Chromium page zoom maths. Pure (no Minecraft or CEF types).
 * <p>
 * CEF expresses zoom as a <i>level</i>: the page is scaled by {@code 1.2^level} (level 0 = 100%, the default).
 * Chrome does not step the level by 1; it steps through a fixed list of percentages, which {@link #PRESETS_PERCENT} copies.
 * Typed values are clamped to Chrome's range ({@value #MIN_PERCENT}% to {@value #MAX_PERCENT}%).
 */
public final class Zoom {
    public static final int MIN_PERCENT = 25, MAX_PERCENT = 500, DEFAULT_PERCENT = 100;
    /** Chrome's zoom steps (chrome://flags-free defaults: kPresetZoomFactors). */
    public static final int[] PRESETS_PERCENT = {25, 33, 50, 67, 75, 80, 90, 100, 110, 125, 150, 175, 200, 250, 300, 400, 500};
    private static final double BASE = 1.2;

    private Zoom() {}

    public static double factor(double level) {
        return Math.pow(BASE, level);
    }

    /** The percentage shown to the user for a CEF zoom level (rounded, never outside the supported range). */
    public static int percent(double level) {
        return clampPercent((int) Math.round(100.0 * factor(level)));
    }

    public static int clampPercent(int percent) {
        return Math.max(MIN_PERCENT, Math.min(MAX_PERCENT, percent));
    }

    /** The CEF zoom level for a percentage; 100 is exactly 0.0 so "reset" really is the default level. */
    public static double levelForPercent(int percent) {
        int p = clampPercent(percent);
        return p == DEFAULT_PERCENT ? 0.0 : Math.log(p / 100.0) / Math.log(BASE);
    }

    /** One step in (+1) or out (-1) from {@code level}, through the presets; stays put at either end. */
    public static double step(double level, int direction) {
        int current = percent(level);
        if (direction > 0) {
            for (int p : PRESETS_PERCENT) if (p > current) return levelForPercent(p);
            return levelForPercent(PRESETS_PERCENT[PRESETS_PERCENT.length - 1]);
        }
        for (int i = PRESETS_PERCENT.length - 1; i >= 0; i--) if (PRESETS_PERCENT[i] < current) return levelForPercent(PRESETS_PERCENT[i]);
        return levelForPercent(PRESETS_PERCENT[0]);
    }

    /** Parses what the user typed into the percentage field: "150", "150%", " 80 % ". Empty if it is not a whole number. */
    public static OptionalInt parsePercent(String text) {
        if (text == null) return OptionalInt.empty();
        String t = text.strip();
        if (t.endsWith("%")) t = t.substring(0, t.length() - 1).strip();
        if (t.isEmpty() || t.length() > 5) return OptionalInt.empty();
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) < '0' || t.charAt(i) > '9') return OptionalInt.empty();
        return OptionalInt.of(clampPercent(Integer.parseInt(t)));
    }

    public static String label(double level) {
        return percent(level) + "%";
    }
}
