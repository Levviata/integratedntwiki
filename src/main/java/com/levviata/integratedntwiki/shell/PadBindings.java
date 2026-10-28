package com.levviata.integratedntwiki.shell;

import java.util.EnumMap;
import java.util.Map;

/**
 * Phase 7: the one table that says what each logical controller input does in the browser window. It is keyed by {@link PadControl}
 * (the logical input), never by a printed label or a platform, so DualSense, Xbox, Switch 2 and generic pads share it: the platform
 * only decides which physical button is which logical input ({@link PadProfile}).
 * <p>
 * The controller spreadsheet's "Typical Web / Game Action" column is generic wording ("Confirm", "Menu navigation", "Camera / aim"); it
 * does not name a browser operation. Each binding therefore records its {@link Source}: {@code SHEET} where the sheet's wording says it
 * directly, {@code DERIVED} where this table picked a browser operation that fits the wording, {@code NONE} where there is nothing to
 * bind (the control is handled by the system, or the gamepad API cannot report it). Pure.
 */
public final class PadBindings {
    public enum Op {
        /** Moves the pointer (left stick). */ POINTER,
        /** Scrolls the page (right stick). */ SCROLL,
        /** Mouse button down on press, up on release. */ MOUSE,
        /** A key chord; repeats while held when {@link Binding#repeats}. */ KEY,
        /** Held: the pointer moves {@link PadSettings#pointerFastFactor} times faster. */ POINTER_FAST,
        /** Scrolls a few notches per press; held past the repeat delay it scrolls smoothly (see {@link PadDispatcher#tick}). */ SCROLL_STEP,
        /** Shows / hides the controls key map. */ OPEN_CONTROLS,
        /** No browser operation. */ NONE
    }

    public enum Source { SHEET, DERIVED, NONE }

    /**
     * @param action  for KEY: the browser operation the chord resolves to through {@link Shortcuts#match}; null for keys that are not browser shortcuts
     * @param value   MOUSE: the GLFW button; KEY: the GLFW key; SCROLL_STEP: notches (positive = up)
     */
    public record Binding(PadControl control, Op op, Source source, String operation, Shortcuts.Action action, int value, int modifiers,
                          boolean repeats, boolean zoomRate, String note) {
        /** The same operation on another control (the player moved it, see {@link PadLayout}). */
        public Binding withControl(PadControl c) {
            return c == control ? this : new Binding(c, op, source, operation, action, value, modifiers, repeats, zoomRate, note);
        }
    }

    private static final int K_ESCAPE = 256;
    private static final int M_SHIFT = Shortcuts.MOD_SHIFT, M_CTRL = Shortcuts.MOD_CONTROL, M_ALT = Shortcuts.MOD_ALT;
    private static final Map<PadControl, Binding> TABLE = new EnumMap<>(PadControl.class);

    private static void put(Binding b) { TABLE.put(b.control(), b); }

    private static Binding key(PadControl c, Source s, String name, Shortcuts.Action a, int key, int mods, boolean repeats, boolean zoom, String note) {
        return new Binding(c, Op.KEY, s, name, a, key, mods, repeats, zoom, note);
    }

    /** A control with nothing on it. */
    static Binding none(PadControl c) {
        Binding d = TABLE.get(c);
        return d != null && d.op() == Op.NONE ? d : new Binding(c, Op.NONE, Source.NONE, "None", null, 0, 0, false, false, "moved away in the Controls menu");
    }

    private static Binding none(PadControl c, String note) {
        return new Binding(c, Op.NONE, Source.NONE, "None", null, 0, 0, false, false, note);
    }

    static {
        put(new Binding(PadControl.LEFT_STICK, Op.POINTER, Source.SHEET, "Move the pointer", null, 0, 0, false, false, "sheet: Move / navigate"));
        put(new Binding(PadControl.RIGHT_STICK, Op.SCROLL, Source.DERIVED, "Scroll the page", null, 0, 0, false, false, "sheet: Camera / aim; the page's 'camera' is its scroll position"));
        put(new Binding(PadControl.LEFT_STICK_CLICK, Op.POINTER_FAST, Source.DERIVED, "Fast pointer (while held)", null, 0, 0, false, false, "sheet: Sprint / secondary movement"));
        put(key(PadControl.RIGHT_STICK_CLICK, Source.DERIVED, "Reset zoom", Shortcuts.Action.ZOOM_RESET, Shortcuts.K_0, M_CTRL, false, false, "sheet: Secondary camera/action"));
        put(new Binding(PadControl.DPAD_UP, Op.SCROLL_STEP, Source.DERIVED, "Scroll up", null, 3, 0, true, false, "sheet: Menu navigation"));
        put(new Binding(PadControl.DPAD_DOWN, Op.SCROLL_STEP, Source.DERIVED, "Scroll down", null, -3, 0, true, false, "sheet: Menu navigation"));
        put(key(PadControl.DPAD_LEFT, Source.DERIVED, "Back", Shortcuts.Action.BACK, Shortcuts.K_LEFT, M_ALT, false, false, "sheet: Menu navigation"));
        put(key(PadControl.DPAD_RIGHT, Source.DERIVED, "Forward", Shortcuts.Action.FORWARD, Shortcuts.K_RIGHT, M_ALT, false, false, "sheet: Menu navigation"));
        put(new Binding(PadControl.PRIMARY, Op.MOUSE, Source.SHEET, "Left click", null, 0, 0, false, false, "sheet: Confirm / primary action"));
        put(key(PadControl.CANCEL, Source.SHEET, "Escape (cancel; minimizes when nothing is left)", null, K_ESCAPE, 0, false, false, "sheet: Cancel / back"));
        put(new Binding(PadControl.SECONDARY, Op.MOUSE, Source.DERIVED, "Right click", null, 1, 0, false, false, "sheet: Reload / contextual action"));
        put(new Binding(PadControl.ALTERNATE, Op.MOUSE, Source.DERIVED, "Middle click", null, 2, 0, false, false, "sheet: Alternate / secondary action"));
        put(key(PadControl.LEFT_SHOULDER, Source.DERIVED, "Previous tab", Shortcuts.Action.PREVIOUS_TAB, Shortcuts.K_TAB, M_CTRL | M_SHIFT, false, false, "sheet: Left shoulder action"));
        put(key(PadControl.RIGHT_SHOULDER, Source.DERIVED, "Next tab", Shortcuts.Action.NEXT_TAB, Shortcuts.K_TAB, M_CTRL, false, false, "sheet: Right shoulder action"));
        put(key(PadControl.LEFT_TRIGGER, Source.DERIVED, "Zoom out", Shortcuts.Action.ZOOM_OUT, Shortcuts.K_MINUS, M_CTRL, true, true, "sheet: Aim / brake / secondary analog input"));
        put(key(PadControl.RIGHT_TRIGGER, Source.DERIVED, "Zoom in", Shortcuts.Action.ZOOM_IN, Shortcuts.K_EQUAL, M_CTRL, true, true, "sheet: Fire / accelerate / primary analog input"));
        put(new Binding(PadControl.MAIN_MENU, Op.OPEN_CONTROLS, Source.DERIVED, "Show / hide the controls key map", null, 0, 0, false, false, "sheet: Pause / options menu"));
        put(key(PadControl.SECONDARY_MENU, Source.DERIVED, "Focus the address bar", Shortcuts.Action.FOCUS_ADDRESS_BAR, Shortcuts.K_D, M_ALT, false, false, "sheet: Secondary menu / back"));
        put(none(PadControl.SYSTEM, "sheet: Usually handled outside the game"));
        put(none(PadControl.CAPTURE, "sheet: Platform-specific; the gamepad API does not report it"));
        put(none(PadControl.TOUCH_SURFACE, "sheet: Availability depends on hardware/game; the gamepad API does not report it"));
        put(none(PadControl.MUTE, "sheet: DualSense-specific; handled by the controller itself"));
        put(none(PadControl.GAME_CHAT, "sheet: Nintendo Switch 2; handled by the console, not reported"));
        put(none(PadControl.JOYCON_SIDE, "sheet: Contextual when held horizontally; not reported by the gamepad API"));
    }

    private PadBindings() {}

    /** The default binding of a control (the table above, as specified). The player's layout is {@link #current}. */
    public static Binding of(PadControl c) { return TABLE.get(c); }

    private static volatile PadLayout active; // null: the defaults

    /** The layout in force (the player's, from the Controls menu); the defaults until one is set. */
    public static PadLayout layout() {
        PadLayout l = active;
        return l == null ? PadLayout.defaults() : l;
    }

    public static void setLayout(PadLayout layout) { active = layout; }

    /** What a control does now, in the player's layout. */
    public static Binding current(PadControl c) {
        PadLayout l = active;
        return l == null ? TABLE.get(c) : l.of(c);
    }

    /** The repeat period in ms of a control in the player's layout: 0 for controls that must not repeat. */
    public static int currentRepeatMs(PadControl c, PadSettings s) {
        PadLayout l = active;
        return l == null ? repeatMs(c, s) : l.repeatMs(c, s);
    }

    /** The repeat period in ms of a control under {@code s}: 0 for controls that must not repeat. */
    public static int repeatMs(PadControl c, PadSettings s) {
        Binding b = TABLE.get(c);
        if (b == null || !b.repeats()) return 0;
        return b.zoomRate() ? s.zoomRepeatIntervalMs() : s.repeatIntervalMs();
    }
}
