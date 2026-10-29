package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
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

    /** The user32 functions used; raw pointers keep the declaration free of JNA platform structures. */
    public interface User32 extends Library {
        int SetWindowPos(Pointer hWnd, Pointer hWndInsertAfter, int x, int y, int cx, int cy, int flags);
        int GetWindowLongW(Pointer hWnd, int index);
        Pointer GetWindow(Pointer hWnd, int cmd);
        Pointer GetForegroundWindow();
        int IsIconic(Pointer hWnd);
        Pointer FindWindowExW(Pointer parent, Pointer after, WString className, WString title);
        int GetWindowThreadProcessId(Pointer hWnd, IntByReference pid);
        int IsWindowVisible(Pointer hWnd);
        int GetWindowTextW(Pointer hWnd, Pointer buffer, int max);
    }

    private static boolean demoted;      // the game window was taken out of the topmost band by us
    private static boolean iconifyOff;   // GLFW auto-iconify was turned off by us
    private static boolean failed;
    private static User32 user32;
    private static long nextCheck;       // the topmost state is re-read a few times a second, not every frame
    private static int lastState = -1;   // (on-top wanted, game fullscreen) as last logged
    private static int logged;           // diagnostics are logged for the first few changes only

    private static final long HWND_TOPMOST = -1L, HWND_NOTOPMOST = -2L;
    private static final int SWP_NOSIZE = 0x1, SWP_NOMOVE = 0x2, SWP_NOACTIVATE = 0x10;
    private static final int GWL_EXSTYLE = -20, WS_EX_TOPMOST = 0x8;
    private static final long CHECK_NANOS = 250_000_000L;
    private static long lastForeground;
    private static int forcedLogged;
    private static int diagLogged;

    /** Call once per frame/tick with whether the desktop window is up and set to stay on top. */
    static void update(boolean wantOnTop) {
        if (failed || !isWindows()) return;
        try {
            long handle = GLFW.glfwGetCurrentContext();
            if (handle == 0L) return;
            boolean fullscreen = GLFW.glfwGetWindowMonitor(handle) != 0L;
            int state = (wantOnTop ? 1 : 0) | (fullscreen ? 2 : 0);
            if (state != lastState) {
                lastState = state;
                WikiLog.info("Desktop browser above fullscreen: on-top wanted={}, game fullscreen={}", wantOnTop, fullscreen);
            }
            if (wantOnTop && !iconifyOff) {
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_FALSE);
                iconifyOff = true;
            }
            if (wantOnTop && fullscreen) {
                long now = System.nanoTime();
                if (!demoted || now - nextCheck >= 0) { // GLFW puts a fullscreen window back in the topmost band whenever the game re-applies its mode
                    nextCheck = now + CHECK_NANOS;
                    long hwnd = org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(handle);
                    if (hwnd == 0L) {
                        if (logged++ < 8) WikiLog.warn("Desktop browser above fullscreen: GLFW gave no Win32 window handle for the game window");
                    } else {
                        boolean before = isTopmost(hwnd);
                        if (!demoted || before) {
                            boolean ok = place(hwnd, HWND_NOTOPMOST);
                            boolean after = isTopmost(hwnd);
                            if (logged++ < 8)
                                WikiLog.info("Desktop browser above fullscreen: game window {} topmost before={} SetWindowPos={} topmost after={}",
                                        Long.toHexString(hwnd), before, ok, after);
                            demoted = ok && !after;
                        }
                        int forced = forceOwnWindowsTopmost(hwnd);
                        if (forced > 0 && forcedLogged++ < 8) WikiLog.info("Desktop browser above fullscreen: put {} AWT window(s) of this game into the topmost band", forced);
                        long fg = foreground();
                        if (diagLogged < 24 && (fg != lastForeground || diagLogged == 0)) { // each change of the active window: what sits above the game then
                            lastForeground = fg;
                            diagLogged++;
                            WikiLog.info("Desktop browser above fullscreen: z-order {}", describe(hwnd));
                        }
                    }
                }
            } else if (demoted && (!wantOnTop || !fullscreen)) {
                if (fullscreen) place(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(handle), HWND_TOPMOST); // back as GLFW had it; a windowed game was never topmost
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

    private static boolean place(long hwnd, long insertAfter) {
        if (hwnd == 0L) return false;
        if (user32 == null) user32 = Native.load("user32", User32.class);
        return user32.SetWindowPos(Pointer.createConstant(hwnd), Pointer.createConstant(insertAfter), 0, 0, 0, 0,
                SWP_NOSIZE | SWP_NOMOVE | SWP_NOACTIVATE) != 0;
    }

    /**
     * Puts this process's visible AWT frames (the desktop browser) into the topmost band. {@code Frame.setAlwaysOnTop} only reaches Windows
     * when the property changes, and on Minecraft 1.20.1 / 1.21.1 the frame ended up below the fullscreen game although it said "on top"
     * (the z-order log shows the game with nothing above it while the browser window is the foreground window). Windows is asked directly
     * and the answer is read back, so a flag that was lost is set again. Other programs' windows are never touched (process id is checked).
     */
    private static int forceOwnWindowsTopmost(long gameHwnd) {
        if (user32 == null) user32 = Native.load("user32", User32.class);
        int changed = 0;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        // 1) the AWT windows themselves, asked for their native handle (no guessing by class name or process)
        for (java.awt.Window w : java.awt.Window.getWindows()) {
            if (!w.isShowing()) continue;
            long handle;
            try { handle = Native.getWindowID(w); } catch (Throwable t) { continue; }
            if (handle == 0L || handle == gameHwnd || !seen.add(handle)) continue;
            boolean top = isTopmost(handle);
            if (ownLogged < 12) { ownLogged++; WikiLog.info("Desktop browser above fullscreen: AWT window {} {} topmost={}", w.getClass().getSimpleName(), Long.toHexString(handle), top); }
            if (!top && place(handle, HWND_TOPMOST)) changed++;
        }
        // 2) any other visible AWT frame of this process (in case Window.getWindows() missed one)
        int pid = (int) ProcessHandle.current().pid();
        Pointer h = null;
        for (int guard = 0; guard < 64; guard++) {
            h = user32.FindWindowExW(null, h, new WString("SunAwtFrame"), null);
            if (h == null) break;
            long handle = Pointer.nativeValue(h);
            if (handle == gameHwnd || user32.IsWindowVisible(h) == 0 || !seen.add(handle)) continue;
            IntByReference owner = new IntByReference();
            user32.GetWindowThreadProcessId(h, owner);
            if (owner.getValue() != pid) continue;
            if (!isTopmost(handle) && place(handle, HWND_TOPMOST)) changed++;
        }
        return changed;
    }

    private static int ownLogged;

    private static long foreground() {
        if (user32 == null) user32 = Native.load("user32", User32.class);
        Pointer p = user32.GetForegroundWindow();
        return p == null ? 0L : Pointer.nativeValue(p);
    }

    /** The game window's state and the windows directly above it (front first), for the log. */
    private static String describe(long hwnd) {
        if (user32 == null) user32 = Native.load("user32", User32.class);
        StringBuilder sb = new StringBuilder();
        Pointer fg = user32.GetForegroundWindow();
        sb.append("game ").append(Long.toHexString(hwnd)).append(" iconic=").append(user32.IsIconic(Pointer.createConstant(hwnd)) != 0)
          .append(" foreground=").append(fg == null ? "none" : Long.toHexString(Pointer.nativeValue(fg)));
        Pointer above = Pointer.createConstant(hwnd);
        for (int i = 0; i < 6; i++) {
            above = user32.GetWindow(above, 3 /* GW_HWNDPREV */);
            if (above == null) break;
            long h = Pointer.nativeValue(above);
            if (user32.IsWindowVisible(above) == 0) continue;
            com.sun.jna.Memory buf = new com.sun.jna.Memory(256 * 2L);
            int n = user32.GetWindowTextW(above, buf, 256);
            sb.append(" | above ").append(Long.toHexString(h)).append(isTopmost(h) ? " topmost" : "").append(" '").append(n > 0 ? buf.getWideString(0) : "").append('\'');
        }
        return sb.toString();
    }

    /** Whether the window is in the topmost band right now (WS_EX_TOPMOST), read from Windows rather than assumed. */
    private static boolean isTopmost(long hwnd) {
        if (user32 == null) user32 = Native.load("user32", User32.class);
        return (user32.GetWindowLongW(Pointer.createConstant(hwnd), GWL_EXSTYLE) & WS_EX_TOPMOST) != 0;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    }
}
