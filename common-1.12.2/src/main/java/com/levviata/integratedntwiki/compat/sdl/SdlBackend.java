package com.levviata.integratedntwiki.compat.sdl;

import com.cleanroommc.client.sdl.SDL;
import com.cleanroommc.client.sdl.Window;
import com.cleanroommc.client.sdl.events.MouseEvent;
import com.cleanroommc.client.sdl.input.Cursor;
import com.cleanroommc.client.sdl.input.KeyModifier;
import com.cleanroommc.client.sdl.input.MouseButton;
import com.cleanroommc.client.sdl.input.Scancode;
import com.cleanroommc.client.sdl.input.SystemCursor;
import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.compat.Screen;
import java.awt.image.BufferedImage;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLVideo;

/**
 * The only class of the Cleanroom 1.12.2 target that talks to SDL 3, and the boundary between it and the rest of the mod. It uses Cleanroom
 * 0.7+'s own SDL layer ({@code com.cleanroommc.client.sdl}: the game window, keyboard, mouse, cursors and clipboard) and, for the one
 * thing that layer lacks (restoring a minimised window), {@code lwjgl-sdl}'s {@link SDLVideo} on the same window handle. Nothing here
 * creates a window, initialises SDL or reads the SDL event queue: Cleanroom owns the window and its event pump (one {@code SDL_PollEvent}
 * loop, run from {@code Display.update}), so a second consumer would steal events from the game. Events reach this class only through
 * Cleanroom's own event bus ({@link SDL#events()}), which the pump posts to after it has read them.
 * <p>
 * Threading: every state read is one of Cleanroom's synchronized getters or a plain SDL query. Calls that change the window or the
 * cursor run on the Minecraft thread (the thread that pumps SDL events), queued when called from another one. When there is no SDL
 * window (not created yet, or already shut down) reads answer "no" and changes are ignored.
 */
public final class SdlBackend {
    private SdlBackend() {}

    // ---- window state --------------------------------------------------------------------------------------------------

    /** Whether the game window has the keyboard focus, as SDL reports it. */
    static boolean focused() {
        Window window = SDL.window();
        if (window == null) return false;
        if (window.focused()) return true;
        try {
            return SDLKeyboard.SDL_GetKeyboardFocus() == window.handle();
        } catch (IllegalStateException closed) {
            return false;
        }
    }

    /** Whether the window is minimised or hidden (GLFW's "iconified"). */
    static boolean iconified() {
        Window window = SDL.window();
        return window != null && (window.minimized() || window.hidden());
    }

    /** Whether the pointer is over the window. */
    static boolean hovered() {
        Window window = SDL.window();
        return window != null && window.mouseInside();
    }

    /** Un-minimises the window ({@code SDL_RestoreWindow}; Cleanroom's {@link Window} has no such call). */
    static void restore() {
        onGameThread(() -> {
            Window window = SDL.window();
            if (window != null) SDL.tryCheck(SDLVideo.SDL_RestoreWindow(window.handle()), "SDL_RestoreWindow");
        });
    }

    /** Raises the window and asks the window system to focus it. */
    static void focus() {
        onGameThread(() -> {
            Window window = SDL.window();
            if (window != null) window.raise();
        });
    }

    // ---- keyboard and mouse state ------------------------------------------------------------------------------------

    static boolean keyDown(int glfwKey) {
        Scancode scancode = scancode(glfwKey);
        return scancode != null && SDL.keyboard().down(scancode);
    }

    static boolean mouseButtonDown(int glfwButton) {
        MouseButton button = switch (glfwButton) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> MouseButton.LEFT;
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> MouseButton.RIGHT;
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> MouseButton.MIDDLE;
            case GLFW.GLFW_MOUSE_BUTTON_4 -> MouseButton.X1;
            case GLFW.GLFW_MOUSE_BUTTON_5 -> MouseButton.X2;
            default -> null;
        };
        return button != null && SDL.mouse().button(button);
    }

    /** Shift / Ctrl / Alt / Super held now, as the {@code GLFW_MOD_*} bits the shared code works with. */
    static int modifiers() {
        KeyModifier held = SDL.keyboard().mods();
        int bits = 0;
        if (held.shift()) bits |= GLFW.GLFW_MOD_SHIFT;
        if (held.ctrl()) bits |= GLFW.GLFW_MOD_CONTROL;
        if (held.alt()) bits |= GLFW.GLFW_MOD_ALT;
        if (held.gui()) bits |= GLFW.GLFW_MOD_SUPER;
        return bits;
    }

    /** The SDL scancode (physical key) of a GLFW key, or null when SDL has no such key. GLFW keys name physical US-layout keys, as scancodes do. */
    static Scancode scancode(int glfwKey) {
        return switch (glfwKey) {
            case GLFW.GLFW_KEY_SPACE -> Scancode.SPACE;
            case GLFW.GLFW_KEY_APOSTROPHE -> Scancode.APOSTROPHE;
            case GLFW.GLFW_KEY_COMMA -> Scancode.COMMA;
            case GLFW.GLFW_KEY_MINUS -> Scancode.MINUS;
            case GLFW.GLFW_KEY_PERIOD -> Scancode.PERIOD;
            case GLFW.GLFW_KEY_SLASH -> Scancode.SLASH;
            case GLFW.GLFW_KEY_0 -> Scancode.DIGIT_0;
            case GLFW.GLFW_KEY_1 -> Scancode.DIGIT_1;
            case GLFW.GLFW_KEY_2 -> Scancode.DIGIT_2;
            case GLFW.GLFW_KEY_3 -> Scancode.DIGIT_3;
            case GLFW.GLFW_KEY_4 -> Scancode.DIGIT_4;
            case GLFW.GLFW_KEY_5 -> Scancode.DIGIT_5;
            case GLFW.GLFW_KEY_6 -> Scancode.DIGIT_6;
            case GLFW.GLFW_KEY_7 -> Scancode.DIGIT_7;
            case GLFW.GLFW_KEY_8 -> Scancode.DIGIT_8;
            case GLFW.GLFW_KEY_9 -> Scancode.DIGIT_9;
            case GLFW.GLFW_KEY_SEMICOLON -> Scancode.SEMICOLON;
            case GLFW.GLFW_KEY_EQUAL -> Scancode.EQUALS;
            case GLFW.GLFW_KEY_A -> Scancode.A;
            case GLFW.GLFW_KEY_B -> Scancode.B;
            case GLFW.GLFW_KEY_C -> Scancode.C;
            case GLFW.GLFW_KEY_D -> Scancode.D;
            case GLFW.GLFW_KEY_E -> Scancode.E;
            case GLFW.GLFW_KEY_F -> Scancode.F;
            case GLFW.GLFW_KEY_G -> Scancode.G;
            case GLFW.GLFW_KEY_H -> Scancode.H;
            case GLFW.GLFW_KEY_I -> Scancode.I;
            case GLFW.GLFW_KEY_J -> Scancode.J;
            case GLFW.GLFW_KEY_K -> Scancode.K;
            case GLFW.GLFW_KEY_L -> Scancode.L;
            case GLFW.GLFW_KEY_M -> Scancode.M;
            case GLFW.GLFW_KEY_N -> Scancode.N;
            case GLFW.GLFW_KEY_O -> Scancode.O;
            case GLFW.GLFW_KEY_P -> Scancode.P;
            case GLFW.GLFW_KEY_Q -> Scancode.Q;
            case GLFW.GLFW_KEY_R -> Scancode.R;
            case GLFW.GLFW_KEY_S -> Scancode.S;
            case GLFW.GLFW_KEY_T -> Scancode.T;
            case GLFW.GLFW_KEY_U -> Scancode.U;
            case GLFW.GLFW_KEY_V -> Scancode.V;
            case GLFW.GLFW_KEY_W -> Scancode.W;
            case GLFW.GLFW_KEY_X -> Scancode.X;
            case GLFW.GLFW_KEY_Y -> Scancode.Y;
            case GLFW.GLFW_KEY_Z -> Scancode.Z;
            case GLFW.GLFW_KEY_LEFT_BRACKET -> Scancode.LEFTBRACKET;
            case GLFW.GLFW_KEY_BACKSLASH -> Scancode.BACKSLASH;
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> Scancode.RIGHTBRACKET;
            case GLFW.GLFW_KEY_GRAVE_ACCENT -> Scancode.GRAVE;
            case GLFW.GLFW_KEY_ESCAPE -> Scancode.ESCAPE;
            case GLFW.GLFW_KEY_ENTER -> Scancode.RETURN;
            case GLFW.GLFW_KEY_TAB -> Scancode.TAB;
            case GLFW.GLFW_KEY_BACKSPACE -> Scancode.BACKSPACE;
            case GLFW.GLFW_KEY_INSERT -> Scancode.INSERT;
            case GLFW.GLFW_KEY_DELETE -> Scancode.DELETE;
            case GLFW.GLFW_KEY_RIGHT -> Scancode.RIGHT;
            case GLFW.GLFW_KEY_LEFT -> Scancode.LEFT;
            case GLFW.GLFW_KEY_DOWN -> Scancode.DOWN;
            case GLFW.GLFW_KEY_UP -> Scancode.UP;
            case GLFW.GLFW_KEY_PAGE_UP -> Scancode.PAGEUP;
            case GLFW.GLFW_KEY_PAGE_DOWN -> Scancode.PAGEDOWN;
            case GLFW.GLFW_KEY_HOME -> Scancode.HOME;
            case GLFW.GLFW_KEY_END -> Scancode.END;
            case GLFW.GLFW_KEY_CAPS_LOCK -> Scancode.CAPSLOCK;
            case GLFW.GLFW_KEY_SCROLL_LOCK -> Scancode.SCROLLLOCK;
            case GLFW.GLFW_KEY_NUM_LOCK -> Scancode.NUMLOCKCLEAR;
            case GLFW.GLFW_KEY_PRINT_SCREEN -> Scancode.PRINTSCREEN;
            case GLFW.GLFW_KEY_PAUSE -> Scancode.PAUSE;
            case GLFW.GLFW_KEY_F1 -> Scancode.F1;
            case GLFW.GLFW_KEY_F2 -> Scancode.F2;
            case GLFW.GLFW_KEY_F3 -> Scancode.F3;
            case GLFW.GLFW_KEY_F4 -> Scancode.F4;
            case GLFW.GLFW_KEY_F5 -> Scancode.F5;
            case GLFW.GLFW_KEY_F6 -> Scancode.F6;
            case GLFW.GLFW_KEY_F7 -> Scancode.F7;
            case GLFW.GLFW_KEY_F8 -> Scancode.F8;
            case GLFW.GLFW_KEY_F9 -> Scancode.F9;
            case GLFW.GLFW_KEY_F10 -> Scancode.F10;
            case GLFW.GLFW_KEY_F11 -> Scancode.F11;
            case GLFW.GLFW_KEY_F12 -> Scancode.F12;
            case GLFW.GLFW_KEY_KP_0 -> Scancode.KP_0;
            case GLFW.GLFW_KEY_KP_1 -> Scancode.KP_1;
            case GLFW.GLFW_KEY_KP_2 -> Scancode.KP_2;
            case GLFW.GLFW_KEY_KP_3 -> Scancode.KP_3;
            case GLFW.GLFW_KEY_KP_4 -> Scancode.KP_4;
            case GLFW.GLFW_KEY_KP_5 -> Scancode.KP_5;
            case GLFW.GLFW_KEY_KP_6 -> Scancode.KP_6;
            case GLFW.GLFW_KEY_KP_7 -> Scancode.KP_7;
            case GLFW.GLFW_KEY_KP_8 -> Scancode.KP_8;
            case GLFW.GLFW_KEY_KP_9 -> Scancode.KP_9;
            case GLFW.GLFW_KEY_KP_DECIMAL -> Scancode.KP_PERIOD;
            case GLFW.GLFW_KEY_KP_DIVIDE -> Scancode.KP_DIVIDE;
            case GLFW.GLFW_KEY_KP_MULTIPLY -> Scancode.KP_MULTIPLY;
            case GLFW.GLFW_KEY_KP_SUBTRACT -> Scancode.KP_MINUS;
            case GLFW.GLFW_KEY_KP_ADD -> Scancode.KP_PLUS;
            case GLFW.GLFW_KEY_KP_ENTER -> Scancode.KP_ENTER;
            case GLFW.GLFW_KEY_LEFT_SHIFT -> Scancode.LSHIFT;
            case GLFW.GLFW_KEY_LEFT_CONTROL -> Scancode.LCTRL;
            case GLFW.GLFW_KEY_LEFT_ALT -> Scancode.LALT;
            case GLFW.GLFW_KEY_LEFT_SUPER -> Scancode.LGUI;
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> Scancode.RSHIFT;
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> Scancode.RCTRL;
            case GLFW.GLFW_KEY_RIGHT_ALT -> Scancode.RALT;
            case GLFW.GLFW_KEY_RIGHT_SUPER -> Scancode.RGUI;
            default -> null;
        };
    }

    // ---- clipboard -------------------------------------------------------------------------------------------------------

    /** The text on the OS clipboard ("" when there is none). */
    static String clipboardText() {
        return SDL.clipboard().text();
    }

    static void setClipboardText(String text) {
        SDL.clipboard().text(text);
    }

    // ---- cursors ---------------------------------------------------------------------------------------------------------

    /** The SDL system cursor for a {@code GLFW_*_CURSOR} shape (GLFW 3.3 and 3.4 values), or null when there is none. */
    static SystemCursor systemCursor(int glfwShape) {
        return switch (glfwShape) {
            case 0x36001 -> SystemCursor.DEFAULT;      // GLFW_ARROW_CURSOR
            case 0x36002 -> SystemCursor.TEXT;         // GLFW_IBEAM_CURSOR
            case 0x36003 -> SystemCursor.CROSSHAIR;    // GLFW_CROSSHAIR_CURSOR
            case 0x36004 -> SystemCursor.POINTER;      // GLFW_POINTING_HAND_CURSOR / GLFW_HAND_CURSOR
            case 0x36005 -> SystemCursor.EW_RESIZE;    // GLFW_RESIZE_EW_CURSOR / GLFW_HRESIZE_CURSOR
            case 0x36006 -> SystemCursor.NS_RESIZE;    // GLFW_RESIZE_NS_CURSOR / GLFW_VRESIZE_CURSOR
            case 0x36007 -> SystemCursor.NWSE_RESIZE;  // GLFW_RESIZE_NWSE_CURSOR
            case 0x36008 -> SystemCursor.NESW_RESIZE;  // GLFW_RESIZE_NESW_CURSOR
            case 0x36009 -> SystemCursor.MOVE;         // GLFW_RESIZE_ALL_CURSOR
            case 0x3600A -> SystemCursor.NOT_ALLOWED;  // GLFW_NOT_ALLOWED_CURSOR
            default -> null;
        };
    }

    /** A colour cursor from top-down RGBA pixels. SDL copies them, so the buffer is only read during this call. */
    static Cursor createCursor(int width, int height, java.nio.ByteBuffer rgba, int hotX, int hotY) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = (y * width + x) * 4;
                int r = rgba.get(i) & 0xFF, g = rgba.get(i + 1) & 0xFF, b = rgba.get(i + 2) & 0xFF, a = rgba.get(i + 3) & 0xFF;
                image.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return Cursor.of(image, hotX, hotY);
    }

    /** Shows {@code cursor} (a {@link Cursor} or a {@link SystemCursor}); null shows SDL's default arrow. */
    static void setCursor(Object cursor) {
        onGameThread(() -> {
            if (cursor instanceof Cursor custom) SDL.mouse().cursor(custom);
            else if (cursor instanceof SystemCursor system) SDL.mouse().cursor(system);
            else SDL.mouse().cursor((Cursor) null);
        });
    }

    static void setCursorVisible(boolean visible) {
        onGameThread(() -> SDL.mouse().visible(visible));
    }

    // ---- horizontal wheel ------------------------------------------------------------------------------------------------

    private static final Object WHEEL_LOCK = new Object();
    private static boolean wheelListening;
    private static double pendingHorizontal;

    /** Starts collecting horizontal wheel turns (idempotent). Cleanroom's LWJGL 2 mouse queue has one wheel; SDL reports both. */
    public static void listenForHorizontalWheel() {
        synchronized (WHEEL_LOCK) {
            if (wheelListening) return;
            SDL.events().register(new WheelListener());
            wheelListening = true;
        }
    }

    /** Forgets turns nobody took (a new screen starts from zero). */
    public static void discardHorizontalScroll() {
        synchronized (WHEEL_LOCK) {
            pendingHorizontal = 0.0;
        }
    }

    /** The horizontal wheel turns since the last call, in wheel clicks, positive to the right (GLFW's {@code xoffset} sign). */
    public static double takeHorizontalScroll() {
        synchronized (WHEEL_LOCK) {
            double taken = pendingHorizontal;
            pendingHorizontal = 0.0;
            return taken;
        }
    }

    /** Receives the pump's wheel events (on the thread that runs {@code Display.update}). Only counted while one of our screens is open. */
    public static final class WheelListener {
        @SubscribeEvent
        public void onWheel(MouseEvent.Wheel event) {
            float horizontal = event.horizontal();
            if (horizontal == 0.0F || !(net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof Screen)) return;
            synchronized (WHEEL_LOCK) {
                pendingHorizontal += horizontal;
            }
        }
    }

    // ---- threading -------------------------------------------------------------------------------------------------------

    private static void onGameThread(Runnable task) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        Runnable guarded = () -> {
            try {
                task.run();
            } catch (RuntimeException failure) {
                WikiLog.debug("SDL call failed: {}", failure.toString()); // a window or cursor request SDL refused leaves things as they are
            }
        };
        if (mc.isCallingFromMinecraftThread()) guarded.run();
        else mc.addScheduledTask(guarded);
    }
}
