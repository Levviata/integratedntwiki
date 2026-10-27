package com.levviata.integratedntwiki.shell;

import java.util.function.BooleanSupplier;

/**
 * Keeps Chromium running at a steady rate while the game loop is throttled. Chromium is only advanced when the game's render thread calls
 * {@code MCEF.pump()} (it can only be advanced from the thread that started it), and Minecraft slows that thread down to a few frames per
 * second while its window is not the focused one. The desktop browser window then follows: it can never be smoother than the game loop.
 *
 * <p>While the game window is unfocused or minimized, this spends a time budget inside the frame the render thread is already running,
 * pumping every few milliseconds (and answering the window's input queue each time) instead of letting the game's frame limiter sleep it
 * away. Everything stays on the render thread, so nothing about Chromium's threading changes. Pure: the clock, the sleep and the work are
 * passed in, so it is tested without Minecraft.
 */
public final class PumpBoost {
    /** Pause between two pumps while boosting: about 250 pumps per second, without keeping a core busy. */
    public static final long STEP_NANOS = 4_000_000L;
    /** Highest budget the config allows, in milliseconds. */
    public static final int MAX_BUDGET_MS = 500;

    private long lastStart = Long.MIN_VALUE;
    private boolean ranBefore;

    /**
     * Whether to boost now: the option is on (a budget above 0), the desktop window is up, and the game loop is throttled (the game window
     * is unfocused or minimized).
     */
    public static boolean wanted(int budgetMs, boolean desktopShown, boolean gameFocused, boolean gameMinimized) {
        return budgetMs > 0 && desktopShown && (!gameFocused || gameMinimized);
    }

    /**
     * Runs {@code step} every {@link #STEP_NANOS} until {@code budgetMs} has passed, always at least once. A call that comes before the
     * previous boost's budget has passed (the client tick right after the frame) does nothing, so one game frame never boosts twice.
     *
     * @param step  one unit of work (answer the window's input, pump Chromium); false stops the boost early (Chromium went away)
     * @param sleep sleeps for the given nanoseconds; returns false if interrupted
     * @return the number of steps run
     */
    public int run(int budgetMs, long nowNanos, java.util.function.LongSupplier clock, BooleanSupplier step, java.util.function.LongPredicate sleep) {
        long budget = Math.min(budgetMs, MAX_BUDGET_MS) * 1_000_000L;
        if (budget <= 0) return 0;
        if (ranBefore && nowNanos - lastStart < budget) return 0;
        ranBefore = true;
        lastStart = nowNanos;
        int steps = 0;
        long end = nowNanos + budget;
        while (true) {
            steps++;
            if (!step.getAsBoolean()) break;
            long left = end - clock.getAsLong();
            if (left <= 0) break;
            if (!sleep.test(Math.min(STEP_NANOS, left))) break;
            if (end - clock.getAsLong() <= 0) break;
        }
        return steps;
    }
}
