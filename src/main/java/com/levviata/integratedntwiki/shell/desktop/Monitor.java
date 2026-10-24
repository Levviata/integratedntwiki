package com.levviata.integratedntwiki.shell.desktop;

/**
 * One display. {@code bounds} is the whole display and {@code work} the part not taken by the taskbar or other docked OS UI;
 * both are in the same coordinate space the desktop window lives in (AWT user space). {@code scale} is physical pixels per
 * unit of that space (1.0, 1.25, 1.5, 2.0 ...). Pure.
 */
public record Monitor(Box bounds, Box work, double scale) {
    public Monitor {
        if (!(scale > 0)) scale = 1.0;
    }
}
