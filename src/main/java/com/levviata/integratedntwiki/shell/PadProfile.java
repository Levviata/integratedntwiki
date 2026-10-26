package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Phase 7: a controller family and the names printed on it. Columns C, D and E of {@code controller_controls.xlsx} are
 * {@link #PLAYSTATION}, {@link #XBOX} and {@link #SWITCH2}; {@link #GENERIC} is the "Logical / Generic Input" column for a
 * controller nothing more specific is known about. Pure.
 * <p>
 * A profile says what a physical control is <i>called</i> and which extras exist; it never decides what a control does (that is
 * {@link PadBindings}). Position, not label, defines the logical input: Switch's "B" is the bottom face button, so it is
 * {@link PadControl#PRIMARY} there while Xbox's "B" (right) is {@link PadControl#CANCEL}.
 */
public enum PadProfile {
    PLAYSTATION("PlayStation 5 (DualSense)", "PS5", TriggerRepr.ANALOG) {
        @Override void fill(Map<PadControl, String[]> m) {
            m.put(PadControl.LEFT_STICK, new String[]{"Left Stick", "LS"});
            m.put(PadControl.LEFT_STICK_CLICK, new String[]{"L3"});
            m.put(PadControl.RIGHT_STICK, new String[]{"Right Stick", "RS"});
            m.put(PadControl.RIGHT_STICK_CLICK, new String[]{"R3"});
            m.put(PadControl.DPAD_UP, new String[]{"D-Pad ↑"});
            m.put(PadControl.DPAD_DOWN, new String[]{"D-Pad ↓"});
            m.put(PadControl.DPAD_LEFT, new String[]{"D-Pad ←"});
            m.put(PadControl.DPAD_RIGHT, new String[]{"D-Pad →"});
            m.put(PadControl.PRIMARY, new String[]{"× Cross", "×"});
            m.put(PadControl.CANCEL, new String[]{"○ Circle", "○"});
            m.put(PadControl.SECONDARY, new String[]{"□ Square", "□"});
            m.put(PadControl.ALTERNATE, new String[]{"△ Triangle", "△"});
            m.put(PadControl.LEFT_SHOULDER, new String[]{"L1"});
            m.put(PadControl.LEFT_TRIGGER, new String[]{"L2"});
            m.put(PadControl.RIGHT_SHOULDER, new String[]{"R1"});
            m.put(PadControl.RIGHT_TRIGGER, new String[]{"R2"});
            m.put(PadControl.MAIN_MENU, new String[]{"Options"});
            m.put(PadControl.SECONDARY_MENU, new String[]{"Create"});
            m.put(PadControl.SYSTEM, new String[]{"PS"});
            m.put(PadControl.CAPTURE, new String[]{"Create"}); // the sheet lists Create twice: it is one physical button, see canonical()
            m.put(PadControl.TOUCH_SURFACE, new String[]{"Touchpad"});
            m.put(PadControl.MUTE, new String[]{"Mute button"});
        }
    },
    XBOX("Xbox Controller", "Xbox", TriggerRepr.ANALOG) {
        @Override void fill(Map<PadControl, String[]> m) {
            m.put(PadControl.LEFT_STICK, new String[]{"Left Stick", "LS"});
            m.put(PadControl.LEFT_STICK_CLICK, new String[]{"LS Click / L3", "LS Click", "L3"});
            m.put(PadControl.RIGHT_STICK, new String[]{"Right Stick", "RS"});
            m.put(PadControl.RIGHT_STICK_CLICK, new String[]{"RS Click / R3", "RS Click", "R3"});
            m.put(PadControl.DPAD_UP, new String[]{"D-Pad ↑"});
            m.put(PadControl.DPAD_DOWN, new String[]{"D-Pad ↓"});
            m.put(PadControl.DPAD_LEFT, new String[]{"D-Pad ←"});
            m.put(PadControl.DPAD_RIGHT, new String[]{"D-Pad →"});
            m.put(PadControl.PRIMARY, new String[]{"A"});
            m.put(PadControl.CANCEL, new String[]{"B"});
            m.put(PadControl.SECONDARY, new String[]{"X"});
            m.put(PadControl.ALTERNATE, new String[]{"Y"});
            m.put(PadControl.LEFT_SHOULDER, new String[]{"LB"});
            m.put(PadControl.LEFT_TRIGGER, new String[]{"LT"});
            m.put(PadControl.RIGHT_SHOULDER, new String[]{"RB"});
            m.put(PadControl.RIGHT_TRIGGER, new String[]{"RT"});
            m.put(PadControl.MAIN_MENU, new String[]{"Menu"});
            m.put(PadControl.SECONDARY_MENU, new String[]{"View"});
            m.put(PadControl.SYSTEM, new String[]{"Xbox button", "Xbox"});
            m.put(PadControl.CAPTURE, new String[]{"Share"});
        }
    },
    SWITCH2("Nintendo Switch 2", "Switch 2", TriggerRepr.DIGITAL) {
        @Override void fill(Map<PadControl, String[]> m) {
            m.put(PadControl.LEFT_STICK, new String[]{"Left Stick", "LS"});
            m.put(PadControl.LEFT_STICK_CLICK, new String[]{"L3"});
            m.put(PadControl.RIGHT_STICK, new String[]{"Right Stick", "RS"});
            m.put(PadControl.RIGHT_STICK_CLICK, new String[]{"R3"});
            m.put(PadControl.DPAD_UP, new String[]{"D-Pad ↑"});
            m.put(PadControl.DPAD_DOWN, new String[]{"D-Pad ↓"});
            m.put(PadControl.DPAD_LEFT, new String[]{"D-Pad ←"});
            m.put(PadControl.DPAD_RIGHT, new String[]{"D-Pad →"});
            m.put(PadControl.PRIMARY, new String[]{"B"}); // the bottom button: Nintendo prints A and B the other way round
            m.put(PadControl.CANCEL, new String[]{"A"});
            m.put(PadControl.SECONDARY, new String[]{"Y"});
            m.put(PadControl.ALTERNATE, new String[]{"X"});
            m.put(PadControl.LEFT_SHOULDER, new String[]{"L"});
            m.put(PadControl.LEFT_TRIGGER, new String[]{"ZL"});
            m.put(PadControl.RIGHT_SHOULDER, new String[]{"R"});
            m.put(PadControl.RIGHT_TRIGGER, new String[]{"ZR"});
            m.put(PadControl.MAIN_MENU, new String[]{"+"});
            m.put(PadControl.SECONDARY_MENU, new String[]{"−"});
            m.put(PadControl.SYSTEM, new String[]{"HOME"});
            m.put(PadControl.CAPTURE, new String[]{"Capture"});
            m.put(PadControl.TOUCH_SURFACE, new String[]{"Touchscreen / mouse-capable Joy-Con 2"});
            m.put(PadControl.GAME_CHAT, new String[]{"C"});
            m.put(PadControl.JOYCON_SIDE, new String[]{"SL / SR", "SL", "SR"});
        }
    },
    /** A controller with no platform of its own (or one nothing identified): the logical names, face buttons by position. */
    GENERIC("Generic game controller", "Generic", TriggerRepr.ANALOG) {
        @Override void fill(Map<PadControl, String[]> m) {
            for (PadControl c : PadControl.values()) if (c.reachableByGamepadApi()) m.put(c, new String[]{c.specName()});
            m.put(PadControl.PRIMARY, new String[]{"Face Bottom", PadControl.PRIMARY.specName()});
            m.put(PadControl.CANCEL, new String[]{"Face Right", PadControl.CANCEL.specName()});
            m.put(PadControl.SECONDARY, new String[]{"Face Left", PadControl.SECONDARY.specName()});
            m.put(PadControl.ALTERNATE, new String[]{"Face Top", PadControl.ALTERNATE.specName()});
            // Capture, touch, mute, GameChat and the Joy-Con side buttons are hardware of particular controllers (sheet notes:
            // "Platform-specific", "Availability depends on hardware/game", "DualSense-specific", "Joy-Con 2"): no generic control
        }
    };

    /** How the trigger reports its travel. GLFW's gamepad layout normalises both; the difference is what the hardware can give. */
    public enum TriggerRepr { ANALOG, DIGITAL }

    private final String displayName, shortName;
    private final TriggerRepr triggers;
    private final Map<PadControl, String[]> names = new EnumMap<>(PadControl.class);

    PadProfile(String displayName, String shortName, TriggerRepr triggers) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.triggers = triggers;
        fill(names);
    }

    abstract void fill(Map<PadControl, String[]> m);

    public String displayName() { return displayName; }

    /** "PS5", "Xbox", "Switch 2", "Generic". */
    public String shortName() { return shortName; }

    public TriggerRepr triggerRepr() { return triggers; }

    /** Whether this controller family has a physical control for the logical input. */
    public boolean has(PadControl c) { return names.containsKey(c); }

    /** The printed name exactly as the workbook's first worksheet has it (e.g. "LS Click / L3"), or null when the family has none. */
    public String cell(PadControl c) {
        String[] n = names.get(c);
        return n == null ? null : n[0];
    }

    /** Every name this family's control goes by: the sheet cell, then the shorter forms the second worksheet and the text use. */
    public List<String> names(PadControl c) {
        String[] n = names.get(c);
        return n == null ? List.of() : List.of(n);
    }

    /**
     * The logical input a printed name belongs to on this family (any of {@link #names}, case-insensitive), or empty.
     * "Create" on a DualSense is one physical button the sheet lists as both Secondary Menu and Capture: it resolves to the
     * menu button, the one a controller API can report (see {@link #canonical}).
     */
    public Optional<PadControl> controlFor(String printed) {
        if (printed == null) return Optional.empty();
        String p = printed.strip();
        for (PadControl c : PadControl.values()) {
            for (String n : names(c)) if (n.equalsIgnoreCase(p)) return Optional.of(canonical(c));
        }
        return Optional.empty();
    }

    /** The control that is reported when this family's physical control for {@code c} is pressed (differs from {@code c} for the DualSense's Create). */
    public PadControl canonical(PadControl c) {
        return this == PLAYSTATION && c == PadControl.CAPTURE ? PadControl.SECONDARY_MENU : c;
    }

    /** All logical inputs this family has a physical control for, in {@link PadControl} order. */
    public List<PadControl> controls() {
        List<PadControl> out = new ArrayList<>();
        for (PadControl c : PadControl.values()) if (has(c)) out.add(c);
        return out;
    }
}
