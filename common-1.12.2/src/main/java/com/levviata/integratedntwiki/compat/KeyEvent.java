package com.levviata.integratedntwiki.compat;

/** Stand-in for 26.x {@code KeyEvent}: GLFW key, scancode and GLFW modifier bits (translated from LWJGL 2 by {@link GLFW}). */
public record KeyEvent(int key, int scancode, int modifiers) {
}
