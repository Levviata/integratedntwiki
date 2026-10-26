package com.levviata.integratedntwiki.shell;

/**
 * Phase 7 (Cleanroom 1.12.2): SDL 3's gamepad layout turned into a {@link PadSnapshot}, the SDL counterpart of {@link PadRawGamepad}.
 * Cleanroom replaced GLFW with SDL 3, so there the controller is read with {@code SDL_GetGamepadButton} / {@code SDL_GetGamepadAxis}.
 * Pure: the numbers are SDL 3's {@code SDL_GamepadButton}, {@code SDL_GamepadAxis} and {@code SDL_GamepadType} values as published
 * in the SDL 3 documentation (wiki.libsdl.org/SDL3/SDL_GamepadButton, SDL_gamepad.h), and the game side asserts them against the real
 * constants when it starts.
 * <p>
 * Like GLFW's, SDL's face buttons are by <b>position</b> (SOUTH is Xbox A, PlayStation Cross, Nintendo B). Unlike GLFW's, SDL also
 * reports the extra buttons: {@code MISC1} is "Xbox Series share / PS5 microphone / Switch Pro capture" and {@code TOUCHPAD} is the
 * PlayStation touchpad click, so Capture, Mute and the touchpad <i>are</i> reachable here (which controls they are depends on the
 * platform, see {@link #misc1}). GameChat and the Joy-Con side buttons still are not (no SDL button is documented for them).
 */
public final class PadRawSdl {
    /** SDL_GAMEPAD_BUTTON_*. */
    public static final int BTN_SOUTH = 0, BTN_EAST = 1, BTN_WEST = 2, BTN_NORTH = 3, BTN_BACK = 4, BTN_GUIDE = 5, BTN_START = 6,
            BTN_LEFT_STICK = 7, BTN_RIGHT_STICK = 8, BTN_LEFT_SHOULDER = 9, BTN_RIGHT_SHOULDER = 10, BTN_DPAD_UP = 11,
            BTN_DPAD_DOWN = 12, BTN_DPAD_LEFT = 13, BTN_DPAD_RIGHT = 14, BTN_MISC1 = 15, BTN_TOUCHPAD = 20, BUTTON_COUNT = 26;
    /** SDL_GAMEPAD_AXIS_*. Sticks -32768..32767 (down / right positive), triggers 0..32767. */
    public static final int AXIS_LEFT_X = 0, AXIS_LEFT_Y = 1, AXIS_RIGHT_X = 2, AXIS_RIGHT_Y = 3, AXIS_LEFT_TRIGGER = 4,
            AXIS_RIGHT_TRIGGER = 5, AXIS_COUNT = 6;
    /** SDL_GAMEPAD_TYPE_*. */
    public static final int TYPE_UNKNOWN = 0, TYPE_STANDARD = 1, TYPE_XBOX360 = 2, TYPE_XBOXONE = 3, TYPE_PS3 = 4, TYPE_PS4 = 5,
            TYPE_PS5 = 6, TYPE_SWITCH_PRO = 7, TYPE_SWITCH_JOYCON_LEFT = 8, TYPE_SWITCH_JOYCON_RIGHT = 9, TYPE_SWITCH_JOYCON_PAIR = 10;

    private PadRawSdl() {}

    /** What {@code MISC1} is on a platform: PlayStation microphone (Mute), Xbox Share and Switch Capture (both Capture / Share). */
    public static PadControl misc1(PadProfile profile) {
        return switch (profile) {
            case PLAYSTATION -> PadControl.MUTE;
            case XBOX, SWITCH2 -> PadControl.CAPTURE;
            case GENERIC -> null;
        };
    }

    /** The SDL button a control is read from, or -1 (sticks, triggers, and controls SDL has no button for). */
    public static int slot(PadProfile profile, PadControl c, boolean swapNintendoFace) {
        boolean swap = swapNintendoFace && profile == PadProfile.SWITCH2;
        if (c == misc1(profile) && c != null) return BTN_MISC1;
        return switch (c) {
            case PRIMARY -> swap ? BTN_EAST : BTN_SOUTH;
            case CANCEL -> swap ? BTN_SOUTH : BTN_EAST;
            case SECONDARY -> swap ? BTN_NORTH : BTN_WEST;
            case ALTERNATE -> swap ? BTN_WEST : BTN_NORTH;
            case LEFT_SHOULDER -> BTN_LEFT_SHOULDER;
            case RIGHT_SHOULDER -> BTN_RIGHT_SHOULDER;
            case SECONDARY_MENU -> BTN_BACK;
            case MAIN_MENU -> BTN_START;
            case SYSTEM -> BTN_GUIDE;
            case LEFT_STICK_CLICK -> BTN_LEFT_STICK;
            case RIGHT_STICK_CLICK -> BTN_RIGHT_STICK;
            case DPAD_UP -> BTN_DPAD_UP;
            case DPAD_DOWN -> BTN_DPAD_DOWN;
            case DPAD_LEFT -> BTN_DPAD_LEFT;
            case DPAD_RIGHT -> BTN_DPAD_RIGHT;
            case TOUCH_SURFACE -> profile == PadProfile.PLAYSTATION ? BTN_TOUCHPAD : -1;
            default -> -1;
        };
    }

    /** An SDL stick axis (-32768..32767) as -1..1. */
    public static double stick(short axis) {
        return axis < 0 ? axis / 32768.0 : axis / 32767.0;
    }

    /** An SDL trigger axis (0..32767) as travel 0..1; a negative value (a driver that rests below zero) counts as released. */
    public static double trigger(short axis) {
        return Math.max(0, Math.min(1, axis / 32767.0));
    }

    /** @param buttons {@link #BUTTON_COUNT} flags, indexed by SDL button; @param axes {@link #AXIS_COUNT} raw SDL axis values */
    public static PadSnapshot snapshot(PadProfile profile, boolean[] buttons, short[] axes, boolean swapNintendoFace) {
        PadSnapshot.Builder b = PadSnapshot.builder();
        for (PadControl c : PadControl.values()) {
            int s = slot(profile, c, swapNintendoFace);
            if (s >= 0 && s < buttons.length && buttons[s] && profile.has(c)) b.down(profile.canonical(c));
        }
        if (axes.length >= AXIS_COUNT) {
            b.left(stick(axes[AXIS_LEFT_X]), stick(axes[AXIS_LEFT_Y])).right(stick(axes[AXIS_RIGHT_X]), stick(axes[AXIS_RIGHT_Y]));
            b.leftTrigger(trigger(axes[AXIS_LEFT_TRIGGER])).rightTrigger(trigger(axes[AXIS_RIGHT_TRIGGER]));
        }
        return b.build();
    }
}
