package com.levviata.integratedntwiki.shell.desktop;

/**
 * Forge 1.7.10 version of the shared class (same public API): there is no system-wide hotkey here. The NeoForge 26.2 one calls the
 * Win32 {@code RegisterHotKey} through {@code java.lang.foreign}; the 1.20.1 one through JNA, which 1.7.10 does not ship. Every
 * call is a no-op and {@link #supported()} is false, so the browser's F9 works only while the game is the active window.
 */
public final class GlobalHotkey {
    private GlobalHotkey() {}

    public static void setLogger(java.util.function.Consumer<String> logger) {}

    public static boolean supported() {
        return false;
    }

    public static synchronized void setDesired(int spec) {}

    public static synchronized void setDesired(int slot, int spec) {}

    public static boolean consumePress() {
        return false;
    }

    public static boolean consumePress(int slot) {
        return false;
    }

    public static synchronized void shutdown() {}
}
