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

    /** A key mapping row was rebound in the controls panel ({@code glfwKey} -1: unbound); the game applies it and hands back the new lines. */
    default void rebindKey(String mappingId, int glfwKey, int glfwMods) {}
    /** Phase 7: a controller row was clicked: the game waits for the next controller press and hands back the new lines. */
    default void capturePad(String rowId) {}
    /** Phase 7: the controller-button wait ended without a press (another row, a click elsewhere, the panel closed). */
    default void cancelPadCapture() {}
    /** The row's reset button: a mod key mapping or a controller row goes back to its default; the game hands back the new lines. */
    default void resetRow(String rowId) {}
    /** [Reset Mod Keybinds]. */
    default void resetKeys() {}
    /** [Reset Controller]. */
    default void resetController() {}
    /** Find in page (Chromium does the searching): {@code next} continues the search for the same text. */
    void find(String text, boolean forward, boolean next);
    /** The find bar closed ({@code clear}: drop the highlight and selection; otherwise the current match stays selected). */
    void stopFind(boolean clear);
    /** The marker panel opened: the game answers through {@code showMarkers}. */
    void markers();
    /** Ctrl+D / the panel's + button; the game answers (and offers the new marker's name for editing) through {@code showMarkers}. */
    void markerAdd(boolean atRightClick);
    void markerOpen(String id, boolean newTab);
    void markerDelete(String id);
    void markerRename(String id, String name);
    /** Right-click on a tab: the game answers with that tab's menu through {@code showMenu}. */
    void tabMenu(int index);
    /** Opens the list of all tabs (the button at the end of a crowded tab strip). */
    void tabList();
    /** Right-click on a marker row. */
    void markerMenu(String id);
    /** The row of the open context menu that was chosen (an index into the items last handed to {@code showMenu}). */
    void menuChoose(int item);
    /** The context menu closed without a choice. */
    void menuClosed();
    /** A tab was dragged to a new position. */
    void moveTab(int from, int to);
    /** A zoom typed into the zoom menu's percentage. */
    void zoomPercent(int percent);
    /** The window moved or was resized (desktop space), so it can be restored there later. */
    void boundsChanged(Box bounds);
    /** Ctrl+wheel changed the size of the window's own tabs and toolbar (1..8 pixels per unit): remember it. */
    default void shellSizeChanged(int unit) {}
}
