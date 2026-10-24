package com.levviata.integratedntwiki.compat;

/** 1.20.1 stand-in for 26.x {@code net.minecraft.client.input.KeyEvent}: GLFW key, scancode and modifier bits. */
public record KeyEvent(int key, int scancode, int modifiers) {
}
