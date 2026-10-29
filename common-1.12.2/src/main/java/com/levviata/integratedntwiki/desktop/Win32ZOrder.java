package com.levviata.integratedntwiki.desktop;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.Array;
import java.util.Optional;

/**
 * The two user32 calls needed to keep the desktop browser above a fullscreen game: read whether a window is in the topmost band and put it in
 * or out of it ({@code GetWindowLongPtrW(GWL_EXSTYLE)} / {@code SetWindowPos(HWND_TOPMOST | HWND_NOTOPMOST)}). Windows, 64-bit only.
 *
 * <p>Everything goes through reflection on {@code java.lang.foreign}, so this compiles and loads on any Java (the legacy targets are built
 * for Java 8 bytecode, where that package does not exist) and simply reports {@link #supported()} false where the foreign-function API is not
 * there (Java 8, 17). On Java 21 the API is a preview one; whether it can be reached without {@code --enable-preview} is not verified, and
 * a failure just means "not supported" here. Pointers are passed as {@code long} (a 64-bit handle), so no foreign memory types are needed.
 */
final class Win32ZOrder {
    private Win32ZOrder() {}

    private static final long HWND_TOPMOST = -1L, HWND_NOTOPMOST = -2L;
    private static final int SWP_NOSIZE = 0x1, SWP_NOMOVE = 0x2, SWP_NOACTIVATE = 0x10, GWL_EXSTYLE = -20, WS_EX_TOPMOST = 0x8;

    private static boolean tried, ok;
    private static String reason = "";
    private static MethodHandle setWindowPos, getWindowLongPtr, isIconic, showWindow;

    /** Whether the calls can be made on this system (Windows x64 with a usable foreign-function API). */
    static synchronized boolean supported() {
        if (!tried) {
            tried = true;
            try {
                String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
                if (!os.contains("win") || !System.getProperty("os.arch", "").contains("64")) {
                    reason = "not 64-bit Windows";
                } else {
                    init();
                    ok = true;
                }
            } catch (Throwable t) {
                reason = t.toString();
            }
        }
        return ok;
    }

    /** Why {@link #supported()} is false (empty when it is true). */
    static synchronized String reason() {
        return reason;
    }

    static boolean topmost(long hwnd) throws Throwable {
        long style = (long) getWindowLongPtr.invoke(hwnd, GWL_EXSTYLE);
        return (style & WS_EX_TOPMOST) != 0L;
    }

    /** Whether the window is minimized (what SDL does to an exclusive fullscreen window that loses the keyboard). */
    static boolean iconic(long hwnd) throws Throwable {
        return (int) isIconic.invoke(hwnd) != 0;
    }

    /** Un-minimizes the window without activating it ({@code ShowWindow(SW_SHOWNOACTIVATE)}); false if it was not minimized or the call failed. */
    static boolean restoreNoActivate(long hwnd) throws Throwable {
        if (!iconic(hwnd)) return false;
        showWindow.invoke(hwnd, 4 /* SW_SHOWNOACTIVATE */);
        return !iconic(hwnd);
    }

    /** Puts the window in the topmost band ({@code true}) or out of it, without moving, resizing or activating it. */
    static boolean setTopmost(long hwnd, boolean topmost) throws Throwable {
        int result = (int) setWindowPos.invoke(hwnd, topmost ? HWND_TOPMOST : HWND_NOTOPMOST, 0, 0, 0, 0, SWP_NOSIZE | SWP_NOMOVE | SWP_NOACTIVATE);
        return result != 0;
    }

    private static void init() throws Throwable {
        Class<?> linkerC = Class.forName("java.lang.foreign.Linker");
        Class<?> arenaC = Class.forName("java.lang.foreign.Arena");
        Class<?> lookupC = Class.forName("java.lang.foreign.SymbolLookup");
        Class<?> layoutC = Class.forName("java.lang.foreign.MemoryLayout");
        Class<?> valueC = Class.forName("java.lang.foreign.ValueLayout");
        Class<?> descC = Class.forName("java.lang.foreign.FunctionDescriptor");
        Class<?> segC = Class.forName("java.lang.foreign.MemorySegment");
        Class<?> optC = Class.forName("java.lang.foreign.Linker$Option");
        Object linker = linkerC.getMethod("nativeLinker").invoke(null);
        Object user32 = lookupC.getMethod("libraryLookup", String.class, arenaC).invoke(null, "user32", arenaC.getMethod("global").invoke(null));
        Object jInt = valueC.getField("JAVA_INT").get(null), jLong = valueC.getField("JAVA_LONG").get(null);
        Object optNone = Array.newInstance(optC, 0);
        for (int i = 0; i < 4; i++) {
            String name = i == 0 ? "SetWindowPos" : i == 1 ? "GetWindowLongPtrW" : i == 2 ? "IsIconic" : "ShowWindow";
            Object result = i == 1 ? jLong : jInt;
            Object[] params = i == 0 ? new Object[] {jLong, jLong, jInt, jInt, jInt, jInt, jInt} : i == 1 ? new Object[] {jLong, jInt} : i == 2 ? new Object[] {jLong} : new Object[] {jLong, jInt};
            Object symbol = ((Optional<?>) lookupC.getMethod("find", String.class).invoke(user32, name)).orElseThrow();
            Object layouts = Array.newInstance(layoutC, params.length);
            for (int p = 0; p < params.length; p++) Array.set(layouts, p, params[p]);
            Object descriptor = descC.getMethod("of", layoutC, layouts.getClass()).invoke(null, result, layouts);
            MethodHandle handle = (MethodHandle) linkerC.getMethod("downcallHandle", segC, descC, optNone.getClass()).invoke(linker, symbol, descriptor, optNone);
            if (i == 0) setWindowPos = handle; else if (i == 1) getWindowLongPtr = handle; else if (i == 2) isIconic = handle; else showWindow = handle;
        }
    }
}
