package com.levviata.integratedntwiki.compat.sdl;

import com.levviata.integratedntwiki.compat.GLFWImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The GLFW vocabulary the shared sources speak (key codes, modifier bits, attributes, the {@code glfw*} calls), answered by SDL 3.
 * Cleanroom 0.7+ ships LWJGL 3 with an SDL 3 window, input and event pump and no GLFW, and the shared (NeoForge 26.2) sources and
 * java-cef's native code cannot be changed from this target, so the names stay and what stands behind them is {@link SdlBackend}:
 * window state, key / button / modifier state, the clipboard and the cursors are SDL queries and calls, not LWJGL 2 ones.
 * <p>
 * Staging rewrites the shared {@code org.lwjgl.glfw.GLFW} imports to this class. It extends {@link com.levviata.integratedntwiki.compat.GLFW}
 * (the LWJGL 2-backed stand-in that Forge 1.7.10 stages unchanged and therefore must stay as it is) for the constants and the key code
 * translation, and hides every static method whose answer SDL knows better. {@code org.lwjgl.glfw.GLFW}, the class java-cef's natives
 * look up by name, extends this one, so those natives reach the SDL-backed methods too.
 * <p>
 * Still LWJGL 2, on purpose: the key code <em>translation</em> ({@code fromLwjgl}, {@code toLwjgl}), because Minecraft 1.12.2's
 * {@code KeyBinding}s and the {@code GuiScreen} keyboard / mouse events are LWJGL 2-coded (Cleanroom feeds them from its SDL pump);
 * and the window size, which is {@code Display}'s (the pixel size the game's own GUI maths uses).
 * <p>
 * Limits: there is one window, so {@link #glfwGetCurrentContext} is a constant opaque token (the SDL window is looked up on every
 * call, so a window that is recreated is never a stale pointer); there is no per-key scancode from the platform, so
 * {@link #glfwGetKeyScancode} answers the LWJGL 2 code (the keyboard scan code on Windows).
 */
public class GLFW extends com.levviata.integratedntwiki.compat.GLFW {
    /** Not final: {@code org.lwjgl.glfw.GLFW} (the class java-cef's native code looks up by name) extends it. */
    protected GLFW() {}

    private static volatile long lastInputNanos = Long.MIN_VALUE / 2;

    /** Called by {@code compat.Screen} for every mouse / keyboard event it receives: the window evidently has the focus. */
    public static void inputSeen() { lastInputNanos = System.nanoTime(); }

    /** Ctrl / Shift / Alt (and Super) as GLFW modifier bits, from SDL's keyboard state now. */
    public static int heldModifiers() {
        return SdlBackend.modifiers();
    }

    public static int glfwGetKey(long window, int key) {
        return SdlBackend.keyDown(key) ? GLFW_PRESS : GLFW_RELEASE;
    }

    public static int glfwGetMouseButton(long window, int button) {
        return SdlBackend.mouseButtonDown(button) ? GLFW_PRESS : GLFW_RELEASE;
    }

    public static int glfwGetWindowAttrib(long window, int attrib) {
        switch (attrib) {
            // SDL's window focus flag can read false while the window is plainly in use (it left Chromium unfocused forever, so the page
            // ignored input): SDL's keyboard focus is asked too, and input that just arrived proves the window has the focus.
            case GLFW_FOCUSED: return SdlBackend.focused() || System.nanoTime() - lastInputNanos < 2_000_000_000L ? GLFW_TRUE : GLFW_FALSE;
            case GLFW_ICONIFIED: return SdlBackend.iconified() ? GLFW_TRUE : GLFW_FALSE;
            case GLFW_HOVERED: return SdlBackend.hovered() ? GLFW_TRUE : GLFW_FALSE;
            default: return GLFW_FALSE;
        }
    }

    /** {@code SDL_RestoreWindow}: un-minimises the window. */
    public static void glfwRestoreWindow(long window) { SdlBackend.restore(); }

    /** Raises the window and asks the window system to focus it. */
    public static void glfwFocusWindow(long window) { SdlBackend.focus(); }

    /** The text on the OS clipboard, or null when there is none. */
    public static String glfwGetClipboardString(long window) {
        String text = SdlBackend.clipboardText();
        return text == null || text.isEmpty() ? null : text;
    }

    public static void glfwSetClipboardString(long window, CharSequence text) {
        SdlBackend.setClipboardText(text.toString());
    }

    // ---- cursors -----------------------------------------------------------------------------------------------

    /** Cursor handle -> the SDL cursor behind it (a system cursor or a custom one). Handle 0 is SDL's default arrow. */
    private static final Map<Long, Object> CURSORS = new ConcurrentHashMap<>();
    private static final AtomicLong NEXT_CURSOR = new AtomicLong(100L);
    private static boolean cursorHidden;

    /** An SDL system cursor for a {@code GLFW_*_CURSOR} shape; 0 (the default arrow) for a shape SDL has no cursor for. */
    public static long glfwCreateStandardCursor(int shape) {
        com.cleanroommc.client.sdl.input.SystemCursor system = SdlBackend.systemCursor(shape);
        if (system == null) return 0L;
        long handle = NEXT_CURSOR.getAndIncrement();
        CURSORS.put(handle, system);
        return handle;
    }

    /** A colour cursor from the image (top-down RGBA; SDL copies the pixels). 0 when SDL refuses it. */
    public static long glfwCreateCursor(GLFWImage image, int xhot, int yhot) {
        try {
            long handle = NEXT_CURSOR.getAndIncrement();
            CURSORS.put(handle, SdlBackend.createCursor(image.width(), image.height(), image.pixels(), xhot, yhot));
            return handle;
        } catch (RuntimeException refused) {
            com.levviata.integratedntwiki.WikiLog.debug("SDL could not create the cursor: {}", refused.toString());
            return 0L;
        }
    }

    public static void glfwSetCursor(long window, long cursor) {
        SdlBackend.setCursor(cursor == 0L ? null : CURSORS.get(cursor));
    }

    public static void glfwSetInputMode(long window, int mode, int value) {
        // GLFW_CURSOR_HIDDEN: SDL_HideCursor; GLFW_CURSOR_NORMAL: SDL_ShowCursor
        if (mode != GLFW_CURSOR) return;
        if (value == GLFW_CURSOR_HIDDEN && !cursorHidden) {
            SdlBackend.setCursorVisible(false);
            cursorHidden = true;
        } else if (value == GLFW_CURSOR_NORMAL && cursorHidden) {
            SdlBackend.setCursorVisible(true);
            cursorHidden = false;
        }
    }
}
