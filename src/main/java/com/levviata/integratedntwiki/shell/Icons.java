package com.levviata.integratedntwiki.shell;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small pixel-art glyphs for the shell buttons, drawn with plain fills (no font or texture dependency). */
public final class Icons {
    public static final String[] CLOSE = {
            "1.......1",
            ".1.....1.",
            "..1...1..",
            "...1.1...",
            "....1....",
            "...1.1...",
            "..1...1..",
            ".1.....1.",
            "1.......1"};
    public static final String[] MINIMIZE = {
            ".........",
            ".........",
            ".........",
            ".........",
            ".........",
            ".........",
            "111111111",
            "111111111",
            "........."};
    public static final String[] PLUS = {
            "....1....",
            "....1....",
            "....1....",
            "....1....",
            "111111111",
            "....1....",
            "....1....",
            "....1....",
            "....1...."};
    public static final String[] BACK = {
            "....1....",
            "...1.....",
            "..1......",
            ".1.......",
            "111111111",
            ".1.......",
            "..1......",
            "...1.....",
            "....1...."};
    public static final String[] FORWARD = mirror(BACK);
    public static final String[] RELOAD = {
            "..11111..",
            ".1.....1.",
            "1.....111",
            "1......11",
            "1.......1",
            "1.......1",
            ".1.....1.",
            "..11111..",
            "........."};
    public static final String[] GLOBE = {
            "..11111..",
            ".1..1..1.",
            "1...1...1",
            "1...1...1",
            "111111111",
            "1...1...1",
            "1...1...1",
            ".1..1..1.",
            "..11111.."};
    public static final String[] MINUS = {
            ".........",
            ".........",
            ".........",
            ".........",
            "111111111",
            ".........",
            ".........",
            ".........",
            "........."};
    /** Magnifying glass: the zoom button. */
    public static final String[] ZOOM = {
            "..111....",
            ".1...1...",
            "1.....1..",
            "1.....1..",
            "1.....1..",
            ".1...1...",
            "..111.1..",
            ".......1.",
            "........1"};
    public static final String[] CHEVRON_UP = {
            ".........",
            ".........",
            "....1....",
            "...1.1...",
            "..1...1..",
            ".1.....1.",
            "1.......1",
            ".........",
            "........."};
    public static final String[] CHEVRON_DOWN = {
            ".........",
            ".........",
            "1.......1",
            ".1.....1.",
            "..1...1..",
            "...1.1...",
            "....1....",
            ".........",
            "........."};
    public static final String[] MAXIMIZE = {
            "111111111",
            "111111111",
            "1.......1",
            "1.......1",
            "1.......1",
            "1.......1",
            "1.......1",
            "1.......1",
            "111111111"};
    /** Shown while maximized: two overlapping windows. */
    public static final String[] RESTORE = {
            "..1111111",
            "..1111111",
            "..1.....1",
            "111111..1",
            "111111..1",
            "1....1111",
            "1....1...",
            "1....1...",
            "111111..."};
    /** A flag on a pole: the marker button. */
    public static final String[] MARKER = {
            "1111.....",
            "1.1111...",
            "1.111111.",
            "1.111111.",
            "1.1111...",
            "1111.....",
            "1........",
            "1........",
            "1........"};
    /** A keyboard: the controls key map button. */
    public static final String[] KEYS = {
            ".........",
            "111111111",
            "1.1.1.1.1",
            "111111111",
            "1.1.1.1.1",
            "111111111",
            "1.11111.1",
            "111111111",
            "........."};
    public static final int SIZE = 9;

    private Icons() {}

    private static String[] mirror(String[] rows) {
        String[] out = new String[rows.length];
        for (int i = 0; i < rows.length; i++) out[i] = new StringBuilder(rows[i]).reverse().toString();
        return out;
    }

    /** Draws {@code glyph} centred in the rectangle (x, y, w, h). */
    public static void drawCentered(GuiGraphicsExtractor g, String[] glyph, int x, int y, int w, int h, int color) {
        int ox = x + (w - SIZE) / 2, oy = y + (h - SIZE) / 2;
        for (int row = 0; row < glyph.length; row++) {
            String line = glyph[row];
            int start = -1;
            for (int col = 0; col <= line.length(); col++) {
                boolean on = col < line.length() && line.charAt(col) == '1';
                if (on && start < 0) start = col;
                if (!on && start >= 0) {
                    g.fill(ox + start, oy + row, ox + col, oy + row + 1, color);
                    start = -1;
                }
            }
        }
    }
}
