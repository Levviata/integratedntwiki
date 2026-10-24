package com.levviata.integratedntwiki.shell.desktop;

/**
 * Every tunable of the desktop shell and its snapping, in one immutable value (read from the config on the render
 * thread, then handed to code that runs elsewhere). The constants are the defaults; the config uses the same ones.
 *
 * @param activation     pointer distance (pixels) from an edge of the area at which that edge's snap preview appears
 * @param exitFactor     hysteresis: an active preview only disappears beyond {@code activation * exitFactor}
 * @param fraction       share of the area a snapped shell covers across the snap direction (0.5 = half)
 * @param intentDelayMillis  how long the pointer must stay in a zone before its preview appears when the move looks deliberate
 *                       (thrown at the edge, or pressed against it); see {@link SnapIntent}
 * @param idleDelayMillis    the same for a move that does not look deliberate (slow drift, lingering near an edge)
 * @param intentSpeed    approach speed (pixels per second, towards the edge) from which a move counts as deliberate
 */
public record SnapSettings(boolean enabled, int activation, double exitFactor, boolean preview, double fraction,
                           int desktopWidth, int desktopHeight, int tearOffDistance,
                           int intentDelayMillis, int idleDelayMillis, int intentSpeed) {
    public static final int DEFAULT_INTENT_DELAY = 60, DEFAULT_IDLE_DELAY = 450, MAX_DELAY = 5000, DEFAULT_INTENT_SPEED = 500;

    public static final boolean DEFAULT_ENABLED = true, DEFAULT_PREVIEW = true;
    public static final int DEFAULT_ACTIVATION = 24, MIN_ACTIVATION = 2, MAX_ACTIVATION = 200;
    public static final double DEFAULT_EXIT_FACTOR = 1.5, DEFAULT_FRACTION = 0.5, MIN_FRACTION = 0.2, MAX_FRACTION = 1.0;
    public static final int DEFAULT_DESKTOP_W = 1000, DEFAULT_DESKTOP_H = 700;
    /** Pointer distance beyond the Minecraft window (GUI units) at which a dragged shell is torn off onto the desktop. */
    public static final int DEFAULT_TEAR_OFF = 6;

    public static final SnapSettings DEFAULTS = new SnapSettings(DEFAULT_ENABLED, DEFAULT_ACTIVATION, DEFAULT_EXIT_FACTOR,
            DEFAULT_PREVIEW, DEFAULT_FRACTION, DEFAULT_DESKTOP_W, DEFAULT_DESKTOP_H, DEFAULT_TEAR_OFF);

    /** The settings without timing (the default delays). */
    public SnapSettings(boolean enabled, int activation, double exitFactor, boolean preview, double fraction,
                        int desktopWidth, int desktopHeight, int tearOffDistance) {
        this(enabled, activation, exitFactor, preview, fraction, desktopWidth, desktopHeight, tearOffDistance,
                DEFAULT_INTENT_DELAY, DEFAULT_IDLE_DELAY, DEFAULT_INTENT_SPEED);
    }

    public SnapSettings {
        activation = Math.max(MIN_ACTIVATION, Math.min(MAX_ACTIVATION, activation));
        exitFactor = Math.max(1.0, exitFactor);
        fraction = Math.max(MIN_FRACTION, Math.min(MAX_FRACTION, fraction));
        desktopWidth = Math.max(1, desktopWidth);
        desktopHeight = Math.max(1, desktopHeight);
        tearOffDistance = Math.max(0, tearOffDistance);
        intentDelayMillis = Math.max(0, Math.min(MAX_DELAY, intentDelayMillis));
        idleDelayMillis = Math.max(intentDelayMillis, Math.min(MAX_DELAY, idleDelayMillis)); // hesitant is never faster than deliberate
        intentSpeed = Math.max(1, intentSpeed);
    }
}
