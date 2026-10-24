package com.levviata.integratedntwiki.shell;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small pixel-art glyphs for the shell buttons, drawn with plain fills (no font or texture dependency). */
public final class Icons {
    public static final String[] CLOSE = IconGlyphs.CLOSE;
    public static final String[] MINIMIZE = IconGlyphs.MINIMIZE;
    public static final String[] PLUS = IconGlyphs.PLUS;
    public static final String[] BACK = IconGlyphs.BACK;
    public static final String[] FORWARD = IconGlyphs.FORWARD;
    public static final String[] RELOAD = IconGlyphs.RELOAD;
    public static final String[] GLOBE = IconGlyphs.GLOBE;
    public static final String[] MINUS = IconGlyphs.MINUS;
    public static final String[] ZOOM = IconGlyphs.ZOOM;
    public static final String[] CHEVRON_UP = IconGlyphs.CHEVRON_UP;
    public static final String[] CHEVRON_DOWN = IconGlyphs.CHEVRON_DOWN;
    public static final String[] MAXIMIZE = IconGlyphs.MAXIMIZE;
    public static final String[] RESTORE = IconGlyphs.RESTORE;
    public static final String[] MARKER = IconGlyphs.MARKER;
    public static final String[] KEYS = IconGlyphs.KEYS;
    public static final int SIZE = IconGlyphs.SIZE;

    private Icons() {}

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
