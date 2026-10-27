package com.levviata.integratedntwiki.shell;

/**
 * The device scale factor Chromium renders at, from the game window's framebuffer and window sizes. Pure, so the zero case that
 * crashed the game (a minimized window reports 0x0) is covered by a test.
 */
public final class DeviceScale {
    private DeviceScale() {}

    /**
     * @param fallback what to return while the window cannot be measured (a size of 0 or less, as a minimized window reports): the
     *                 last scale that was read from a usable window
     * @return the whole-number ratio of framebuffer to window (at least 1), or {@code fallback}
     */
    public static double of(int framebufferW, int framebufferH, int windowW, int windowH, double fallback) {
        if (windowW <= 0 || windowH <= 0 || framebufferW <= 0 || framebufferH <= 0) return fallback;
        return Math.max(1, Math.min(framebufferW / windowW, framebufferH / windowH));
    }
}
