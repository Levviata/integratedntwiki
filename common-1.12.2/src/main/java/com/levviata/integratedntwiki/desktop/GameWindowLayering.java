package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;

import java.lang.reflect.Method;

/**
 * Lets the desktop browser window stay above a fullscreen Minecraft (Windows): the Cleanroom 1.12.2 version of the shared class
 * (same package-private API, same behaviour as the NeoForge 26.2 one, which uses GLFW).
 *
 * <p>Cleanroom's window is an SDL 3 window ({@code com.cleanroommc.client.sdl.Window}); SDL puts a fullscreen window in the topmost band, so
 * the topmost desktop window is covered as soon as the game is clicked. While the desktop window is shown and set to stay on top, this takes
 * a fullscreen game window out of the topmost band ({@code SetWindowPos(HWND_NOTOPMOST)}, via {@link Win32ZOrder}) and puts it back when the
 * desktop window goes away or the game leaves fullscreen. It is checked on every call, so a window that SDL puts back into the band is taken
 * out again. The log of an exclusive-fullscreen game showed SDL <b>does</b> minimize it when the desktop window takes the focus (minimized=true), so a minimized game window is restored without activating it (unverified; SDL may minimize it again).
 * Cleanroom's classes are reached by reflection (no compile-time dependency on its internals; its source is visible, not open, and nothing is
 * copied). Render thread only; every failure is logged once and leaves the game as it was. Unverified in game.
 */
final class GameWindowLayering {
    private GameWindowLayering() {}

    private static boolean demoted;     // the game window was taken out of the topmost band by us
    private static boolean failed;
    private static int lastState = -1, logged, restoreLogged;
    private static long lastRestore;
    private static Method windowOf;     // SDL.window()
    private static Method nativeHandle; // Window.nativeHandle(): the HWND
    private static Method fullscreen;   // Window.fullscreen(): true for fullscreen and for a borderless window covering the display

    /** Call once per frame/tick with whether the desktop window is up and set to stay on top. */
    static void update(boolean wantOnTop) {
        if (failed) return;
        if (!Win32ZOrder.supported()) {
            if (Win32ZOrder.reason().startsWith("not 64-bit Windows")) failed = true; // nothing to do, ever
            else fail("the foreign-function API is not usable: " + Win32ZOrder.reason());
            return;
        }
        try {
            if (windowOf == null) {
                Class<?> sdl = Class.forName("com.cleanroommc.client.sdl.SDL");
                windowOf = sdl.getMethod("window");
                Class<?> window = Class.forName("com.cleanroommc.client.sdl.Window");
                nativeHandle = window.getMethod("nativeHandle");
                fullscreen = window.getMethod("fullscreen");
            }
            Object window = windowOf.invoke(null);
            if (window == null) return; // not created yet
            boolean full = (boolean) fullscreen.invoke(window);
            long handle = (long) nativeHandle.invoke(window);
            int state = (wantOnTop ? 1 : 0) | (full ? 2 : 0) | (handle != 0L && Win32ZOrder.topmost(handle) ? 4 : 0) | (handle != 0L && Win32ZOrder.iconic(handle) ? 8 : 0);
            if (state != lastState && logged++ < 40) { // every change of (on-top wanted, SDL fullscreen, topmost band), to see what leaves fullscreen and when
                lastState = state;
                WikiLog.info("Desktop browser above fullscreen: on-top wanted={}, SDL fullscreen={}, game window topmost={}, minimized={}, hwnd {}", wantOnTop, full, (state & 4) != 0, (state & 8) != 0, Long.toHexString(handle));
            }
            if (wantOnTop && full) {
                long hwnd = (long) nativeHandle.invoke(window);
                if (hwnd != 0L && (state & 8) != 0 && System.nanoTime() - lastRestore > 250_000_000L) { // SDL minimizes an exclusive fullscreen window when it loses focus (log: minimized=true)
                    lastRestore = System.nanoTime();
                    boolean restored = Win32ZOrder.restoreNoActivate(hwnd);
                    if (restoreLogged++ < 8) WikiLog.info("Game window was minimized by the focus change: restored without activating it = {}", restored);
                }
                if (hwnd != 0L && Win32ZOrder.topmost(hwnd) && Win32ZOrder.setTopmost(hwnd, false) && !demoted) {
                    demoted = true;
                    WikiLog.info("Game window taken out of the topmost band so the desktop browser can stay above the fullscreen game");
                }
            } else if (demoted) {
                long hwnd = (long) nativeHandle.invoke(window);
                if (full && hwnd != 0L && !Win32ZOrder.topmost(hwnd)) Win32ZOrder.setTopmost(hwnd, true); // back as SDL had it
                demoted = false;
            }
        } catch (Throwable t) { // another Cleanroom, a changed API: leave the game alone
            fail(t.toString());
        }
    }

    private static void fail(String why) {
        failed = true;
        WikiLog.warn("Keeping the desktop browser above a fullscreen game is unavailable: {}", why);
    }
}
