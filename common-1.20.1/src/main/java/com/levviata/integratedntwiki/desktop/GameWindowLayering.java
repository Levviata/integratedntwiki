package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import org.lwjgl.glfw.GLFW;

/**
 * Lets the desktop browser window stay above a fullscreen Minecraft (Windows). This is the Minecraft 1.20.1 / 1.21.1 version of the shared
 * class (same package-private API, same behaviour): the NeoForge 26.2 one calls {@code SetWindowPos} through {@code java.lang.foreign}, which
 * is not a stable API on Java 17 and still a preview API on Java 21. Here the same Win32 call goes through JNA, which these Minecraft
 * versions already ship (as for {@code GlobalHotkey}). The game window is {@code glfwGetCurrentContext()}; "fullscreen" is "has a monitor".
 * Render thread only; every failure is logged once and leaves the game as it was.
 */
final class GameWindowLayering {
    private GameWindowLayering() {}

    /** The one user32 function used; raw pointers keep the declaration free of JNA platform structures. */
    public interface User32 extends Library {
        int SetWindowPos(Pointer hWnd, Pointer hWndInsertAfter, int x, int y, int cx, int cy, int flags);
    }

    private static boolean demoted;      // the game window was taken out of the topmost band by us
    private static boolean iconifyOff;   // GLFW auto-iconify was turned off by us
    private static boolean failed;
    private static User32 user32;

    private static final long HWND_TOPMOST = -1L, HWND_NOTOPMOST = -2L;
    private static final int SWP_NOSIZE = 0x1, SWP_NOMOVE = 0x2, SWP_NOACTIVATE = 0x10;

    /** Call once per frame/tick with whether the desktop window is up and set to stay on top. */
    static void update(boolean wantOnTop) {
        if (failed || !isWindows()) return;
        try {
            long handle = GLFW.glfwGetCurrentContext();
            if (handle == 0L) return;
            boolean fullscreen = GLFW.glfwGetWindowMonitor(handle) != 0L;
            if (wantOnTop && !iconifyOff) {
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_FALSE);
                iconifyOff = true;
            }
            if (wantOnTop && fullscreen && !demoted) {
                if (place(handle, HWND_NOTOPMOST)) {
                    demoted = true;
                    WikiLog.info("Game window taken out of the topmost band so the desktop browser can stay above the fullscreen game");
                }
            } else if (demoted && (!wantOnTop || !fullscreen)) {
                if (fullscreen) place(handle, HWND_TOPMOST); // back as GLFW had it; a windowed game was never topmost
                demoted = false;
            }
            if (!wantOnTop && iconifyOff) {
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_TRUE);
                iconifyOff = false;
            }
        } catch (Throwable t) { // missing native access, a changed API: leave the game alone
            failed = true;
            WikiLog.warn("Keeping the desktop browser above a fullscreen game is unavailable: {}", t.toString());
        }
    }

    private static boolean place(long glfwHandle, long insertAfter) {
        long hwnd = org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
        if (hwnd == 0L) return false;
        if (user32 == null) user32 = Native.load("user32", User32.class);
        return user32.SetWindowPos(Pointer.createConstant(hwnd), Pointer.createConstant(insertAfter), 0, 0, 0, 0,
                SWP_NOSIZE | SWP_NOMOVE | SWP_NOACTIVATE) != 0;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    }
}
