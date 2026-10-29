package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;

import java.lang.reflect.Method;

/**
 * Lets the desktop browser window stay above a fullscreen Minecraft (Windows): the Forge 1.7.10 version of the shared class.
 *
 * <p>Forge 1.7.10 normally runs on LWJGL 2, which has no GLFW window and, on Java 8, no way to call {@code SetWindowPos} (no
 * {@code java.lang.foreign}, no JNA): there this does nothing and the log says why once. With <b>lwjgl3ify</b> (the usual way to run
 * 1.7.10 on Java 17+, e.g. GTNH) the game window is a real GLFW window, and then this does what the NeoForge 26.2 class does: turns off
 * GLFW's auto-iconify while the desktop window is up and takes a fullscreen game window out of the topmost band ({@link Win32ZOrder}, which
 * needs Java 22+, or 21 if its preview foreign-function API can be reached by reflection). GLFW is reached by reflection because the mod jar
 * ships a constants-only {@code org.lwjgl.glfw.GLFW} for java-cef that may be the class found by that name (then the methods are missing
 * and this reports it). Render thread only; every failure is logged once and leaves the game as it was. Unverified in game.
 */
final class GameWindowLayering {
    private GameWindowLayering() {}

    private static final int GLFW_AUTO_ICONIFY = 0x20006;

    private static boolean demoted;     // the game window was taken out of the topmost band by us
    private static boolean iconifyOff;  // GLFW auto-iconify was turned off by us
    private static boolean failed;
    private static Method currentContext, windowMonitor, setAttrib, win32Window;

    /** Call once per frame/tick with whether the desktop window is up and set to stay on top. */
    static void update(boolean wantOnTop) {
        if (failed) return;
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) {
            failed = true; // nothing to do off Windows, ever
            return;
        }
        try {
            if (currentContext == null) {
                Class<?> glfw = realGlfw();
                currentContext = glfw.getMethod("glfwGetCurrentContext");
                windowMonitor = glfw.getMethod("glfwGetWindowMonitor", long.class);
                setAttrib = glfw.getMethod("glfwSetWindowAttrib", long.class, int.class, int.class);
                win32Window = Class.forName("org.lwjgl.glfw.GLFWNativeWin32", true, glfw.getClassLoader()).getMethod("glfwGetWin32Window", long.class);
            }
            if (!Win32ZOrder.supported()) {
                fail("no foreign-function API (needs Java 22+, or 21): " + Win32ZOrder.reason());
                return;
            }
            long handle = (long) currentContext.invoke(null);
            if (handle == 0L) return;
            boolean fullscreen = (long) windowMonitor.invoke(null, handle) != 0L;
            if (wantOnTop && !iconifyOff) {
                setAttrib.invoke(null, handle, GLFW_AUTO_ICONIFY, 0);
                iconifyOff = true;
            }
            if (wantOnTop && fullscreen) {
                long hwnd = (long) win32Window.invoke(null, handle);
                if (hwnd != 0L && Win32ZOrder.topmost(hwnd) && Win32ZOrder.setTopmost(hwnd, false) && !demoted) {
                    demoted = true;
                    WikiLog.info("Game window taken out of the topmost band so the desktop browser can stay above the fullscreen game");
                }
            } else if (demoted) {
                long hwnd = (long) win32Window.invoke(null, handle);
                if (fullscreen && hwnd != 0L && !Win32ZOrder.topmost(hwnd)) Win32ZOrder.setTopmost(hwnd, true); // back as GLFW had it
                demoted = false;
            }
            if (!wantOnTop && iconifyOff) {
                setAttrib.invoke(null, handle, GLFW_AUTO_ICONIFY, 1);
                iconifyOff = false;
            }
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            fail("this runtime has no GLFW window (plain LWJGL 2); it needs lwjgl3ify: " + e.toString());
        } catch (Throwable t) {
            fail(t.toString());
        }
    }

    /**
     * The GLFW class that has methods: the mod jar's constants-only stub is found first by name from the mod's own loader, so the other
     * loaders (system/application, context, parents) are asked first. lwjgl3ify's relaunched JVM has LWJGL 3 on the application class path.
     */
    private static Class<?> realGlfw() throws ClassNotFoundException {
        java.util.List<ClassLoader> loaders = new java.util.ArrayList<>();
        loaders.add(ClassLoader.getSystemClassLoader());
        loaders.add(Thread.currentThread().getContextClassLoader());
        for (ClassLoader l = GameWindowLayering.class.getClassLoader(); l != null; l = l.getParent()) loaders.add(l);
        for (String type : new String[]{"org.lwjgl.opengl.Display", "org.lwjgl.glfw.GLFWNativeWin32", "net.minecraft.client.Minecraft"}) {
            try { // the loader that holds the game's own LWJGL 3 (lwjgl3ify), found through a class the game certainly uses
                for (ClassLoader l = Class.forName(type, false, GameWindowLayering.class.getClassLoader()).getClassLoader(); l != null; l = l.getParent()) loaders.add(l);
            } catch (ClassNotFoundException | LinkageError ignored) { /* not on this runtime */ }
        }
        ClassNotFoundException last = null;
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            try {
                Class<?> c = Class.forName("org.lwjgl.glfw.GLFW", false, loader);
                c.getMethod("glfwGetCurrentContext");
                return c;
            } catch (ClassNotFoundException e) {
                last = e;
            } catch (NoSuchMethodException | LinkageError ignored) {
                // the stub, or an unusable copy: try the next loader
            }
        }
        throw last != null ? last : new ClassNotFoundException("org.lwjgl.glfw.GLFW with methods");
    }

    private static void fail(String why) {
        failed = true;
        WikiLog.info("Keeping the desktop browser above a fullscreen game is unavailable: {}", why);
    }
}
