package com.levviata.integratedntwiki.compat;

/** Stand-in for 26.x {@code MouseButtonEvent}: GUI-space position, GLFW-numbered button and GLFW modifier bits. */
public record MouseButtonEvent(double x, double y, int button, int modifiers) {
    /** Ctrl / Shift / Alt as GLFW modifier bits, read from the keyboard now (LWJGL 2 mouse events carry none). */
    public static int heldModifiers() {
        return GLFW.heldModifiers();
    }
}
