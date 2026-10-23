package com.levviata.integratedntwiki.shell;

/**
 * Where a maximized window goes when it is picked up by its tab strip and pulled away (like Chrome): back to its
 * previous size, under the pointer, so the pointer stays at the same relative spot along the title area.
 * Pure (no Minecraft types).
 */
public final class WindowRestore {
    private WindowRestore() {}

    /** Left edge of the restored window: the pointer keeps its proportional position, and the window stays on screen. */
    public static int x(int pointerX, int screenW, int restoredW) {
        int left = pointerX - (int) Math.round(restoredW * (double) pointerX / Math.max(1, screenW));
        return Math.max(0, Math.min(left, Math.max(0, screenW - restoredW)));
    }

    /** Top edge: the pointer lands in the middle of the tab strip. */
    public static int y(int pointerY) {
        return Math.max(0, pointerY - ShellLayout.FRAME_TOP - ShellLayout.TAB_BAR / 2);
    }
}
