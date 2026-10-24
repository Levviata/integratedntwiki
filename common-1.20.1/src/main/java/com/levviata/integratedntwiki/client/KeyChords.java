package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.compat.KeyEvent;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Key-state helpers shared by the Forge and Fabric 1.20.1 {@code WikiKeys} (the two differ only in how a modifier is known). */
final class KeyChords {
    private KeyChords() {}

    /** Whether a raw key press is this mapping's key with all bits of {@code modifierMask} held. */
    static boolean chord(KeyMapping mapping, int modifierMask, KeyEvent event) {
        return !mapping.isUnbound() && mapping.matches(event.key(), event.scancode())
                && (event.modifiers() & modifierMask) == modifierMask;
    }

    static boolean ctrlDown() { return down(GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL); }

    static boolean altDown() { return down(GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT); }

    private static boolean down(int left, int right) {
        long window = GLFW.glfwGetCurrentContext();
        return GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
    }
}
