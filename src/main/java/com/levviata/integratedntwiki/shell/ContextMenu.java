package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import java.util.List;

/**
 * The geometry of a shell context menu (page, tab or marker menu): rows of {@link #ITEM_H}, a 2 unit margin, kept inside the
 * shell. Pure: the Minecraft-drawn shell and the desktop window both lay a menu out the same way. A row whose label is
 * {@code null} is a separator line.
 */
public final class ContextMenu {
    private ContextMenu() {}

    public static final int ITEM_H = 12, PAD_TOP = 2, SIDE = 7;

    /** One row. {@code shortcut} is a right-aligned hint; a separator has a null label. */
    public record Item(String label, String shortcut, boolean enabled) {
        public static Item separator() { return new Item(null, "", false); }
        public boolean isSeparator() { return label == null; }
    }

    /** The menu's box for rows needing {@code contentW} units of text, opened at (atX, atY) inside a shell of shellW x shellH. */
    public static Rect place(int rows, int contentW, int atX, int atY, int shellW, int shellH) {
        int w = contentW + 2 * SIDE;
        int h = rows * ITEM_H + 2 * PAD_TOP;
        return new Rect(Math.max(0, Math.min(atX, shellW - w)), Math.max(0, Math.min(atY, shellH - h)), w, h);
    }

    /** Rows shown at once for {@code total} rows in a shell {@code shellH} units tall: all of them, or what fits (at most 20) with a scroll bar. */
    public static int visibleRows(int total, int shellH) {
        return Math.max(1, Math.min(total, Math.min(20, (shellH - 2 * PAD_TOP) / ITEM_H)));
    }

    /** Index of the row at (x, y), or -1 (outside, or on the margin). */
    public static int itemAt(Rect box, int rows, double x, double y) {
        if (x < box.x() || x >= box.right() || y < box.y() + PAD_TOP || y >= box.bottom() - PAD_TOP) return -1;
        int i = (int) ((y - box.y() - PAD_TOP) / ITEM_H);
        return i >= 0 && i < rows ? i : -1;
    }

    /** Whether a click on row {@code i} chooses it (disabled rows and separators only keep the menu open). */
    public static boolean choosable(List<Item> items, int i) {
        return i >= 0 && i < items.size() && !items.get(i).isSeparator() && items.get(i).enabled();
    }

    public static Rect row(Rect box, int i) { return new Rect(box.x() + 1, box.y() + PAD_TOP + i * ITEM_H, box.w() - 2, ITEM_H); }
}
