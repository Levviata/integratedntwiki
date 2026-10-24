package com.levviata.integratedntwiki.shell;

/** Where a dragged tab goes (drag to reorder). Pure; the Minecraft-drawn shell and the desktop window use the same rule. */
public final class TabOrder {
    private TabOrder() {}

    /** The slot under pointer x: tabs start at {@code firstX} and are {@code tabWidth} wide; the result is clamped to the tabs that exist. */
    public static int slotAt(double x, int firstX, int tabWidth, int count) {
        if (count <= 0 || tabWidth <= 0) return 0;
        int slot = (int) Math.floor((x - firstX) / (double) tabWidth);
        return Math.max(0, Math.min(slot, count - 1));
    }

    /** Pinned tabs keep to the group at the left, the others to the group after it (the same rule as {@code BrowserSession.moveTab}). */
    public static int clamp(boolean pinned, int to, int pinnedCount, int count) {
        int clamped = pinned ? Math.min(to, pinnedCount - 1) : Math.max(to, pinnedCount);
        return Math.max(0, Math.min(clamped, count - 1));
    }
}
