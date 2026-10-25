package com.levviata.integratedntwiki.shell;

/**
 * The rules of rebinding a key from the browser's Controls menu, copied from NeoForge 26.2's Key Binds screen so every loader (and both
 * shells) behaves the same: click a key, press the new one with the modifiers held; Esc unbinds; a modifier key alone does nothing
 * (it is waiting for the key it goes with). Pure: GLFW numbers in, a decision out.
 */
public final class KeyRebind {
    public static final int MOD_SHIFT = 1, MOD_CONTROL = 2, MOD_ALT = 4;
    private static final int KEY_ESCAPE = 256, FIRST_MODIFIER_KEY = 340, LAST_MODIFIER_KEY = 347;

    public enum Kind { WAIT, UNBIND, BIND }

    /** What to do with a key press while a mapping is being rebound. {@code key} and {@code mods} are meaningful for BIND only. */
    public record Outcome(Kind kind, int key, int mods) {}

    private KeyRebind() {}

    /** Left / right Shift, Ctrl, Alt and Super. */
    public static boolean isModifierKey(int glfwKey) {
        return glfwKey >= FIRST_MODIFIER_KEY && glfwKey <= LAST_MODIFIER_KEY;
    }

    public static Outcome onKey(int glfwKey, int heldMods) {
        if (isModifierKey(glfwKey)) return new Outcome(Kind.WAIT, -1, 0);
        if (glfwKey == KEY_ESCAPE) return new Outcome(Kind.UNBIND, -1, 0);
        return new Outcome(Kind.BIND, glfwKey, heldMods & (MOD_SHIFT | MOD_CONTROL | MOD_ALT));
    }

    /** "Ctrl + Alt + " (empty for none): the modifier part of a key's text. */
    public static String modsText(int mods) {
        StringBuilder sb = new StringBuilder();
        if ((mods & MOD_CONTROL) != 0) sb.append("Ctrl + ");
        if ((mods & MOD_ALT) != 0) sb.append("Alt + ");
        if ((mods & MOD_SHIFT) != 0) sb.append("Shift + ");
        return sb.toString();
    }

    /** The line index under a click at {@code y} in a list whose first visible row starts at {@code bodyY}, or -1. */
    public static int lineAt(int y, int bodyY, int rowHeight, int scroll, int lineCount) {
        if (y < bodyY || rowHeight <= 0) return -1;
        int index = scroll + (y - bodyY) / rowHeight;
        return index >= 0 && index < lineCount ? index : -1;
    }
}
