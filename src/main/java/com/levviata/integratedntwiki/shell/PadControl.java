package com.levviata.integratedntwiki.shell;

import java.util.Locale;
import java.util.Optional;

/**
 * Phase 7: the logical controller inputs, one per row of the "Logical / Generic Input" column of
 * {@code tools/controller-spec/controller_controls.xlsx}. A logical input is not a button name: "Primary / Confirm" is the
 * bottom face button on every platform, whatever it is printed as ({@link PadProfile} holds the printed names).
 * Pure (no Minecraft or GLFW classes).
 */
public enum PadControl {
    LEFT_STICK(Kind.STICK, "Left Stick", true),
    LEFT_STICK_CLICK(Kind.BUTTON, "Left Stick Click", true),
    RIGHT_STICK(Kind.STICK, "Right Stick", true),
    RIGHT_STICK_CLICK(Kind.BUTTON, "Right Stick Click", true),
    DPAD_UP(Kind.BUTTON, "D-Pad Up", true),
    DPAD_DOWN(Kind.BUTTON, "D-Pad Down", true),
    DPAD_LEFT(Kind.BUTTON, "D-Pad Left", true),
    DPAD_RIGHT(Kind.BUTTON, "D-Pad Right", true),
    /** Bottom face button (the generic sheet rows call it "Face Bottom"). */
    PRIMARY(Kind.BUTTON, "Primary / Confirm", true),
    /** Right face button ("Face Right"). */
    CANCEL(Kind.BUTTON, "Cancel / Back", true),
    /** Left face button ("Face Left"). */
    SECONDARY(Kind.BUTTON, "Secondary", true),
    /** Top face button ("Face Top"). */
    ALTERNATE(Kind.BUTTON, "Alternate", true),
    LEFT_SHOULDER(Kind.BUTTON, "Left Shoulder", true),
    LEFT_TRIGGER(Kind.TRIGGER, "Left Trigger", true),
    RIGHT_SHOULDER(Kind.BUTTON, "Right Shoulder", true),
    RIGHT_TRIGGER(Kind.TRIGGER, "Right Trigger", true),
    MAIN_MENU(Kind.BUTTON, "Main Menu / Pause", true),
    SECONDARY_MENU(Kind.BUTTON, "Secondary Menu / Back", true),
    SYSTEM(Kind.BUTTON, "System / Guide", true),
    /** Not part of the GLFW gamepad layout: no real source reports it yet (see PHASE7.md). */
    CAPTURE(Kind.BUTTON, "Capture / Share", false),
    TOUCH_SURFACE(Kind.BUTTON, "Touch Surface", false),
    MUTE(Kind.BUTTON, "Mute", false),
    GAME_CHAT(Kind.BUTTON, "GameChat", false),
    JOYCON_SIDE(Kind.BUTTON, "Joy-Con Side Buttons", false);

    /** STICK: two analog axes. TRIGGER: one analog axis, 0 (released) to 1 (fully pressed). BUTTON: on / off. */
    public enum Kind { STICK, TRIGGER, BUTTON }

    private final Kind kind;
    private final String specName;
    private final boolean gamepadApi;

    PadControl(Kind kind, String specName, boolean gamepadApi) {
        this.kind = kind;
        this.specName = specName;
        this.gamepadApi = gamepadApi;
    }

    public Kind kind() { return kind; }

    /** The row name of column B of the first worksheet, exactly as written there. */
    public String specName() { return specName; }

    /** Whether the GLFW gamepad layout (the only controller API the game has) can report this control at all. */
    public boolean reachableByGamepadApi() { return gamepadApi; }

    public boolean isDpad() { return this == DPAD_UP || this == DPAD_DOWN || this == DPAD_LEFT || this == DPAD_RIGHT; }

    /**
     * A name used by the workbook for a logical input: column B of the first worksheet, column A of the second ("Secondary Menu"),
     * and the four generic face rows ("Face Bottom" = Primary, "Face Right" = Cancel, "Face Left" = Secondary, "Face Top" = Alternate).
     */
    public static Optional<PadControl> fromSpecName(String name) {
        if (name == null) return Optional.empty();
        String n = name.strip();
        for (PadControl c : values()) if (c.specName.equalsIgnoreCase(n)) return Optional.of(c);
        return switch (n.toLowerCase(Locale.ROOT)) {
            case "secondary menu" -> Optional.of(SECONDARY_MENU);
            case "face bottom" -> Optional.of(PRIMARY);
            case "face right" -> Optional.of(CANCEL);
            case "face left" -> Optional.of(SECONDARY);
            case "face top" -> Optional.of(ALTERNATE);
            default -> Optional.empty();
        };
    }
}
