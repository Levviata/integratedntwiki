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

    public static boolean available() {
        return !GraphicsEnvironment.isHeadless();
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
        } catch (RuntimeException e) { // a display going away mid-query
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
