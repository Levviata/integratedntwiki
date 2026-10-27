package com.levviata.integratedntwiki.shell;

/**
 * The geometry of a vertical scroll bar in a shell list (menu, marker panel, key map): where the thumb is for a scroll offset, and the
 * offset a click or drag at a pointer position means. Pure: both shells use it. Offsets count rows (0 .. total - visible).
 *
 * <p>A press on the thumb grabs it where it was pressed; a press on the track elsewhere jumps so the thumb is centred on the pointer and
 * keeps following it while the button is held.
 *
 * @param x       left edge of the bar's hit area, in shell units ({@link #HIT_W} wide)
 * @param top     top of the track
 * @param length  height of the track
 * @param total   rows in the list
 * @param visible rows shown at once
 */
public record ScrollBar(int x, int top, int length, int total, int visible) {
    /** Width of the clickable strip; the thumb drawn in it is {@link #DRAW_W} wide. */
    public static final int HIT_W = 6, DRAW_W = 3;

    public boolean scrollable() { return visible > 0 && total > visible && length > 0; }

    public int max() { return Math.max(0, total - visible); }

    public int thumbLength() { return scrollable() ? Math.min(length, Math.max(8, length * visible / total)) : length; }

    public int thumbTop(int offset) {
        int travel = length - thumbLength();
        int m = max();
        return top + (m == 0 ? 0 : travel * Math.max(0, Math.min(offset, m)) / m);
    }

    public boolean contains(double px, double py) {
        return scrollable() && px >= x && px < x + HIT_W && py >= top && py < top + length;
    }

    /** Where inside the thumb a press at {@code py} holds it (the middle when the press was on the track). */
    public int grab(double py, int offset) {
        int t = thumbTop(offset);
        return py >= t && py < t + thumbLength() ? (int) py - t : thumbLength() / 2;
    }

    /** The scroll offset that puts the grabbed point of the thumb at {@code py}. */
    public int offsetAt(double py, int grab) {
        int travel = length - thumbLength();
        if (travel <= 0 || max() == 0) return 0;
        double pos = Math.max(0, Math.min(travel, py - grab - top));
        return (int) Math.round(pos * max() / travel);
    }
}
