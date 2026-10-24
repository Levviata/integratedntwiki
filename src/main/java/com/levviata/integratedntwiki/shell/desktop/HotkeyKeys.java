package com.levviata.integratedntwiki.shell.desktop;

/**
 * Maps a GLFW key (what the key binding holds) to a Windows virtual-key code for the system-wide hotkey. Pure.
 * Only keys that have a plain virtual-key code are supported (letters, digits, F1..F24, space); anything else returns 0
 * and the global hotkey is simply not registered for it (the in-game binding still works as before).
 */
public final class HotkeyKeys {
    public static final int WIN_ALT = 0x1, WIN_CONTROL = 0x2, WIN_SHIFT = 0x4;

    private HotkeyKeys() {}

    /** The Windows virtual-key code for a GLFW key, or 0 when unsupported. */
    public static int virtualKey(int glfwKey) {
        if (glfwKey >= 65 && glfwKey <= 90) return glfwKey;          // A..Z
        if (glfwKey >= 48 && glfwKey <= 57) return glfwKey;          // 0..9
        if (glfwKey >= 290 && glfwKey <= 313) return 0x70 + (glfwKey - 290); // F1..F24
        if (glfwKey == 32) return 0x20;
        return 0;
    }

    /** GLFW modifier bits (shift 1, ctrl 2, alt 4) as RegisterHotKey modifier flags. */
    public static int windowsModifiers(int glfwMods) {
        int m = 0;
        if ((glfwMods & 1) != 0) m |= WIN_SHIFT;
        if ((glfwMods & 2) != 0) m |= WIN_CONTROL;
        if ((glfwMods & 4) != 0) m |= WIN_ALT;
        return m;
    }

    /** One int for the hotkey thread: {@code modifiers << 16 | virtualKey}; 0 when the key cannot be a global hotkey. */
    public static int spec(int glfwKey, int glfwMods) {
        int vk = virtualKey(glfwKey);
        return vk == 0 ? 0 : (windowsModifiers(glfwMods) << 16) | vk;
    }
}
