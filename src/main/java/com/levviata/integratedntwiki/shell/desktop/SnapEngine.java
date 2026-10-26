package com.levviata.integratedntwiki.shell.desktop;

/**
 * Decides which snap zone a pointer is in and what rectangle that zone gives the shell. Pure and stateless apart from the
 * {@code current} zone the caller passes back in (that is what gives the preview its hysteresis).
 * <p>
 * Zones are activated by the <i>pointer</i> (like a desktop's own window snapping), not by the window's edge: the window
 * keeps following the pointer freely, so approaching an edge never moves it. The snapped rectangle is only applied on release.
 */
public final class SnapEngine {
    private SnapEngine() {}

    /**
     * @param area    the region the zones are measured against: a monitor's work area, or the Minecraft window's GUI area
     * @param current the zone the preview is currently showing (NONE for none)
     */
    public static SnapZone detect(Box area, int px, int py, SnapZone current, SnapSettings s) {
        if (!s.enabled() || area.isEmpty()) return SnapZone.NONE;
        int activation = s.activation();
        double exit = activation * s.exitFactor();
        SnapZone best = SnapZone.NONE;
        int bestDistance = Integer.MAX_VALUE;
        for (SnapZone zone : SnapZone.values()) { // declaration order = priority on ties
            if (zone == SnapZone.NONE) continue;
            int d = distance(area, zone, px, py);
            if (d <= activation && d < bestDistance) {
                best = zone;
                bestDistance = d;
            }
        }
        if (current != null && current != SnapZone.NONE) {
            int dc = distance(area, current, px, py);
            if (dc <= exit && (best == SnapZone.NONE || best == current || bestDistance >= dc)) return current;
        }
        return best;
    }

    /** Pointer distance to the edge a zone belongs to (negative: past that edge). */
    public static int distance(Box area, SnapZone zone, int px, int py) {
        return switch (zone) {
            case LEFT -> px - area.x();
            case TOP -> py - area.y();
            case RIGHT -> area.right() - 1 - px;
            case BOTTOM -> area.bottom() - 1 - py;
            case NONE -> Integer.MAX_VALUE;
        };
    }

    /**
     * The rectangle a shell takes when snapped to {@code zone} of {@code area}; the whole area for NONE. TOP is a
     * <i>maximize</i> (as on a desktop): it covers the whole area, so its preview shows what releasing will do.
     */
    public static Box target(Box area, SnapZone zone, SnapSettings s) {
        int w = Math.max(1, (int) Math.round(area.w() * s.fraction()));
        int h = Math.max(1, (int) Math.round(area.h() * s.fraction()));
        return switch (zone) {
            case LEFT -> new Box(area.x(), area.y(), w, area.h());
            case RIGHT -> new Box(area.right() - w, area.y(), w, area.h());
            case TOP -> area;
            case BOTTOM -> new Box(area.x(), area.bottom() - h, area.w(), h);
            case NONE -> area;
        };
    }
}
