package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.shell.desktop.Box;

/**
 * Resizing a window from any of its four edges and four corners. Pure: no Minecraft, AWT or CEF types, so the Minecraft-drawn
 * shell (shell units, GLFW pointer) and the desktop window (AWT pixels) run exactly the same rules and one test covers both.
 * <p>
 * An edge set is a bit mask of {@link #LEFT}, {@link #TOP}, {@link #RIGHT} and {@link #BOTTOM}; a corner is two bits at once
 * (left+top, right+top, left+bottom, right+bottom). The window is resized by the pointer's movement since the button went
 * down ({@link #resize}), never by the pointer's absolute position, so pressing 2 px inside the frame does not make the
 * window jump by 2 px. Whatever edge the mask does not contain stays exactly where it was (the anchor).
 */
public final class WindowResize {
    public static final int NONE = 0, LEFT = 1, TOP = 2, RIGHT = 4, BOTTOM = 8;

    /** What a resize cursor looks like; each windowing system maps these to its own pointer shapes. */
    public enum Shape { DEFAULT, HORIZONTAL, VERTICAL, DIAGONAL_NW_SE, DIAGONAL_NE_SW }

    /** The default and smallest width of the resize strip along each edge, in screen pixels (config {@code resizeGrabSize}). */
    public static final int DEFAULT_GRAB = 8, MIN_GRAB = 2, MAX_GRAB = 32;

    private WindowResize() {}

    /** A length of {@code pixels} screen pixels in units of {@code pixelsPerUnit} pixels each, rounded up (a strip is never thinner than asked). */
    public static int units(int pixels, int pixelsPerUnit) {
        return (Math.max(0, pixels) + Math.max(1, pixelsPerUnit) - 1) / Math.max(1, pixelsPerUnit);
    }

    /**
     * Which edges of the window {@code (x, y, w, h)} the point is on, 0 for none. The grab area is a frame {@code band} thick
     * all around the window. Corners win over edges: a point in the frame within {@code arm} of the window's corner counts as
     * both edges that meet there, so the diagonal can be grabbed along the frame as well as in the corner square. Opposite
     * edges never both match (on a window narrower than the grab area the nearer one wins).
     */
    public static int edges(double px, double py, int x, int y, int w, int h, int band, int arm) {
        if (w <= 0 || h <= 0 || px < x || px >= x + w || py < y || py >= y + h) return NONE;
        band = Math.max(1, band);
        arm = Math.max(band, arm);
        boolean l = px < x + band, r = px >= x + w - band, t = py < y + band, b = py >= y + h - band;
        boolean sideBand = l || r, endBand = t || b;
        if (endBand) {
            l |= px < x + arm;
            r |= px >= x + w - arm;
        }
        if (sideBand) {
            t |= py < y + arm;
            b |= py >= y + h - arm;
        }
        if (l && r) { if (px - x <= x + w - 1 - px) r = false; else l = false; }
        if (t && b) { if (py - y <= y + h - 1 - py) b = false; else t = false; }
        return (l ? LEFT : 0) | (t ? TOP : 0) | (r ? RIGHT : 0) | (b ? BOTTOM : 0);
    }

    /**
     * The window after the pointer moved by ({@code dx}, {@code dy}) since the resize began from {@code start}.
     * The edges in {@code mask} follow the pointer and every other edge stays put. The size never goes below
     * {@code minW} x {@code minH} on an axis being resized: the moving edge simply stops against the anchored one (it does not
     * cross it, invert the window or push it along). With {@code bounds} (the screen / monitor) the moving edges also stop at
     * the bounds. An axis the mask does not touch is returned exactly as it was, even if it is below the minimum.
     */
    public static Box resize(Box start, int mask, int dx, int dy, int minW, int minH, Box bounds) {
        int left = start.x(), top = start.y(), right = start.right(), bottom = start.bottom();
        boolean horizontal = (mask & (LEFT | RIGHT)) != 0, vertical = (mask & (TOP | BOTTOM)) != 0;
        minW = Math.max(1, minW);
        minH = Math.max(1, minH);
        if ((mask & LEFT) != 0) left += dx;
        if ((mask & RIGHT) != 0) right += dx;
        if ((mask & TOP) != 0) top += dy;
        if ((mask & BOTTOM) != 0) bottom += dy;
        if (bounds != null) {
            if ((mask & LEFT) != 0) left = Math.max(left, bounds.x());
            if ((mask & RIGHT) != 0) right = Math.min(right, bounds.right());
            if ((mask & TOP) != 0) top = Math.max(top, bounds.y());
            if ((mask & BOTTOM) != 0) bottom = Math.min(bottom, bounds.bottom());
        }
        if (horizontal && right - left < minW) {
            if ((mask & LEFT) != 0 && (mask & RIGHT) == 0) left = right - minW;
            else right = left + minW;
        }
        if (vertical && bottom - top < minH) {
            if ((mask & TOP) != 0 && (mask & BOTTOM) == 0) top = bottom - minH;
            else bottom = top + minH;
        }
        return new Box(left, top, right - left, bottom - top);
    }

    /** The cursor shape for an edge set: horizontal for left/right, vertical for top/bottom, diagonals for corners, default for none. */
    public static Shape shape(int mask) {
        boolean h = (mask & (LEFT | RIGHT)) != 0, v = (mask & (TOP | BOTTOM)) != 0;
        if (h && v) {
            boolean sameDiagonal = ((mask & LEFT) != 0) == ((mask & TOP) != 0); // left+top and right+bottom share the \ diagonal
            return sameDiagonal ? Shape.DIAGONAL_NW_SE : Shape.DIAGONAL_NE_SW;
        }
        if (h) return Shape.HORIZONTAL;
        if (v) return Shape.VERTICAL;
        return Shape.DEFAULT;
    }
}
