package com.levviata.integratedntwiki.shell.desktop;

/**
 * Converts a rectangle in shell units (what {@code ShellLayout} speaks, and what the shell paints after {@code g.scale(unit, unit)})
 * into component pixels, which is what {@code JComponent.repaint(x, y, w, h)} expects. Passing unit-space numbers straight to
 * {@code repaint} dirties only the top-left 1/unit of the area, so with a larger shell size most of the page never refreshed. Pure.
 */
public final class RepaintRegion {
    private RepaintRegion() {}

    /** The pixel rectangle covering the unit rectangle, one unit of slack on each side for the image's scaling, clipped to the component. */
    public static Box pixels(int ux, int uy, int uw, int uh, int unit, int compW, int compH) {
        int u = Math.max(1, unit);
        long x0 = Math.max(0L, ((long) ux - 1) * u);
        long y0 = Math.max(0L, ((long) uy - 1) * u);
        long x1 = Math.min((long) Math.max(0, compW), ((long) ux + uw + 1) * u);
        long y1 = Math.min((long) Math.max(0, compH), ((long) uy + uh + 1) * u);
        if (x1 <= x0 || y1 <= y0) return new Box(0, 0, 0, 0);
        return new Box((int) x0, (int) y0, (int) (x1 - x0), (int) (y1 - y0));
    }
}
