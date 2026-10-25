package org.lwjgl.glfw;

/**
 * Cleanroom 1.12.2 / Forge 1.7.10 have no GLFW, but java-cef's native mouse and key code looks the class {@code org.lwjgl.glfw.GLFW}
 * up by name (log: {@code ClassNotFoundException: org.lwjgl.glfw.GLFW} from {@code CefBrowser_N.N_SendMouseEvent}, which left the
 * browser page without any mouse input). This class only has to exist and carry the constants and methods: it inherits all of them
 * from the SDL 3-backed class the shared sources use ({@link com.levviata.integratedntwiki.compat.sdl.GLFW}); JNI member lookups search superclasses.
 */
public final class GLFW extends com.levviata.integratedntwiki.compat.sdl.GLFW {
    private GLFW() {}
}
