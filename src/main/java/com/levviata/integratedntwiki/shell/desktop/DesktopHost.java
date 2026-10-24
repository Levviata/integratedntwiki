package com.levviata.integratedntwiki.shell.desktop;

/**
 * What the desktop window asks of the game. Every method may be called from the window's (AWT) thread and must return
 * quickly: the implementation queues the work onto Minecraft's render thread, the only thread that may touch Chromium.
 * Pixel coordinates are page pixels (physical, relative to the page's top left).
 */
public interface DesktopHost {
    void mouseMove(int px, int py, int mods);
    void mouseExit(int px, int py);
    void mousePress(int px, int py, int button, int clickCount, int mods);
    void mouseRelease(int px, int py, int button, int clickCount, int mods);
    /** {@code amount}: positive scrolls the page up, like Minecraft's wheel. */
    void wheel(int px, int py, double amount, int mods);
    void keyPress(int glfwKey, int mods);
    void keyRelease(int glfwKey, int mods);
    void keyTyped(char c, int mods);
    /** A browser shortcut (Ctrl+T, Ctrl+W, Alt+Left ...) matched by {@code Shortcuts}. */
    void shortcut(com.levviata.integratedntwiki.shell.Shortcuts.Match match);
    /** Ctrl+C (false) / Ctrl+X (true) in the page, through the clipboard bridge. */
    void clip(boolean cut);
    /** Whether the page has the keyboard (the window is focused and the page, not the address field, owns it). */
    void pageFocus(boolean focused);
    void selectTab(int index);
    void closeTab(int index);
    void newTab();
    void back();
    void forward();
    void reloadOrStop();
    /** Text typed into the address field. */
    void navigate(String typed);
    /** The window's close button: ends the browser session. */
    void closeSession();
    /** Back into Minecraft. */
    void dock();
    /** Put the window away (F9, minimize to the session); the tabs stay. */
    void hide();
    /** The [Keys] button or the controls key: asks the game for the current controls, which it hands back through {@code showControls}. */
    void controls();
    /** The window moved or was resized (desktop space), so it can be restored there later. */
    void boundsChanged(Box bounds);
}
