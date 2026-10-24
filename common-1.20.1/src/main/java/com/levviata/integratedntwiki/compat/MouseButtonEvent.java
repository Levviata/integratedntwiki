package com.levviata.integratedntwiki.compat;

import org.lwjgl.glfw.GLFW;

/** 1.20.1 stand-in for 26.x {@code net.minecraft.client.input.MouseButtonEvent}: GUI-space position and GLFW button. */
public record MouseButtonEvent(double x, double y, int button, int modifiers) {
    /** Ctrl / Shift / Alt as GLFW modifier bits, read from the keyboard now (1.20.1 mouse callbacks carry no modifiers). */
    public static int heldModifiers() {
        long window = GLFW.glfwGetCurrentContext();
        int mods = 0;
        if (down(window, GLFW.GLFW_KEY_LEFT_SHIFT) || down(window, GLFW.GLFW_KEY_RIGHT_SHIFT)) mods |= GLFW.GLFW_MOD_SHIFT;
        if (down(window, GLFW.GLFW_KEY_LEFT_CONTROL) || down(window, GLFW.GLFW_KEY_RIGHT_CONTROL)) mods |= GLFW.GLFW_MOD_CONTROL;
        if (down(window, GLFW.GLFW_KEY_LEFT_ALT) || down(window, GLFW.GLFW_KEY_RIGHT_ALT)) mods |= GLFW.GLFW_MOD_ALT;
        return mods;
    }

    private static boolean down(long window, int key) {
        return GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS;
    }
}
