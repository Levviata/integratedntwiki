package com.levviata.integratedntwiki.compat;

import com.cleanroommc.client.sdl.SDL;
import com.cleanroommc.client.sdl.input.SystemCursor;
import com.levviata.integratedntwiki.WikiLog;

/**
 * The window library's own cursors for {@link GLFW#glfwCreateStandardCursor} / {@link GLFW#glfwSetCursor}: on Cleanroom, SDL 3's system
 * cursors ({@code SDL.mouse().cursor(SystemCursor)}, public API of {@code com.cleanroommc.client.sdl}). SDL gets them from the operating
 * system, so they are the user's own (theme, pointer pack) on Windows, macOS and Linux. The 1.7.10 target has its own {@code CursorBackend}
 * (no SDL there); shared code only ever talks to this small class.
 *
 * <p>Handles given out are plain numbers ({@link #BASE} + the {@code SystemCursor} ordinal): Cleanroom creates, caches and destroys the
 * native cursors itself (a static map, destroyed in {@code SDL.shutdown()}), so nothing here owns or frees anything. Render thread only,
 * like every window-library call (the caller already hops there). Any failure is logged once and turns the backend off: the next layers
 * (the Windows pixel cursors, the drawn ones) take over.
 */
final class CursorBackend {
    private CursorBackend() {}

    private static final long BASE = 1L << 40;
    private static boolean failed;
    private static boolean active; // an SDL system cursor is the current one

    /** A handle for the GLFW standard shape {@code shape}, or 0 when SDL has no such cursor (the arrow, help) or is unavailable. */
    static long standard(int shape) {
        if (failed) return 0L;
        SystemCursor cursor = map(shape);
        return cursor == null ? 0L : BASE + cursor.ordinal();
    }

    /**
     * Makes {@code handle} the current cursor if it is one of ours. Any other handle (0 = the arrow, or an image cursor) first gives
     * the window's default cursor back if one of ours was set, then returns false so the LWJGL 2 path handles it.
     */
    static boolean apply(long handle) {
        if (failed) return false;
        try {
            if (handle >= BASE) {
                SystemCursor[] all = SystemCursor.values();
                int i = (int) (handle - BASE);
                if (i < 0 || i >= all.length) return false;
                SDL.mouse().cursor(all[i]);
                active = true;
                return true;
            }
            if (active) {
                SDL.mouse().cursor((com.cleanroommc.client.sdl.input.Cursor) null); // SDL's default cursor
                active = false;
            }
        } catch (Throwable t) {
            failed = true;
            active = false;
            WikiLog.warn("Cleanroom's SDL system cursors are unavailable, using the fallback cursors: {}", t.toString());
        }
        return false;
    }

    /** GLFW standard shape (and this mod's extra ids, see {@link GLFW#extraShape}) to SDL's cursor; null = no equivalent. */
    static SystemCursor map(int shape) {
        switch (shape) {
            case 0x36002: return SystemCursor.TEXT;
            case 0x36003: return SystemCursor.CROSSHAIR;
            case 0x36004: return SystemCursor.POINTER;
            case 0x36005: return SystemCursor.EW_RESIZE;
            case 0x36006: return SystemCursor.NS_RESIZE;
            case 0x36007: return SystemCursor.NWSE_RESIZE;
            case 0x36008: return SystemCursor.NESW_RESIZE;
            case 0x36009: return SystemCursor.MOVE;
            case 0x3600A: return SystemCursor.NOT_ALLOWED;
            case 0x7F001: return SystemCursor.WAIT;
            case 0x7F002: return SystemCursor.PROGRESS;
            default: return null;
        }
    }
}
