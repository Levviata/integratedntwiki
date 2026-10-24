package com.levviata.integratedntwiki.shell.desktop;

import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.PointerInfo;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the monitors and the pointer from AWT. Everything is in AWT user space (what the desktop window uses), and the work
 * area excludes the taskbar and other docked OS UI ({@link Toolkit#getScreenInsets}). Nothing is cached: monitors come and
 * go, so it is read when a drag begins or the window opens, never assumed (no 1920x1080 anywhere).
 */
public final class AwtMonitors {
    private AwtMonitors() {}

    /**
     * Whether AWT windows can be created. Minecraft's launcher/JVM may start with {@code java.awt.headless=true}; AWT reads that
     * once, the first time any AWT class asks, so {@link #allowDesktop()} must run before that (the mod constructor does).
     */
    public static boolean available() {
        try {
            return !GraphicsEnvironment.isHeadless();
        } catch (LinkageError e) { // no java.awt in this runtime (a trimmed JRE)
            lastProblem = e.toString();
            return false;
        }
    }

    private static volatile String lastProblem = "";

    /** Why the last monitor / AWT query failed (empty if none): shown when the desktop window cannot open. */
    public static String lastProblem() { return lastProblem; }

    /**
     * Makes the JVM non-headless unless the user set the property themselves (a headless JVM can never show the pop-out window,
     * which left its menu entry permanently disabled). Not on macOS, where AWT and GLFW both want the first thread. Harmless on
     * a machine with no display: {@link #available()} then still reports false and the menu entry stays disabled for that reason.
     */
    public static void allowDesktop() {
        if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac")) return;
        String set = System.getProperty("java.awt.headless");
        // The game or loader sets it to "true" at start-up even when the launcher passes -Djava.awt.headless=false, so only an
        // explicit "false" is left alone; anything else (unset or "true") becomes "false".
        if (!"false".equalsIgnoreCase(set)) System.setProperty("java.awt.headless", "false");
        available(); // AWT reads the property once and keeps the answer: asking now, with the right value, pins it for the whole run
    }

    /** For messages: the property and what AWT actually decided (they differ when AWT already cached an older value). */
    public static String describe() {
        String awt;
        try { awt = String.valueOf(GraphicsEnvironment.isHeadless()); } catch (LinkageError e) { awt = e.toString(); }
        return "java.awt.headless=" + System.getProperty("java.awt.headless") + ", GraphicsEnvironment.isHeadless()=" + awt;
    }

    /** All monitors; empty when there is no desktop session. */
    public static List<Monitor> read() {
        List<Monitor> out = new ArrayList<>();
        if (!available()) return out;
        try {
            for (GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
                GraphicsConfiguration gc = device.getDefaultConfiguration();
                Rectangle b = gc.getBounds();
                Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
                Box bounds = new Box(b.x, b.y, b.width, b.height);
                Box work = new Box(b.x + in.left, b.y + in.top, b.width - in.left - in.right, b.height - in.top - in.bottom);
                out.add(new Monitor(bounds, work.isEmpty() ? bounds : work, gc.getDefaultTransform().getScaleX()));
            }
        } catch (RuntimeException | LinkageError e) { // a display going away mid-query, or no usable AWT
            lastProblem = e.toString();
            out.clear();
        }
        return out;
    }

    /** The pointer's position on the desktop, or null when it cannot be read. */
    public static Point pointer() {
        if (!available()) return null;
        try {
            PointerInfo info = MouseInfo.getPointerInfo();
            return info == null ? null : info.getLocation();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
