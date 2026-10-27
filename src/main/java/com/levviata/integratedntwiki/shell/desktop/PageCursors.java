package com.levviata.integratedntwiki.shell.desktop;

import java.awt.Cursor;

/**
 * Chromium's cursor types (by their {@code CefCursorType} names) as AWT cursor types, for the desktop window. Pure: only the integer
 * constants of {@link Cursor} are used, so it runs without a display. AWT has no "not allowed", "help", "grab" or zoom cursors; those
 * fall back to the nearest one (hand for grab) or the arrow.
 */
public final class PageCursors {
    /** Not an AWT type: the page wants no cursor at all (video playing, games). */
    public static final int NONE = -1;

    private PageCursors() {}

    public static int awtType(String cefName) {
        if (cefName == null) return Cursor.DEFAULT_CURSOR;
        return switch (cefName) {
            case "NONE" -> NONE;
            case "HAND", "GRAB", "GRABBING" -> Cursor.HAND_CURSOR;
            case "IBEAM", "VERTICAL_IBEAM" -> Cursor.TEXT_CURSOR;
            case "CROSS", "CELL" -> Cursor.CROSSHAIR_CURSOR;
            case "WAIT", "PROGRESS" -> Cursor.WAIT_CURSOR;
            case "MOVE", "MIDDLE_PANNING", "EAST_PANNING", "NORTH_PANNING", "NORTH_EAST_PANNING", "NORTH_WEST_PANNING",
                 "SOUTH_PANNING", "SOUTH_EAST_PANNING", "SOUTH_WEST_PANNING", "WEST_PANNING" -> Cursor.MOVE_CURSOR;
            case "EAST_RESIZE", "WEST_RESIZE", "EAST_WEST_RESIZE", "COLUMN_RESIZE" -> Cursor.E_RESIZE_CURSOR;
            case "NORTH_RESIZE", "SOUTH_RESIZE", "NORTH_SOUTH_RESIZE", "ROW_RESIZE" -> Cursor.N_RESIZE_CURSOR;
            case "NORTH_EAST_RESIZE", "SOUTH_WEST_RESIZE", "NORTH_EAST_SOUTH_WEST_RESIZE" -> Cursor.NE_RESIZE_CURSOR;
            case "NORTH_WEST_RESIZE", "SOUTH_EAST_RESIZE", "NORTH_WEST_SOUTH_EAST_RESIZE" -> Cursor.NW_RESIZE_CURSOR;
            default -> Cursor.DEFAULT_CURSOR; // POINTER, HELP, ALIAS, COPY, NO_DROP, NOT_ALLOWED, ZOOM_*, CONTEXT_MENU, CUSTOM
        };
    }
}
