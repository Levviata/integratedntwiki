package com.levviata.integratedntwiki.shell;

/**
 * Page keys the shell handles itself instead of forwarding blindly to Chromium. Pure (no Minecraft or GLFW classes; the
 * numeric GLFW key values are copied below) so it can be tested.
 * <ul>
 *   <li>Copy / cut: Chromium's own copy in an off-screen browser does not reliably reach the OS clipboard, so these keys
 *       are bridged (see {@code ClipboardBridge}). Paste, select all and undo are not here: Chromium handles them.</li>
 *   <li>Shift+Backspace: Chromium's "Forward", but only when no text field has the keyboard, where it is a plain
 *       Backspace. Only the chord is recognised here; whether a field is focused is asked of the page.</li>
 * </ul>
 */
public final class PageKeys {
    public enum Clip { COPY, CUT }

    private static final int CHORD = Shortcuts.MOD_SHIFT | Shortcuts.MOD_CONTROL | Shortcuts.MOD_ALT;
    static final int K_C = 67, K_X = 88, K_BACKSPACE = 259, K_INSERT = 260, K_DELETE = 261;

    private PageKeys() {}

    /** @return the clipboard operation this key chord is (Ctrl+C, Ctrl+Insert, Ctrl+X, Shift+Delete), or null */
    public static Clip clip(int key, int modifiers) {
        int chord = modifiers & CHORD;
        if (chord == Shortcuts.MOD_CONTROL) {
            if (key == K_C || key == K_INSERT) return Clip.COPY;
            if (key == K_X) return Clip.CUT;
        } else if (chord == Shortcuts.MOD_SHIFT && key == K_DELETE) {
            return Clip.CUT;
        }
        return null;
    }

    /** Shift+Backspace, with no Ctrl or Alt. */
    public static boolean forwardChord(int key, int modifiers) {
        return (modifiers & CHORD) == Shortcuts.MOD_SHIFT && key == K_BACKSPACE;
    }
}
