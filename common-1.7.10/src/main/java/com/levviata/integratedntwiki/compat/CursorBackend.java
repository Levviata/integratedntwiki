package com.levviata.integratedntwiki.compat;

import com.levviata.integratedntwiki.WikiLog;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Cursors for {@link GLFW#glfwCreateStandardCursor} / {@link GLFW#glfwSetCursor} on 1.7.10. Vanilla 1.7.10 has no window library to ask, so
 * without help every shape is declined and the Windows pixel cursors / drawn ones take over. With lwjgl3ify (LWJGL 3 + SDL 3 under 1.7.10)
 * SDL's own system cursors are used instead, the same idea as the 1.12.2 backend: SDL gets them from the operating system, so they are the
 * user's own cursors. Everything is reached by reflection ({@code org.lwjgl.sdl.SDLMouse}), so nothing here links against LWJGL 3; without
 * lwjgl3ify this class declines everything, exactly as before.
 *
 * <p>SDL's cursor calls must run on the thread SDL was initialised on, which lwjgl3ify hides behind
 * {@code me.eigenraven.lwjgl3ify.client.MainThreadExec#runOnMainThread(Runnable)}; every SDL call here goes through it. Handles given out are
 * plain numbers ({@link #BASE} + a shape index); the native cursors are created lazily, cached and left to SDL to free at shutdown. Any
 * failure is logged once and turns the backend off: the fallback cursors take over.
 */
final class CursorBackend {
    private CursorBackend() {}

    private static final long BASE = 1L << 40;

    /** GLFW standard shape (and this mod's extra ids, see {@link GLFW#extraShape}) to the SDL_SYSTEM_CURSOR_* constant name. */
    private static final String[] NAMES = {
        "SDL_SYSTEM_CURSOR_TEXT", "SDL_SYSTEM_CURSOR_CROSSHAIR", "SDL_SYSTEM_CURSOR_POINTER", "SDL_SYSTEM_CURSOR_EW_RESIZE",
        "SDL_SYSTEM_CURSOR_NS_RESIZE", "SDL_SYSTEM_CURSOR_NWSE_RESIZE", "SDL_SYSTEM_CURSOR_NESW_RESIZE", "SDL_SYSTEM_CURSOR_MOVE",
        "SDL_SYSTEM_CURSOR_NOT_ALLOWED", "SDL_SYSTEM_CURSOR_WAIT", "SDL_SYSTEM_CURSOR_PROGRESS"
    };

    private static boolean failed;
    private static boolean probed;
    private static Class<?> sdlMouse;
    private static Method create, set, getDefault, onMain;
    private static final Map<Integer, Long> cache = new HashMap<>(); // index -> native SDL_Cursor*
    private static boolean active; // an SDL system cursor is the current one

    /** A handle for the GLFW standard shape {@code shape}, or 0 when SDL has no such cursor (the arrow, help) or is unavailable. */
    static long standard(int shape) {
        if (!available()) return 0L;
        int i = index(shape);
        return i < 0 ? 0L : BASE + i;
    }

    /**
     * Makes {@code handle} the current cursor if it is one of ours. Any other handle (0 = the arrow, or an image cursor) first gives
     * SDL's default cursor back if one of ours was set, then returns false so the LWJGL 2 path handles it.
     */
    static boolean apply(long handle) {
        if (!available()) return false;
        try {
            if (handle >= BASE) {
                int i = (int) (handle - BASE);
                if (i < 0 || i >= NAMES.length) return false;
                long c = cursor(i);
                if (c == 0L) return false;
                setOnMain(c);
                active = true;
                return true;
            }
            if (active) {
                active = false;
                final long[] def = new long[1];
                onMain(new Runnable() {
                    public void run() {
                        try { def[0] = (Long) getDefault.invoke(null); } catch (Throwable t) { throw new RuntimeException(t); }
                    }
                });
                if (def[0] != 0L) setOnMain(def[0]);
            }
        } catch (Throwable t) {
            disable(t);
        }
        return false;
    }

    private static boolean available() {
        if (failed) return false;
        if (probed) return sdlMouse != null;
        probed = true;
        try {
            // Only under lwjgl3ify: its LWJGL 2 shim is what owns the window and the main-thread executor.
            Class.forName("org.lwjglx.input.Mouse", false, CursorBackend.class.getClassLoader());
            sdlMouse = Class.forName("org.lwjgl.sdl.SDLMouse", true, CursorBackend.class.getClassLoader());
            create = sdlMouse.getMethod("SDL_CreateSystemCursor", int.class);
            set = sdlMouse.getMethod("SDL_SetCursor", long.class);
            getDefault = sdlMouse.getMethod("SDL_GetDefaultCursor");
            onMain = Class.forName("me.eigenraven.lwjgl3ify.client.MainThreadExec", true, CursorBackend.class.getClassLoader())
                .getMethod("runOnMainThread", Runnable.class);
        } catch (Throwable t) {
            sdlMouse = null; // not lwjgl3ify (or a shape of it we do not know): decline quietly
        }
        return sdlMouse != null;
    }

    private static long cursor(final int i) throws Exception {
        Long known = cache.get(i);
        if (known != null) return known;
        final int constant = sdlMouse.getField(NAMES[i]).getInt(null);
        final long[] out = new long[1];
        onMain(new Runnable() {
            public void run() {
                try { out[0] = (Long) create.invoke(null, constant); } catch (Throwable t) { throw new RuntimeException(t); }
            }
        });
        cache.put(i, out[0]);
        return out[0];
    }

    private static void setOnMain(final long c) {
        onMain(new Runnable() {
            public void run() {
                try { set.invoke(null, c); } catch (Throwable t) { throw new RuntimeException(t); }
            }
        });
    }

    private static void onMain(Runnable r) {
        try { onMain.invoke(null, r); } catch (Exception e) { throw new RuntimeException(e); }
    }

    private static void disable(Throwable t) {
        failed = true;
        active = false;
        WikiLog.warn("SDL system cursors are unavailable under lwjgl3ify, using the fallback cursors: {}", t.toString());
    }

    private static int index(int shape) {
        switch (shape) {
            case 0x36002: return 0;  // TEXT
            case 0x36003: return 1;  // CROSSHAIR
            case 0x36004: return 2;  // POINTER (hand)
            case 0x36005: return 3;  // EW_RESIZE
            case 0x36006: return 4;  // NS_RESIZE
            case 0x36007: return 5;  // NWSE_RESIZE
            case 0x36008: return 6;  // NESW_RESIZE
            case 0x36009: return 7;  // MOVE
            case 0x3600A: return 8;  // NOT_ALLOWED
            case 0x7F001: return 9;  // WAIT
            case 0x7F002: return 10; // PROGRESS
            default: return -1;
        }
    }
}
