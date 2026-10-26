package com.levviata.integratedntwiki.shell;

import java.util.Set;

/**
 * Phase 7: GLFW's gamepad layout turned into a {@link PadSnapshot}. This is the one place that knows which numeric slot of the
 * layout is which control; the game's polling code only copies GLFW's arrays here. Pure: the numeric slot values are copied from
 * GLFW's header (like the key codes in {@link Shortcuts}), and the game side asserts them against the real constants when it starts.
 * <p>
 * GLFW's gamepad API is what makes platforms comparable: it applies a per-device mapping (SDL-style database) and always reports
 * the Xbox-shaped layout by <i>position</i> (slot 0 is the bottom face button on every pad). So the platform differences that
 * remain here are small and explicit:
 * <ul>
 *   <li>names and extras: {@link PadProfile};</li>
 *   <li>the Nintendo face slots, which a label-based mapping would report swapped ({@link PadSettings#swapNintendoFace});</li>
 *   <li>controls the layout cannot report (Capture, touchpad, mute, GameChat, Joy-Con side buttons): {@code extras} carries them
 *       when some other source (a future raw-joystick reader, or {@link SimulatedPad}) knows them.</li>
 * </ul>
 */
public final class PadRawGamepad {
    /** GLFW_GAMEPAD_BUTTON_*. */
    public static final int BTN_A = 0, BTN_B = 1, BTN_X = 2, BTN_Y = 3, BTN_LEFT_BUMPER = 4, BTN_RIGHT_BUMPER = 5, BTN_BACK = 6,
            BTN_START = 7, BTN_GUIDE = 8, BTN_LEFT_THUMB = 9, BTN_RIGHT_THUMB = 10, BTN_DPAD_UP = 11, BTN_DPAD_RIGHT = 12,
            BTN_DPAD_DOWN = 13, BTN_DPAD_LEFT = 14, BUTTON_COUNT = 15;
    /** GLFW_GAMEPAD_AXIS_*. Triggers rest at -1 and reach +1 when fully pulled. */
    public static final int AXIS_LEFT_X = 0, AXIS_LEFT_Y = 1, AXIS_RIGHT_X = 2, AXIS_RIGHT_Y = 3, AXIS_LEFT_TRIGGER = 4,
            AXIS_RIGHT_TRIGGER = 5, AXIS_COUNT = 6;

    private PadRawGamepad() {}

    /** The layout slot a control is read from, or -1 when the layout has none (extras, sticks, triggers). */
    public static int slot(PadProfile profile, PadControl c, boolean swapNintendoFace) {
        boolean swap = swapNintendoFace && profile == PadProfile.SWITCH2;
        return switch (c) {
            case PRIMARY -> swap ? BTN_B : BTN_A;
            case CANCEL -> swap ? BTN_A : BTN_B;
            case SECONDARY -> swap ? BTN_Y : BTN_X;
            case ALTERNATE -> swap ? BTN_X : BTN_Y;
            case LEFT_SHOULDER -> BTN_LEFT_BUMPER;
            case RIGHT_SHOULDER -> BTN_RIGHT_BUMPER;
            case SECONDARY_MENU -> BTN_BACK;
            case MAIN_MENU -> BTN_START;
            case SYSTEM -> BTN_GUIDE;
            case LEFT_STICK_CLICK -> BTN_LEFT_THUMB;
            case RIGHT_STICK_CLICK -> BTN_RIGHT_THUMB;
            case DPAD_UP -> BTN_DPAD_UP;
            case DPAD_RIGHT -> BTN_DPAD_RIGHT;
            case DPAD_DOWN -> BTN_DPAD_DOWN;
            case DPAD_LEFT -> BTN_DPAD_LEFT;
            default -> -1;
        };
    }

    /** A trigger axis (-1 rest .. +1 pulled) as travel 0..1. */
    public static double trigger(float axis) {
        return Double.isNaN(axis) ? 0 : Math.max(0, Math.min(1, (axis + 1.0) / 2.0));
    }

    /** Travel 0..1 as the axis value GLFW would report. */
    public static float triggerAxis(double travel) {
        return (float) (Math.max(0, Math.min(1, travel)) * 2.0 - 1.0);
    }

    /**
     * @param buttons the {@link #BUTTON_COUNT} button bytes of GLFW's gamepad state (1 = pressed)
     * @param axes    the {@link #AXIS_COUNT} axis values
     * @param extras  controls known from outside the layout (may be empty or null)
     */
    public static PadSnapshot snapshot(PadProfile profile, byte[] buttons, float[] axes, Set<PadControl> extras, boolean swapNintendoFace) {
        PadSnapshot.Builder b = PadSnapshot.builder();
        for (PadControl c : PadControl.values()) {
            int s = slot(profile, c, swapNintendoFace);
            if (s >= 0 && s < buttons.length && buttons[s] != 0) b.down(profile.canonical(c));
        }
        if (extras != null) for (PadControl c : extras) b.down(profile.canonical(c));
        if (axes.length >= AXIS_COUNT) {
            b.left(axes[AXIS_LEFT_X], axes[AXIS_LEFT_Y]).right(axes[AXIS_RIGHT_X], axes[AXIS_RIGHT_Y]);
            b.leftTrigger(trigger(axes[AXIS_LEFT_TRIGGER])).rightTrigger(trigger(axes[AXIS_RIGHT_TRIGGER]));
        }
        return b.build();
    }
}
