package com.levviata.integratedntwiki.compat;

import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryStack;

/** Cleanroom 1.12.2 stand-in for {@code GLFWImage}: width, height and top-down RGBA pixels (see {@link GLFW#glfwCreateCursor}). */
public final class GLFWImage {
    private int width, height;
    private ByteBuffer pixels;

    private GLFWImage() {}

    public static GLFWImage malloc(MemoryStack stack) { return new GLFWImage(); }

    public GLFWImage set(int width, int height, ByteBuffer pixels) {
        this.width = width;
        this.height = height;
        this.pixels = pixels;
        return this;
    }

    public int width() { return width; }
    public int height() { return height; }
    public ByteBuffer pixels() { return pixels; }
}
