package com.levviata.integratedntwiki.shell;

/**
 * Phase 7: the controller tuning values as one plain value (the game's config screen fills it; tests use the defaults). Every
 * field is clamped to a range in which the controller still works, so no setting can switch an input off by accident.
 *
 * @param stickDeadzone       radius (0..1) of a stick's rest zone; inside it the stick reads as centred
 * @param triggerPress        trigger travel (0..1) at which a trigger counts as pressed
 * @param triggerRelease      trigger travel below which a pressed trigger counts as released (kept below {@code triggerPress}: hysteresis)
 * @param pointerSpeed        pointer speed at full stick deflection, in GUI units per second
 * @param pointerFastFactor   multiplier while the fast-pointer toggle is on
 * @param scrollSpeed         page scrolling at full right-stick deflection, in wheel notches per second
 * @param repeatDelayMs       how long a repeatable button is held before it repeats
 * @param repeatIntervalMs    repeat period of scrolling
 * @param zoomRepeatIntervalMs repeat period of zooming
 * @param swapNintendoFace    swap the A/B and X/Y slots of a Nintendo-layout pad (for mappings that report by label, not position)
 */
public record PadSettings(double stickDeadzone, double triggerPress, double triggerRelease, double pointerSpeed, double pointerFastFactor,
                          double scrollSpeed, int repeatDelayMs, int repeatIntervalMs, int zoomRepeatIntervalMs, boolean swapNintendoFace) {
    public PadSettings {
        stickDeadzone = clamp(stickDeadzone, 0.05, 0.60);
        triggerPress = clamp(triggerPress, 0.10, 0.95);
        triggerRelease = clamp(triggerRelease, 0.02, triggerPress - 0.05);
        pointerSpeed = clamp(pointerSpeed, 100, 4000);
        pointerFastFactor = clamp(pointerFastFactor, 1.0, 6.0);
        scrollSpeed = clamp(scrollSpeed, 1, 60);
        repeatDelayMs = (int) clamp(repeatDelayMs, 100, 2000);
        repeatIntervalMs = (int) clamp(repeatIntervalMs, 30, 1000);
        zoomRepeatIntervalMs = (int) clamp(zoomRepeatIntervalMs, 100, 2000);
    }

    public static PadSettings defaults() {
        return new PadSettings(0.20, 0.55, 0.35, 900, 2.5, 14, 400, 100, 300, false);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
