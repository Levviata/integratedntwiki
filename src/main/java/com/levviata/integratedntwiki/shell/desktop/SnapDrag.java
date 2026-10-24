package com.levviata.integratedntwiki.shell.desktop;

/**
 * One drag of a shell by its title strip, on either surface. The window follows the pointer freely the whole time; the
 * snap zone under the pointer is reported as a <i>preview</i> rectangle and only becomes the window's rectangle on
 * {@link #end}. Pure: it is fed pointer positions and the area under the pointer, and returns rectangles.
 */
public final class SnapDrag {
    /** What to show for one pointer position: the free window, and the preview (null when no zone is active). */
    public record Frame(Box window, SnapZone zone, Box preview) {}

    /** What a finished drag leaves behind. */
    public record Result(Box window, SnapZone zone) {}

    private boolean active;
    private Box start, window;
    private int grabX, grabY;
    private SnapZone zone = SnapZone.NONE;
    private Box preview;
    private final SnapIntent intent = new SnapIntent();

    public boolean active() { return active; }
    public SnapZone zone() { return zone; }
    public Box preview() { return preview; }
    public Box window() { return window; }

    /**
     * @param start    the window's rectangle when the drag began
     * @param restore  when the window is snapped (or maximized): its earlier free size, which it returns to under the pointer
     *                 (the pointer keeps its proportional place along the title strip); null to keep the current size
     */
    public void begin(Box start, int pointerX, int pointerY, Box restore) {
        this.start = start;
        Box from = start;
        if (restore != null && !restore.isEmpty()) {
            double along = start.w() == 0 ? 0.5 : (pointerX - start.x()) / (double) start.w();
            from = new Box(0, 0, restore.w(), restore.h());
            grabX = (int) Math.round(from.w() * Math.max(0, Math.min(1, along)));
            grabY = Math.min(pointerY - start.y(), Math.max(0, from.h() - 1));
        } else {
            grabX = pointerX - start.x();
            grabY = pointerY - start.y();
        }
        window = new Box(pointerX - grabX, pointerY - grabY, from.w(), from.h());
        zone = SnapZone.NONE;
        preview = null;
        intent.reset();
        active = true;
    }

    /** A tear-off: the drag starts with the window already at {@code at}, the pointer holding it at (grabX, grabY). */
    public void beginAt(Box at, int grabX, int grabY) {
        start = at;
        window = at;
        this.grabX = grabX;
        this.grabY = grabY;
        zone = SnapZone.NONE;
        preview = null;
        intent.reset();
        active = true;
    }

    /** @param area the region the zones are measured against, for the pointer's current position */
    public Frame update(int pointerX, int pointerY, Box area, SnapSettings settings) {
        if (!active) return new Frame(window, SnapZone.NONE, null);
        window = new Box(pointerX - grabX, pointerY - grabY, window.w(), window.h());
        zone = SnapEngine.detect(area, pointerX, pointerY, zone, settings);
        preview = zone.snapped() ? SnapEngine.target(area, zone, settings) : null;
        return new Frame(window, zone, settings.preview() ? preview : null);
    }

    /**
     * Like {@link #update(int, int, Box, SnapSettings)}, but the preview only appears after the activation delay of
     * {@link SnapIntent} (short when the move looks deliberate, long when it does not). Use this for real pointer input.
     * @param now milliseconds on any steady clock
     */
    public Frame update(int pointerX, int pointerY, Box area, SnapSettings settings, long now) {
        if (!active) return new Frame(window, SnapZone.NONE, null);
        window = new Box(pointerX - grabX, pointerY - grabY, window.w(), window.h());
        return timed(area, settings, intent.update(area, pointerX, pointerY, now, settings));
    }

    /** Time passed with the pointer held still (it may be waiting at an edge); call while {@link #waiting} is true. */
    public Frame tick(Box area, SnapSettings settings, long now) {
        if (!active) return new Frame(window, SnapZone.NONE, null);
        return timed(area, settings, intent.tick(area, now, settings));
    }

    /** A zone is waiting for its activation delay: the caller should keep calling {@link #tick}. */
    public boolean waiting() { return active && intent.pending(); }

    private Frame timed(Box area, SnapSettings settings, SnapZone shown) {
        zone = shown;
        preview = zone.snapped() ? SnapEngine.target(area, zone, settings) : null;
        return new Frame(window, zone, settings.preview() ? preview : null);
    }

    /** The button was released: a previewed zone wins, otherwise the free window stays where the pointer put it. */
    public Result end() {
        if (!active) return new Result(window, SnapZone.NONE);
        active = false;
        Result result = new Result(zone.snapped() && preview != null ? preview : window, zone);
        zone = SnapZone.NONE;
        preview = null;
        intent.reset();
        return result;
    }

    /** Esc / focus lost: the window goes back to where the drag began. */
    public Box cancel() {
        active = false;
        zone = SnapZone.NONE;
        preview = null;
        intent.reset();
        return start;
    }
}
