package com.levviata.integratedntwiki.compat;

/**
 * 1.7.10 has no window library of its own to ask for cursors (the 1.12.2 version uses Cleanroom's SDL 3): every shape is declined here, so
 * {@link GLFW#glfwCreateStandardCursor} goes on to the Windows pixel cursors ({@link SystemCursors}) and then the drawn ones.
 */
final class CursorBackend {
    private CursorBackend() {}

    static long standard(int shape) { return 0L; }

    static boolean apply(long handle) { return false; }
}
