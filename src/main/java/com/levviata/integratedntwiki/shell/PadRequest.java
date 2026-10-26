package com.levviata.integratedntwiki.shell;

import java.util.Locale;

/**
 * Phase 7: one thing the controller layer asks the browser window to do, in the same terms as the input the window already
 * understands (a key chord, a mouse button, a wheel turn, a pointer move). Nothing here is a new kind of action: the window
 * runs a request through the code its keyboard and mouse already use. Pure.
 */
public record PadRequest(Type type, int key, int modifiers, int button, boolean down, double x, double y, String label) {
    public enum Type {
        /** A key press and release with the given GLFW key and modifier bits ({@link Shortcuts}'s {@code MOD_*} values). */
        KEY,
        /** The given GLFW mouse button goes down or up at the pointer. */
        MOUSE,
        /** A wheel turn at the pointer: {@code x} horizontal, {@code y} vertical, in notches (positive y = up / away from the user). */
        WHEEL,
        /** The pointer moves by {@code x}, {@code y} GUI units. */
        POINTER,
        /** Shows or hides the controls key map. */
        OPEN_CONTROLS
    }

    public static PadRequest key(int key, int modifiers, String label) {
        return new PadRequest(Type.KEY, key, modifiers, 0, false, 0, 0, label);
    }

    public static PadRequest mouse(int button, boolean down) {
        return new PadRequest(Type.MOUSE, 0, 0, button, down, 0, 0, (button == 0 ? "Left" : button == 1 ? "Right" : "Middle") + " mouse button " + (down ? "down" : "up"));
    }

    public static PadRequest wheel(double x, double y) {
        return new PadRequest(Type.WHEEL, 0, 0, 0, false, x, y, String.format(Locale.ROOT, "Wheel %+.0f / %+.0f", x, y));
    }

    public static PadRequest pointer(double dx, double dy) {
        return new PadRequest(Type.POINTER, 0, 0, 0, false, dx, dy, String.format(Locale.ROOT, "Pointer %+.1f, %+.1f", dx, dy));
    }

    public static PadRequest openControls() {
        return new PadRequest(Type.OPEN_CONTROLS, 0, 0, 0, false, 0, 0, "Show / hide the controls key map");
    }
}
