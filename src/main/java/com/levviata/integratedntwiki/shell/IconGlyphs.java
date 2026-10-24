package com.levviata.integratedntwiki.shell;

/** The shell's pixel-art glyphs as plain data (9x9, "1" = on): shared by the Minecraft-drawn shell ({@link Icons}) and the desktop window. Pure. */
public final class IconGlyphs {
    private IconGlyphs() {}

    public static final int SIZE = 9;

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
    public static String[] mirror(String[] rows) {
        String[] out = new String[rows.length];
        for (int i = 0; i < rows.length; i++) out[i] = new StringBuilder(rows[i]).reverse().toString();
        return out;
    }
}
