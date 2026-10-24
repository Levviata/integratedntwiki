package com.levviata.integratedntwiki.shell.desktop;

import java.util.List;

/**
 * Coordinate and placement maths for the desktop shell. Pure: monitors come in as {@link Monitor}s, nothing is read from the OS here.
 * <p>
 * Four spaces are in play and are never mixed implicitly:
 * <ul>
 *   <li><b>shell units</b>: the Minecraft-drawn shell's own unit ({@code unit} physical pixels each, see ShellScale);</li>
 *   <li><b>GUI units</b>: Minecraft's scaled screen coordinates (what screens receive);</li>
 *   <li><b>physical pixels</b>: what GLFW and the GPU use;</li>
 *   <li><b>desktop space</b>: AWT user space, the space of {@link Monitor} and of the desktop window; physical = desktop * monitor scale.</li>
 * </ul>
 */
public final class Desktop {
    private Desktop() {}

    /** The monitor containing the point, else the nearest one. {@code monitors} must not be empty. */
    public static Monitor monitorAt(List<Monitor> monitors, int px, int py) {
        Monitor best = monitors.get(0);
        long bestD = Long.MAX_VALUE;
        for (Monitor m : monitors) {
            long d = m.bounds().distanceSq(px, py);
            if (d < bestD) {
                best = m;
                bestD = d;
            }
        }
        return best;
    }

    /** The monitor a window mostly lies on (largest overlap), else the one nearest its centre. */
    public static Monitor monitorFor(List<Monitor> monitors, Box window) {
        Monitor best = null;
        long bestOverlap = 0;
        for (Monitor m : monitors) {
            long o = m.bounds().overlap(window);
            if (o > bestOverlap) {
                best = m;
                bestOverlap = o;
            }
        }
        return best != null ? best : monitorAt(monitors, window.centerX(), window.centerY());
    }

    /** The natural desktop position: a window of (at most) the given size centred in a work area. */
    public static Box centered(Box work, int w, int h, int minW, int minH) {
        int cw = Math.min(work.w(), Math.max(minW, w)), ch = Math.min(work.h(), Math.max(minH, h));
        return new Box(work.x() + (work.w() - cw) / 2, work.y() + (work.h() - ch) / 2, cw, ch);
    }

    /**
     * Keeps a remembered window grabbable after the desktop changed (monitor unplugged, resolution changed): when its tab
     * strip is not reachable on any monitor, it is moved into the nearest work area; otherwise it is left exactly where it is.
     */
    public static Box ensureReachable(Box window, List<Monitor> monitors, int stripHeight, int minVisibleWidth) {
        Box strip = new Box(window.x(), window.y(), window.w(), Math.max(1, stripHeight));
        for (Monitor m : monitors) {
            Box b = m.bounds();
            long w = Math.min(strip.right(), b.right()) - Math.max(strip.x(), b.x());
            long h = Math.min(strip.bottom(), b.bottom()) - Math.max(strip.y(), b.y());
            if (w >= Math.min(minVisibleWidth, window.w()) && h >= 1) return window;
        }
        Monitor m = monitorFor(monitors, window);
        Box work = m.work();
        return window.withSize(Math.min(window.w(), work.w()), Math.min(window.h(), work.h())).moveInside(work);
    }

    /** Shell-unit length to desktop-space length: {@code units * unit} physical pixels, divided by the monitor scale. */
    public static int shellToDesktop(int shellUnits, int unit, double scale) {
        return (int) Math.round(shellUnits * (double) unit / (scale > 0 ? scale : 1.0));
    }

    /** Desktop-space length to physical pixels (what the page is rendered at). */
    public static int toPhysical(int desktopLength, double scale) {
        return (int) Math.round(desktopLength * (scale > 0 ? scale : 1.0));
    }

    /** Desktop-space length to shell units (inverse of {@link #shellToDesktop}). */
    public static int desktopToShell(int desktopLength, int unit, double scale) {
        return (int) Math.round(desktopLength * (scale > 0 ? scale : 1.0) / Math.max(1, unit));
    }

    /**
     * The window a Minecraft shell becomes when the pointer pulls it out of the Minecraft window: the same physical size,
     * placed so the pointer keeps its grab point (grab offsets are in shell units, measured from the window's top left).
     */
    public static Box tearOff(int pointerX, int pointerY, int grabShellX, int grabShellY, int shellW, int shellH, int unit, double scale) {
        int w = shellToDesktop(shellW, unit, scale), h = shellToDesktop(shellH, unit, scale);
        return new Box(pointerX - shellToDesktop(grabShellX, unit, scale), pointerY - shellToDesktop(grabShellY, unit, scale), w, h);
    }
}
