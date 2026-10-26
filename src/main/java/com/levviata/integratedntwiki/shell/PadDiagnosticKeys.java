package com.levviata.integratedntwiki.shell;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Phase 7: the keyboard layout of the opt-in controller diagnostics. While diagnostics are on, these keys press and release the
 * controls of a {@link SimulatedPad} (hold = held), so the whole pipeline can be exercised without a controller. Hold H for half
 * deflection / half trigger travel (to land between the dead zone and full). P cycles the simulated controller type. Pure.
 */
public final class PadDiagnosticKeys {
    public static final int K_P = 80, K_H = 72, K_W = 87, K_A = 65, K_S = 83, K_D = 68, K_I = 73, K_J = 74, K_K = 75, K_L = 76;
    public static final int K_UP = 265, K_DOWN = 264, K_LEFT = 263, K_RIGHT = 262;

    /** key -> control, for every simulated button / trigger. Ordered for display. */
    public static final Map<Integer, PadControl> BUTTONS = new LinkedHashMap<>();

    static {
        BUTTONS.put(K_UP, PadControl.DPAD_UP);
        BUTTONS.put(K_DOWN, PadControl.DPAD_DOWN);
        BUTTONS.put(K_LEFT, PadControl.DPAD_LEFT);
        BUTTONS.put(K_RIGHT, PadControl.DPAD_RIGHT);
        BUTTONS.put(90, PadControl.PRIMARY);          // Z
        BUTTONS.put(88, PadControl.CANCEL);           // X
        BUTTONS.put(67, PadControl.SECONDARY);        // C
        BUTTONS.put(86, PadControl.ALTERNATE);        // V
        BUTTONS.put(81, PadControl.LEFT_SHOULDER);    // Q
        BUTTONS.put(69, PadControl.RIGHT_SHOULDER);   // E
        BUTTONS.put(49, PadControl.LEFT_TRIGGER);     // 1
        BUTTONS.put(50, PadControl.RIGHT_TRIGGER);    // 2
        BUTTONS.put(51, PadControl.LEFT_STICK_CLICK); // 3
        BUTTONS.put(52, PadControl.RIGHT_STICK_CLICK);// 4
        BUTTONS.put(257, PadControl.MAIN_MENU);       // Enter
        BUTTONS.put(259, PadControl.SECONDARY_MENU);  // Backspace
        BUTTONS.put(268, PadControl.SYSTEM);          // Home
        BUTTONS.put(258, PadControl.CAPTURE);         // Tab
        BUTTONS.put(84, PadControl.TOUCH_SURFACE);    // T
        BUTTONS.put(77, PadControl.MUTE);             // M
        BUTTONS.put(71, PadControl.GAME_CHAT);        // G
        BUTTONS.put(66, PadControl.JOYCON_SIDE);      // B
    }

    private final SimulatedPad pad;
    private boolean w, a, s, d, i, j, k, l, half;
    /** What the last handled key did, for the overlay ("Z -> × Cross down"). */
    private String lastNote = "";

    public PadDiagnosticKeys(SimulatedPad pad) { this.pad = pad; }

    public String lastNote() { return lastNote; }

    /**
     * @return true if the key belongs to the diagnostics layout (and so must not reach anything else), false if it is not one of ours.
     *         A key whose control the current platform lacks is still consumed, and noted as absent.
     */
    public boolean key(int key, boolean pressed) {
        switch (key) {
            case K_W -> w = pressed;
            case K_A -> a = pressed;
            case K_S -> s = pressed;
            case K_D -> d = pressed;
            case K_I -> i = pressed;
            case K_J -> j = pressed;
            case K_K -> k = pressed;
            case K_L -> l = pressed;
            case K_H -> { half = pressed; lastNote = "H: half deflection / travel " + (pressed ? "on" : "off"); refreshAnalog(); return true; }
            case K_P -> {
                if (pressed) cycleProfile();
                return true;
            }
            default -> {
                PadControl c = BUTTONS.get(key);
                if (c == null) return false;
                if (!pad.profile().has(c)) { lastNote = pad.profile().displayName() + " has no " + c.specName(); return true; }
                if (c == PadControl.LEFT_TRIGGER || c == PadControl.RIGHT_TRIGGER) pad.trigger(c, pressed ? (half ? 0.5 : 1.0) : 0);
                else if (pressed) pad.press(c);
                else pad.release(c);
                lastNote = pad.profile().cell(c) + (pressed ? " down" : " up");
                return true;
            }
        }
        refreshAnalog();
        lastNote = "stick keys";
        return true;
    }

    private void refreshAnalog() {
        double scale = half ? 0.5 : 1.0;
        if (pad.profile().has(PadControl.LEFT_STICK)) { double[] v = vec(d, a, s, w, scale); pad.left(v[0], v[1]); }
        if (pad.profile().has(PadControl.RIGHT_STICK)) { double[] v = vec(l, j, k, i, scale); pad.right(v[0], v[1]); }
    }

    /** x = right - left, y = down - up (a stick's y grows downward); clamped to the unit circle like a real gate. */
    private static double[] vec(boolean right, boolean left, boolean down, boolean up, double scale) {
        double x = (right ? 1 : 0) - (left ? 1 : 0), y = (down ? 1 : 0) - (up ? 1 : 0);
        double len = Math.hypot(x, y);
        if (len > 1) { x /= len; y /= len; }
        return new double[]{x * scale, y * scale};
    }

    private void cycleProfile() {
        PadProfile[] all = PadProfile.values();
        pad.profile(all[(pad.profile().ordinal() + 1) % all.length]);
        w = a = s = d = i = j = k = l = false;
        lastNote = "Simulated controller: " + pad.profile().displayName();
    }
}
