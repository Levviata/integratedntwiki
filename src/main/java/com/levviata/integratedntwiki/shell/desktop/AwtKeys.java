package com.levviata.integratedntwiki.shell.desktop;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

/**
 * Translates AWT keyboard input (the desktop window) into the GLFW codes the browser layer, {@code Shortcuts} and
 * {@code PageKeys} already speak, so the desktop window shares one set of key rules with the Minecraft-drawn shell. Pure.
 */
public final class AwtKeys {
    public static final int GLFW_MOD_SHIFT = 1, GLFW_MOD_CONTROL = 2, GLFW_MOD_ALT = 4;
    public static final int GLFW_ENTER = 257, GLFW_KP_ENTER = 335, GLFW_ESCAPE = 256;

    private AwtKeys() {}

    /** The GLFW key code for an AWT key code, or -1 when there is none (the key is then not forwarded). */
    public static int toGlfw(int awt, int location) {
        if (awt >= KeyEvent.VK_A && awt <= KeyEvent.VK_Z) return awt;
        if (awt >= KeyEvent.VK_0 && awt <= KeyEvent.VK_9) return awt;
        if (awt >= KeyEvent.VK_F1 && awt <= KeyEvent.VK_F12) return 290 + (awt - KeyEvent.VK_F1);
        if (awt >= KeyEvent.VK_NUMPAD0 && awt <= KeyEvent.VK_NUMPAD9) return 320 + (awt - KeyEvent.VK_NUMPAD0);
        return switch (awt) {
            case KeyEvent.VK_SPACE -> 32;
            case KeyEvent.VK_ENTER -> location == KeyEvent.KEY_LOCATION_NUMPAD ? GLFW_KP_ENTER : GLFW_ENTER;
            case KeyEvent.VK_ESCAPE -> GLFW_ESCAPE;
            case KeyEvent.VK_TAB -> 258;
            case KeyEvent.VK_BACK_SPACE -> 259;
            case KeyEvent.VK_INSERT -> 260;
            case KeyEvent.VK_DELETE -> 261;
            case KeyEvent.VK_RIGHT -> 262;
            case KeyEvent.VK_LEFT -> 263;
            case KeyEvent.VK_DOWN -> 264;
            case KeyEvent.VK_UP -> 265;
            case KeyEvent.VK_PAGE_UP -> 266;
            case KeyEvent.VK_PAGE_DOWN -> 267;
            case KeyEvent.VK_HOME -> 268;
            case KeyEvent.VK_END -> 269;
            case KeyEvent.VK_CAPS_LOCK -> 280;
            case KeyEvent.VK_MINUS -> 45;
            case KeyEvent.VK_EQUALS -> 61;
            case KeyEvent.VK_COMMA -> 44;
            case KeyEvent.VK_PERIOD -> 46;
            case KeyEvent.VK_SLASH -> 47;
            case KeyEvent.VK_SEMICOLON -> 59;
            case KeyEvent.VK_BACK_SLASH -> 92;
            case KeyEvent.VK_OPEN_BRACKET -> 91;
            case KeyEvent.VK_CLOSE_BRACKET -> 93;
            case KeyEvent.VK_QUOTE -> 39;
            case KeyEvent.VK_BACK_QUOTE -> 96;
            case KeyEvent.VK_DECIMAL -> 330;
            case KeyEvent.VK_DIVIDE -> 331;
            case KeyEvent.VK_MULTIPLY -> 332;
            case KeyEvent.VK_SUBTRACT -> 333;
            case KeyEvent.VK_ADD -> 334;
            case KeyEvent.VK_SHIFT -> location == KeyEvent.KEY_LOCATION_RIGHT ? 344 : 340;
            case KeyEvent.VK_CONTROL -> location == KeyEvent.KEY_LOCATION_RIGHT ? 345 : 341;
            case KeyEvent.VK_ALT -> location == KeyEvent.KEY_LOCATION_RIGHT ? 346 : 342;
            default -> -1;
        };
    }

    /** AWT extended modifiers ({@code getModifiersEx()}) as GLFW modifier bits. */
    public static int glfwMods(int modifiersEx) {
        int m = 0;
        if ((modifiersEx & InputEvent.SHIFT_DOWN_MASK) != 0) m |= GLFW_MOD_SHIFT;
        if ((modifiersEx & InputEvent.CTRL_DOWN_MASK) != 0) m |= GLFW_MOD_CONTROL;
        if ((modifiersEx & InputEvent.ALT_DOWN_MASK) != 0) m |= GLFW_MOD_ALT;
        return m;
    }

    /** AWT mouse button (1 left, 2 middle, 3 right) as the GLFW number the browser layer uses (0 left, 1 right, 2 middle); -1 for others. */
    public static int mouseButton(int awtButton) {
        return switch (awtButton) {
            case 1 -> 0;
            case 3 -> 1;
            case 2 -> 2;
            default -> -1;
        };
    }
}
