package com.levviata.integratedntwiki.desktop;

/**
 * Keeping the desktop browser above a fullscreen game is not available on this target: the NeoForge 26.2 class turns off GLFW's
 * auto-iconify and calls {@code SetWindowPos} on the game's GLFW window, and this target has no GLFW window (LWJGL 2 display / SDL 3 window,
 * and on 1.7.10 no {@code java.lang.foreign} either). Every call is a no-op, so the desktop window behaves as before this feature.
 * A later port could take the HWND from SDL ({@code SDL_PROP_WINDOW_WIN32_HWND_POINTER}) on 1.12.2.
 */
final class GameWindowLayering {
    private GameWindowLayering() {}

    static void update(boolean wantOnTop) {
        // no-op
    }
}
