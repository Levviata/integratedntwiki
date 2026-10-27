package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * Lets the desktop browser window stay above a fullscreen Minecraft (Windows).
 *
 * <p>Why it was hidden: GLFW makes a fullscreen window "topmost" and closes (iconifies) it when it loses focus. The desktop window is
 * topmost too, but clicking the game raises the game above it, and focusing the desktop window made GLFW minimize the game.
 *
 * <p>While the desktop window is shown (and "always on top" is on), this turns off GLFW's auto-iconify for the game window and, when the game
 * is fullscreen, takes the game out of the topmost band ({@code SetWindowPos(HWND_NOTOPMOST)}), so the topmost desktop window stays above it
 * even after the game is clicked. It undoes both when the desktop window goes away or the game leaves fullscreen. Render thread only;
 * every failure is logged once and leaves the game as it was.
 */
final class GameWindowLayering {
    private GameWindowLayering() {}

    private static boolean active;       // the desktop window is up and wants to be on top
    private static boolean demoted;      // the game window was taken out of the topmost band by us
    private static boolean iconifyOff;   // GLFW auto-iconify was turned off by us
    private static boolean failed;
    private static MethodHandle setWindowPos;

    private static final long HWND_TOPMOST = -1L, HWND_NOTOPMOST = -2L;
    private static final int SWP_NOSIZE = 0x1, SWP_NOMOVE = 0x2, SWP_NOACTIVATE = 0x10;

    /** Call once per frame/tick with whether the desktop window is up and set to stay on top. */
    static void update(boolean wantOnTop) {
        if (failed || !isWindows()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getWindow() == null) return;
            long handle = mc.getWindow().handle();
            if (handle == 0L) return;
            boolean fullscreen = mc.getWindow().isFullscreen();
            if (wantOnTop && !iconifyOff) {
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_FALSE);
                iconifyOff = true;
            }
            if (wantOnTop && fullscreen && !demoted) {
                if (place(handle, HWND_NOTOPMOST)) {
                    demoted = true;
                    WikiLog.info("Game window taken out of the topmost band so the desktop browser can stay above the fullscreen game");
                }
            } else if (demoted && (!wantOnTop || !fullscreen)) {
                if (fullscreen) place(handle, HWND_TOPMOST); // back as GLFW had it; a windowed game was never topmost
                demoted = false;
            }
            if (!wantOnTop && iconifyOff) {
                GLFW.glfwSetWindowAttrib(handle, GLFW.GLFW_AUTO_ICONIFY, GLFW.GLFW_TRUE);
                iconifyOff = false;
            }
            active = wantOnTop;
        } catch (Throwable t) { // missing native access, a changed API: leave the game alone
            failed = true;
            WikiLog.warn("Keeping the desktop browser above a fullscreen game is unavailable: {}", t.toString());
        }
    }

    private static boolean place(long glfwHandle, long insertAfter) throws Throwable {
        long hwnd = org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(glfwHandle);
        if (hwnd == 0L) return false;
        if (setWindowPos == null) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
            setWindowPos = linker.downcallHandle(user32.find("SetWindowPos").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
        }
        int ok = (int) setWindowPos.invoke(MemorySegment.ofAddress(hwnd), MemorySegment.ofAddress(insertAfter), 0, 0, 0, 0,
                SWP_NOSIZE | SWP_NOMOVE | SWP_NOACTIVATE);
        return ok != 0;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
    }
}
