package com.levviata.integratedntwiki.shell;

/**
 * Pure maths for the shell size setting. The shell is laid out in "shell units"; one unit is {@code unit} physical
 * screen pixels. Using whole pixels per unit keeps 1-unit borders and the pixel-art icons crisp (a fractional
 * scale would draw some lines 1 px and others 2 px wide). The setting mirrors Minecraft's own GUI scale option:
 * 0 follows the GUI scale, 1..{@value #MAX_UNIT} fixes the size.
 */
public final class ShellScale {
    public static final int MAX_UNIT = 8;

    private ShellScale() {}

    /** Physical pixels per shell unit for a configured value (0 = follow {@code guiScale}). */
    public static int unit(int configured, double guiScale) {
        int unit = configured > 0 ? configured : (int) Math.round(guiScale);
        return Math.max(1, Math.min(MAX_UNIT, unit));
    }

    /** Converts a Minecraft GUI coordinate to shell units. */
    public static double toShell(double guiCoordinate, double guiScale, int unit) {
        return guiCoordinate * guiScale / unit;
    }

    /** How many whole shell units fit in {@code guiExtent} GUI units. */
    public static int extent(int guiExtent, double guiScale, int unit) {
        return (int) Math.floor(guiExtent * guiScale / unit + 1e-6);
    }

    /** Re-expresses a length measured in {@code fromUnit} shell units in {@code toUnit} units (same physical size). */
    public static int convert(int length, int fromUnit, int toUnit) {
        return (int) Math.round(length * (double) fromUnit / toUnit);
    }

    /** One step bigger (+1) or smaller (-1), clamped to the valid range. */
    public static int step(int unit, int direction) {
        return Math.max(1, Math.min(MAX_UNIT, unit + direction));
    }
}
