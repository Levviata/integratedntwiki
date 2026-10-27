package com.levviata.integratedntwiki.compat;

import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;
import org.lwjgl.input.Cursor;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

/**
 * Cleanroom 1.12.2 stand-in for the {@code org.lwjgl.glfw.GLFW} members the shared sources use. Cleanroom ships LWJGL 3 with SDL 3
 * and an LWJGL 2-shaped input layer ({@code org.lwjgl.input}, {@code org.lwjgl.opengl.Display}), but no GLFW, so the shared key
 * codes (which are GLFW's) are translated to and from LWJGL 2's keyboard codes here. Staging rewrites the shared GLFW imports to
 * this class (our own package, no namespace squatting).
 * <p>
 * Limits: there is one window, so {@link #glfwGetCurrentContext} is a constant handle; LWJGL 2 cannot ask the OS for its cursor
 * shapes, so {@link #glfwCreateStandardCursor} takes the user's own from Windows ({@link SystemCursors}) and elsewhere draws its own (hand, I-beam, crosshair, resize, move, not-allowed; the arrow is the OS one); restoring or focusing the game window is not available (no-ops).
 */
public class GLFW {
    /** Not final: {@code org.lwjgl.glfw.GLFW} (the class java-cef's native code looks up by name) extends it. */
    protected GLFW() {}

    public static final int GLFW_TRUE = 1, GLFW_FALSE = 0, GLFW_PRESS = 1, GLFW_RELEASE = 0;
    public static final int GLFW_FOCUSED = 0x20001, GLFW_ICONIFIED = 0x20002, GLFW_HOVERED = 0x2000B;
    public static final int GLFW_CURSOR = 0x33001, GLFW_CURSOR_NORMAL = 0x34001, GLFW_CURSOR_HIDDEN = 0x34002;
    public static final int GLFW_MOD_SHIFT = 1, GLFW_MOD_CONTROL = 2, GLFW_MOD_ALT = 4, GLFW_MOD_SUPER = 8;
    public static final int GLFW_MOUSE_BUTTON_1 = 0, GLFW_MOUSE_BUTTON_2 = 1, GLFW_MOUSE_BUTTON_3 = 2, GLFW_MOUSE_BUTTON_4 = 3,
            GLFW_MOUSE_BUTTON_5 = 4, GLFW_MOUSE_BUTTON_LEFT = 0, GLFW_MOUSE_BUTTON_RIGHT = 1, GLFW_MOUSE_BUTTON_MIDDLE = 2;

    public static final int GLFW_KEY_SPACE = 32, GLFW_KEY_APOSTROPHE = 39, GLFW_KEY_COMMA = 44, GLFW_KEY_MINUS = 45,
            GLFW_KEY_PERIOD = 46, GLFW_KEY_SLASH = 47, GLFW_KEY_0 = 48, GLFW_KEY_1 = 49, GLFW_KEY_2 = 50, GLFW_KEY_3 = 51,
            GLFW_KEY_4 = 52, GLFW_KEY_5 = 53, GLFW_KEY_6 = 54, GLFW_KEY_7 = 55, GLFW_KEY_8 = 56, GLFW_KEY_9 = 57,
            GLFW_KEY_SEMICOLON = 59, GLFW_KEY_EQUAL = 61, GLFW_KEY_A = 65, GLFW_KEY_B = 66, GLFW_KEY_C = 67, GLFW_KEY_D = 68,
            GLFW_KEY_E = 69, GLFW_KEY_F = 70, GLFW_KEY_G = 71, GLFW_KEY_H = 72, GLFW_KEY_I = 73, GLFW_KEY_J = 74,
            GLFW_KEY_K = 75, GLFW_KEY_L = 76, GLFW_KEY_M = 77, GLFW_KEY_N = 78, GLFW_KEY_O = 79, GLFW_KEY_P = 80,
            GLFW_KEY_Q = 81, GLFW_KEY_R = 82, GLFW_KEY_S = 83, GLFW_KEY_T = 84, GLFW_KEY_U = 85, GLFW_KEY_V = 86,
            GLFW_KEY_W = 87, GLFW_KEY_X = 88, GLFW_KEY_Y = 89, GLFW_KEY_Z = 90, GLFW_KEY_LEFT_BRACKET = 91,
            GLFW_KEY_BACKSLASH = 92, GLFW_KEY_RIGHT_BRACKET = 93, GLFW_KEY_GRAVE_ACCENT = 96, GLFW_KEY_ESCAPE = 256,
            GLFW_KEY_ENTER = 257, GLFW_KEY_TAB = 258, GLFW_KEY_BACKSPACE = 259, GLFW_KEY_INSERT = 260, GLFW_KEY_DELETE = 261,
            GLFW_KEY_RIGHT = 262, GLFW_KEY_LEFT = 263, GLFW_KEY_DOWN = 264, GLFW_KEY_UP = 265, GLFW_KEY_PAGE_UP = 266,
            GLFW_KEY_PAGE_DOWN = 267, GLFW_KEY_HOME = 268, GLFW_KEY_END = 269, GLFW_KEY_CAPS_LOCK = 280,
            GLFW_KEY_SCROLL_LOCK = 281, GLFW_KEY_NUM_LOCK = 282, GLFW_KEY_PRINT_SCREEN = 283, GLFW_KEY_PAUSE = 284,
            GLFW_KEY_F1 = 290, GLFW_KEY_F2 = 291, GLFW_KEY_F3 = 292, GLFW_KEY_F4 = 293, GLFW_KEY_F5 = 294, GLFW_KEY_F6 = 295,
            GLFW_KEY_F7 = 296, GLFW_KEY_F8 = 297, GLFW_KEY_F9 = 298, GLFW_KEY_F10 = 299, GLFW_KEY_F11 = 300,
            GLFW_KEY_F12 = 301, GLFW_KEY_KP_0 = 320, GLFW_KEY_KP_1 = 321, GLFW_KEY_KP_2 = 322, GLFW_KEY_KP_3 = 323,
            GLFW_KEY_KP_4 = 324, GLFW_KEY_KP_5 = 325, GLFW_KEY_KP_6 = 326, GLFW_KEY_KP_7 = 327, GLFW_KEY_KP_8 = 328,
            GLFW_KEY_KP_9 = 329, GLFW_KEY_KP_DECIMAL = 330, GLFW_KEY_KP_DIVIDE = 331, GLFW_KEY_KP_MULTIPLY = 332,
            GLFW_KEY_KP_SUBTRACT = 333, GLFW_KEY_KP_ADD = 334, GLFW_KEY_KP_ENTER = 335, GLFW_KEY_LEFT_SHIFT = 340,
            GLFW_KEY_LEFT_CONTROL = 341, GLFW_KEY_LEFT_ALT = 342, GLFW_KEY_LEFT_SUPER = 343, GLFW_KEY_RIGHT_SHIFT = 344,
            GLFW_KEY_RIGHT_CONTROL = 345, GLFW_KEY_RIGHT_ALT = 346, GLFW_KEY_RIGHT_SUPER = 347;

    // ---- key translation (LWJGL 2 keyboard code <-> GLFW key) ------------------------------------------------------

    private static final Map<Integer, Integer> TO_GLFW = new HashMap<>();
    private static final Map<Integer, Integer> TO_LWJGL = new HashMap<>();

    private static void pair(int lwjgl, int glfw) {
        TO_GLFW.put(lwjgl, glfw);
        TO_LWJGL.put(glfw, lwjgl);
    }

    static {
        pair(Keyboard.KEY_ESCAPE, GLFW_KEY_ESCAPE);
        pair(Keyboard.KEY_1, GLFW_KEY_1); pair(Keyboard.KEY_2, GLFW_KEY_2); pair(Keyboard.KEY_3, GLFW_KEY_3);
        pair(Keyboard.KEY_4, GLFW_KEY_4); pair(Keyboard.KEY_5, GLFW_KEY_5); pair(Keyboard.KEY_6, GLFW_KEY_6);
        pair(Keyboard.KEY_7, GLFW_KEY_7); pair(Keyboard.KEY_8, GLFW_KEY_8); pair(Keyboard.KEY_9, GLFW_KEY_9);
        pair(Keyboard.KEY_0, GLFW_KEY_0);
        pair(Keyboard.KEY_MINUS, GLFW_KEY_MINUS); pair(Keyboard.KEY_EQUALS, GLFW_KEY_EQUAL);
        pair(Keyboard.KEY_BACK, GLFW_KEY_BACKSPACE); pair(Keyboard.KEY_TAB, GLFW_KEY_TAB);
        pair(Keyboard.KEY_Q, GLFW_KEY_Q); pair(Keyboard.KEY_W, GLFW_KEY_W); pair(Keyboard.KEY_E, GLFW_KEY_E);
        pair(Keyboard.KEY_R, GLFW_KEY_R); pair(Keyboard.KEY_T, GLFW_KEY_T); pair(Keyboard.KEY_Y, GLFW_KEY_Y);
        pair(Keyboard.KEY_U, GLFW_KEY_U); pair(Keyboard.KEY_I, GLFW_KEY_I); pair(Keyboard.KEY_O, GLFW_KEY_O);
        pair(Keyboard.KEY_P, GLFW_KEY_P);
        pair(Keyboard.KEY_LBRACKET, GLFW_KEY_LEFT_BRACKET); pair(Keyboard.KEY_RBRACKET, GLFW_KEY_RIGHT_BRACKET);
        pair(Keyboard.KEY_RETURN, GLFW_KEY_ENTER);
        pair(Keyboard.KEY_LCONTROL, GLFW_KEY_LEFT_CONTROL); pair(Keyboard.KEY_RCONTROL, GLFW_KEY_RIGHT_CONTROL);
        pair(Keyboard.KEY_A, GLFW_KEY_A); pair(Keyboard.KEY_S, GLFW_KEY_S); pair(Keyboard.KEY_D, GLFW_KEY_D);
        pair(Keyboard.KEY_F, GLFW_KEY_F); pair(Keyboard.KEY_G, GLFW_KEY_G); pair(Keyboard.KEY_H, GLFW_KEY_H);
        pair(Keyboard.KEY_J, GLFW_KEY_J); pair(Keyboard.KEY_K, GLFW_KEY_K); pair(Keyboard.KEY_L, GLFW_KEY_L);
        pair(Keyboard.KEY_SEMICOLON, GLFW_KEY_SEMICOLON); pair(Keyboard.KEY_APOSTROPHE, GLFW_KEY_APOSTROPHE);
        pair(Keyboard.KEY_GRAVE, GLFW_KEY_GRAVE_ACCENT);
        pair(Keyboard.KEY_LSHIFT, GLFW_KEY_LEFT_SHIFT); pair(Keyboard.KEY_RSHIFT, GLFW_KEY_RIGHT_SHIFT);
        pair(Keyboard.KEY_BACKSLASH, GLFW_KEY_BACKSLASH);
        pair(Keyboard.KEY_Z, GLFW_KEY_Z); pair(Keyboard.KEY_X, GLFW_KEY_X); pair(Keyboard.KEY_C, GLFW_KEY_C);
        pair(Keyboard.KEY_V, GLFW_KEY_V); pair(Keyboard.KEY_B, GLFW_KEY_B); pair(Keyboard.KEY_N, GLFW_KEY_N);
        pair(Keyboard.KEY_M, GLFW_KEY_M);
        pair(Keyboard.KEY_COMMA, GLFW_KEY_COMMA); pair(Keyboard.KEY_PERIOD, GLFW_KEY_PERIOD);
        pair(Keyboard.KEY_SLASH, GLFW_KEY_SLASH);
        pair(Keyboard.KEY_LMENU, GLFW_KEY_LEFT_ALT); pair(Keyboard.KEY_RMENU, GLFW_KEY_RIGHT_ALT);
        pair(Keyboard.KEY_SPACE, GLFW_KEY_SPACE); pair(Keyboard.KEY_CAPITAL, GLFW_KEY_CAPS_LOCK);
        pair(Keyboard.KEY_F1, GLFW_KEY_F1); pair(Keyboard.KEY_F2, GLFW_KEY_F2); pair(Keyboard.KEY_F3, GLFW_KEY_F3);
        pair(Keyboard.KEY_F4, GLFW_KEY_F4); pair(Keyboard.KEY_F5, GLFW_KEY_F5); pair(Keyboard.KEY_F6, GLFW_KEY_F6);
        pair(Keyboard.KEY_F7, GLFW_KEY_F7); pair(Keyboard.KEY_F8, GLFW_KEY_F8); pair(Keyboard.KEY_F9, GLFW_KEY_F9);
        pair(Keyboard.KEY_F10, GLFW_KEY_F10); pair(Keyboard.KEY_F11, GLFW_KEY_F11); pair(Keyboard.KEY_F12, GLFW_KEY_F12);
        pair(Keyboard.KEY_NUMLOCK, GLFW_KEY_NUM_LOCK); pair(Keyboard.KEY_SCROLL, GLFW_KEY_SCROLL_LOCK);
        pair(Keyboard.KEY_NUMPAD0, GLFW_KEY_KP_0); pair(Keyboard.KEY_NUMPAD1, GLFW_KEY_KP_1);
        pair(Keyboard.KEY_NUMPAD2, GLFW_KEY_KP_2); pair(Keyboard.KEY_NUMPAD3, GLFW_KEY_KP_3);
        pair(Keyboard.KEY_NUMPAD4, GLFW_KEY_KP_4); pair(Keyboard.KEY_NUMPAD5, GLFW_KEY_KP_5);
        pair(Keyboard.KEY_NUMPAD6, GLFW_KEY_KP_6); pair(Keyboard.KEY_NUMPAD7, GLFW_KEY_KP_7);
        pair(Keyboard.KEY_NUMPAD8, GLFW_KEY_KP_8); pair(Keyboard.KEY_NUMPAD9, GLFW_KEY_KP_9);
        pair(Keyboard.KEY_DECIMAL, GLFW_KEY_KP_DECIMAL); pair(Keyboard.KEY_DIVIDE, GLFW_KEY_KP_DIVIDE);
        pair(Keyboard.KEY_MULTIPLY, GLFW_KEY_KP_MULTIPLY); pair(Keyboard.KEY_SUBTRACT, GLFW_KEY_KP_SUBTRACT);
        pair(Keyboard.KEY_ADD, GLFW_KEY_KP_ADD); pair(Keyboard.KEY_NUMPADENTER, GLFW_KEY_KP_ENTER);
        pair(Keyboard.KEY_SYSRQ, GLFW_KEY_PRINT_SCREEN); pair(Keyboard.KEY_PAUSE, GLFW_KEY_PAUSE);
        pair(Keyboard.KEY_HOME, GLFW_KEY_HOME); pair(Keyboard.KEY_UP, GLFW_KEY_UP); pair(Keyboard.KEY_PRIOR, GLFW_KEY_PAGE_UP);
        pair(Keyboard.KEY_LEFT, GLFW_KEY_LEFT); pair(Keyboard.KEY_RIGHT, GLFW_KEY_RIGHT); pair(Keyboard.KEY_END, GLFW_KEY_END);
        pair(Keyboard.KEY_DOWN, GLFW_KEY_DOWN); pair(Keyboard.KEY_NEXT, GLFW_KEY_PAGE_DOWN);
        pair(Keyboard.KEY_INSERT, GLFW_KEY_INSERT); pair(Keyboard.KEY_DELETE, GLFW_KEY_DELETE);
        pair(Keyboard.KEY_LMETA, GLFW_KEY_LEFT_SUPER); pair(Keyboard.KEY_RMETA, GLFW_KEY_RIGHT_SUPER);
    }

    /** The GLFW key for an LWJGL 2 keyboard code, or -1 (GLFW_KEY_UNKNOWN) when there is none. */
    public static int fromLwjgl(int lwjglKey) {
        Integer k = TO_GLFW.get(lwjglKey);
        return k == null ? -1 : k;
    }

    /** The LWJGL 2 keyboard code for a GLFW key, or 0 (Keyboard.KEY_NONE) when there is none. */
    public static int toLwjgl(int glfwKey) {
        Integer k = TO_LWJGL.get(glfwKey);
        return k == null ? 0 : k;
    }

    /** Ctrl / Shift / Alt (and Super) as GLFW modifier bits, from the keyboard state now. */
    public static int heldModifiers() {
        int mods = 0;
        if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)) mods |= GLFW_MOD_SHIFT;
        if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)) mods |= GLFW_MOD_CONTROL;
        if (Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU)) mods |= GLFW_MOD_ALT;
        if (Keyboard.isKeyDown(Keyboard.KEY_LMETA) || Keyboard.isKeyDown(Keyboard.KEY_RMETA)) mods |= GLFW_MOD_SUPER;
        return mods;
    }

    // ---- the GLFW calls the shared sources make ------------------------------------------------------------------

    private static final long WINDOW = 1L;

    public static long glfwGetCurrentContext() { return WINDOW; }

    private static volatile long lastInputNanos = Long.MIN_VALUE / 2;

    /** Called by {@link Screen} for every mouse / keyboard event it receives: the window evidently has the focus. */
    static void inputSeen() { lastInputNanos = System.nanoTime(); }

    public static int glfwGetKey(long window, int key) {
        int code = toLwjgl(key);
        return code != 0 && Keyboard.isKeyDown(code) ? GLFW_PRESS : GLFW_RELEASE;
    }

    public static int glfwGetKeyScancode(int key) { return toLwjgl(key); }

    public static int glfwGetMouseButton(long window, int button) {
        return Mouse.isButtonDown(button) ? GLFW_PRESS : GLFW_RELEASE;
    }

    public static int glfwGetWindowAttrib(long window, int attrib) {
        switch (attrib) {
            // Cleanroom's SDL3-backed Display.isActive() can report false while the window is plainly in use, which left Chromium
            // unfocused forever (page ignored input). Input that just arrived proves the window has focus.
            case GLFW_FOCUSED: return Display.isActive() || System.nanoTime() - lastInputNanos < 2_000_000_000L ? GLFW_TRUE : GLFW_FALSE;
            case GLFW_ICONIFIED: return Display.isVisible() ? GLFW_FALSE : GLFW_TRUE;
            case GLFW_HOVERED: return Mouse.isInsideWindow() ? GLFW_TRUE : GLFW_FALSE;
            default: return GLFW_FALSE;
        }
    }

    /** No LWJGL 2 call restores a minimised window: left to the operating system (see COMPAT.md). */
    public static void glfwRestoreWindow(long window) {}

    /** No LWJGL 2 call focuses the window: left to the operating system (see COMPAT.md). */
    public static void glfwFocusWindow(long window) {}

    public static void glfwGetWindowSize(long window, int[] width, int[] height) {
        width[0] = Math.max(1, Display.getWidth());
        height[0] = Math.max(1, Display.getHeight());
    }

    public static void glfwGetFramebufferSize(long window, int[] width, int[] height) {
        glfwGetWindowSize(window, width, height);
    }

    public static String glfwGetClipboardString(long window) {
        String text = net.minecraft.client.gui.GuiScreen.getClipboardString();
        return text == null || text.isEmpty() ? null : text;
    }

    public static void glfwSetClipboardString(long window, CharSequence text) {
        net.minecraft.client.gui.GuiScreen.setClipboardString(text.toString());
    }

    // ---- cursors -----------------------------------------------------------------------------------------------

    private static final Map<Long, Cursor> CURSORS = new HashMap<>();
    private static long nextCursor = 100L;
    private static boolean cursorHidden;

    private static final Map<Integer, Long> STANDARD = new HashMap<>();
    private static boolean loggedFallback;

    /**
     * Windows: the user's own cursors (their theme or pointer pack). Elsewhere LWJGL 2 cannot ask the OS for its cursor shapes, so the standard ones are drawn here (outlined, 32x32) and handed to
     * {@code Mouse.setNativeCursor} like any custom cursor: I-beam, crosshair, hand, the four resize shapes, move, not-allowed.
     * The arrow (and any shape not drawn) is 0: the OS default.
     */
    public static long glfwCreateStandardCursor(int shape) {
        Long known = STANDARD.get(shape);
        if (known != null) return known;
        long handle = 0L;
        try {
            handle = CursorBackend.standard(shape); // the window library's own cursors, where it has them (Cleanroom: SDL 3)
        } catch (Throwable ignored) {
            // the backend declined: the next ones
        }
        if (handle != 0L) {
            STANDARD.put(shape, handle);
            return handle;
        }
        try {
            handle = systemCursor(shape); // the user's own pointer scheme, where the OS can tell (Windows)
        } catch (Throwable ignored) {
            // not supported here, or the window system refused the size: the drawn one below
        }
        if (handle == 0L) {
            if (!loggedFallback && SystemCursors.idcFor(shape) != 0) {
                loggedFallback = true;
                String why = SystemCursors.reason();
                if (!why.isEmpty()) com.levviata.integratedntwiki.WikiLog.info("Using drawn cursors instead of the system ones: {}", why);
            }
            try {
                handle = drawStandardCursor(shape);
            } catch (Throwable ignored) {
                // no drawable cursor (headless AWT, no cursor support): the default arrow stays
            }
        }
        STANDARD.put(shape, handle);
        return handle;
    }

    /** The operating system's current cursor for {@code shape} (see {@link SystemCursors}), or 0 when it cannot be had. */
    private static long systemCursor(int shape) throws Exception {
        SystemCursors.Image image = SystemCursors.pixels(shape);
        if (image == null) return 0L;
        IntBuffer argb = SystemCursors.bottomUp(image, org.lwjgl.BufferUtils.createIntBuffer(image.width() * image.height()));
        Cursor cursor = new Cursor(image.width(), image.height(), image.hotX(), image.height() - 1 - image.hotY(), 1, argb, null);
        long handle = nextCursor++;
        CURSORS.put(handle, cursor);
        return handle;
    }

    private static long drawStandardCursor(int shape) throws Exception {
        final int size = 32;
        java.awt.geom.Path2D.Float p = new java.awt.geom.Path2D.Float();
        int hx = 16, hy = 16;
        switch (shape) {
            case 0x36002: { // I-beam
                p.append(new java.awt.Rectangle(15, 6, 2, 20), false);
                p.append(new java.awt.Rectangle(11, 5, 10, 2), false);
                p.append(new java.awt.Rectangle(11, 25, 10, 2), false);
                break;
            }
            case 0x36003: { // crosshair
                p.append(new java.awt.Rectangle(15, 4, 2, 24), false);
                p.append(new java.awt.Rectangle(4, 15, 24, 2), false);
                break;
            }
            case 0x36004: { // hand: index finger up, palm below
                p.append(new java.awt.geom.RoundRectangle2D.Float(12, 3, 5, 15, 4, 4), false);
                p.append(new java.awt.geom.RoundRectangle2D.Float(8, 14, 18, 14, 6, 6), false);
                hx = 14;
                hy = 3;
                break;
            }
            case 0x36005: arrows(p, true, false); break; // east-west
            case 0x36006: arrows(p, false, true); break; // north-south
            case 0x36007: case 0x36008: { // diagonal
                java.awt.geom.Path2D.Float d = new java.awt.geom.Path2D.Float();
                arrows(d, true, false);
                java.awt.geom.AffineTransform t = java.awt.geom.AffineTransform.getRotateInstance(shape == 0x36007 ? Math.PI / 4 : -Math.PI / 4, 16, 16);
                p.append(d.createTransformedShape(t), false);
                break;
            }
            case 0x36009: arrows(p, true, true); break; // move
            case 0x3600A: { // not allowed: a ring and a bar
                java.awt.geom.Area ring = new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(5, 5, 22, 22));
                ring.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Float(9, 9, 14, 14)));
                p.append(ring, false);
                p.append(new java.awt.BasicStroke(3f).createStrokedShape(new java.awt.geom.Line2D.Float(9, 23, 23, 9)), false);
                break;
            }
            default: return 0L; // the arrow, and anything not drawn
        }
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(java.awt.Color.BLACK);
        g.setStroke(new java.awt.BasicStroke(2.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.draw(p);
        g.fill(p);
        g.setColor(java.awt.Color.WHITE);
        g.fill(p);
        g.dispose();
        IntBuffer argb = org.lwjgl.BufferUtils.createIntBuffer(size * size);
        for (int y = size - 1; y >= 0; y--) for (int x = 0; x < size; x++) argb.put(img.getRGB(x, y)); // top-down image, bottom-up cursor
        argb.flip();
        Cursor cursor = new Cursor(size, size, hx, size - 1 - hy, 1, argb, null);
        long handle = nextCursor++;
        CURSORS.put(handle, cursor);
        return handle;
    }

    /** A double-headed arrow along x and/or y through the middle of the 32x32 cursor. */
    private static void arrows(java.awt.geom.Path2D.Float p, boolean horizontal, boolean vertical) {
        if (horizontal) {
            p.append(new java.awt.Rectangle(7, 15, 18, 2), false);
            p.append(poly(3, 16, 9, 10, 9, 22), false);
            p.append(poly(29, 16, 23, 10, 23, 22), false);
        }
        if (vertical) {
            p.append(new java.awt.Rectangle(15, 7, 2, 18), false);
            p.append(poly(16, 3, 10, 9, 22, 9), false);
            p.append(poly(16, 29, 10, 23, 22, 23), false);
        }
    }

    private static java.awt.Polygon poly(int... xy) {
        int n = xy.length / 2;
        int[] xs = new int[n], ys = new int[n];
        for (int i = 0; i < n; i++) { xs[i] = xy[2 * i]; ys[i] = xy[2 * i + 1]; }
        return new java.awt.Polygon(xs, ys, n);
    }

    public static long glfwCreateCursor(GLFWImage image, int xhot, int yhot) {
        try {
            int w = image.width(), h = image.height();
            java.nio.ByteBuffer rgba = image.pixels();
            IntBuffer argb = org.lwjgl.BufferUtils.createIntBuffer(w * h);
            // GLFW images are top-down RGBA; LWJGL 2 cursors are bottom-up ARGB
            for (int y = h - 1; y >= 0; y--) {
                for (int x = 0; x < w; x++) {
                    int i = (y * w + x) * 4;
                    int r = rgba.get(i) & 0xFF, g = rgba.get(i + 1) & 0xFF, b = rgba.get(i + 2) & 0xFF, a = rgba.get(i + 3) & 0xFF;
                    argb.put((a << 24) | (r << 16) | (g << 8) | b);
                }
            }
            argb.flip();
            Cursor cursor = new Cursor(w, h, xhot, h - 1 - yhot, 1, argb, null);
            long handle = nextCursor++;
            CURSORS.put(handle, cursor);
            return handle;
        } catch (Throwable t) {
            return 0L;
        }
    }

    /**
     * A GLFW shape id for Chromium's cursors that GLFW has no standard shape for (java-cef gives those {@code glfwId} 0), or 0 for the arrow.
     * The ids above 0x7F000 are ours (wait, progress, help); the rest reuse the nearest real GLFW shape.
     */
    public static int extraShape(String cefCursor) {
        switch (cefCursor) {
            case "WAIT": return 0x7F001;
            case "PROGRESS": return 0x7F002;
            case "HELP": return 0x7F003;
            case "COLUMN_RESIZE": return 0x36005;
            case "ROW_RESIZE": return 0x36006;
            case "VERTICAL_IBEAM": return 0x36002;
            case "CELL": return 0x36003;
            case "ALIAS": case "COPY": return 0x36004;
            case "GRAB": case "GRABBING": return 0x36009;
            default: return 0; // POINTER (the arrow), CONTEXT_MENU, ZOOM_*, CUSTOM ...
        }
    }

    public static void glfwSetCursor(long window, long cursor) {
        if (CursorBackend.apply(cursor)) return; // one of the backend's own cursors, set
        try {
            Mouse.setNativeCursor(cursor == 0L ? null : CURSORS.get(cursor));
        } catch (Throwable ignored) {
            // an unsupported cursor leaves the current one in place
        }
    }

    public static void glfwSetInputMode(long window, int mode, int value) {
        // GLFW_CURSOR_HIDDEN: a fully transparent cursor; GLFW_CURSOR_NORMAL: back to the OS cursor
        if (mode != GLFW_CURSOR) return;
        try {
            if (value == GLFW_CURSOR_HIDDEN && !cursorHidden) {
                IntBuffer blank = org.lwjgl.BufferUtils.createIntBuffer(1);
                blank.put(0).flip();
                Mouse.setNativeCursor(new Cursor(1, 1, 0, 0, 1, blank, null));
                cursorHidden = true;
            } else if (value == GLFW_CURSOR_NORMAL && cursorHidden) {
                Mouse.setNativeCursor(null);
                cursorHidden = false;
            }
        } catch (Throwable ignored) {
            // the cursor stays as it is
        }
    }
}
