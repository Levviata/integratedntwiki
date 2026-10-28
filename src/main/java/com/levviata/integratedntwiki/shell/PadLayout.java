package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Phase 7: the player's controller layout, set from the browser's Controls menu. Every browser operation of {@link PadBindings} is a
 * <em>slot</em>, named after the control that has it by default ({@code DPAD_LEFT} is the "Back" slot); moving a slot to another control
 * swaps it with whatever that control had, so no operation is ever lost and no control ever does two things. Two more slots are not browser
 * operations: {@link #LAUNCHER} (tap = browser window, hold 1 s = desktop window, see {@link PadLauncher}) and {@link #LOOKUP} (pressed
 * together with the launcher: wiki lookup). Analog stick operations (pointer, scroll) stay on sticks; buttons and triggers take everything
 * else.
 *
 * <p>Saved as text ({@link #serialize}): only what differs from the defaults, {@code slot=CONTROL} pairs separated by {@code ;}. An unknown
 * or invalid entry is skipped, so a hand-edited or older value can never break the controller. Immutable; pure.
 */
public final class PadLayout {
    public static final String LAUNCHER = "launcher", LOOKUP = "lookup";
    public static final PadControl DEFAULT_LAUNCHER = PadControl.LEFT_SHOULDER, DEFAULT_LOOKUP = PadControl.RIGHT_SHOULDER;

    private final Map<PadControl, PadControl> slots; // slot (its default control) -> the control it is on now
    private final PadControl launcher, lookup;
    private final Map<PadControl, PadBindings.Binding> byControl = new EnumMap<>(PadControl.class);

    private PadLayout(Map<PadControl, PadControl> slots, PadControl launcher, PadControl lookup) {
        this.slots = slots;
        this.launcher = launcher;
        this.lookup = lookup;
        for (PadControl c : PadControl.values()) byControl.put(c, PadBindings.none(c));
        for (Map.Entry<PadControl, PadControl> e : slots.entrySet()) byControl.put(e.getValue(), PadBindings.of(e.getKey()).withControl(e.getValue()));
    }

    private static final PadLayout DEFAULTS;

    static {
        Map<PadControl, PadControl> m = new EnumMap<>(PadControl.class);
        for (PadControl c : PadControl.values()) if (PadBindings.of(c).op() != PadBindings.Op.NONE) m.put(c, c);
        DEFAULTS = new PadLayout(m, DEFAULT_LAUNCHER, DEFAULT_LOOKUP);
    }

    public static PadLayout defaults() { return DEFAULTS; }

    /** The binding on a control in this layout (a "None" binding for a control with nothing on it). */
    public PadBindings.Binding of(PadControl c) { return byControl.get(c); }

    public PadControl launcher() { return launcher; }
    public PadControl lookup() { return lookup; }

    /** The browser-operation slots in table order (named after their default control). */
    public List<PadControl> slots() { return new ArrayList<>(slots.keySet()); }

    /** The control a browser-operation slot is on now. */
    public PadControl controlOf(PadControl slot) { return slots.get(slot); }

    /** Whether {@code control} can take {@code slot} ({@code slot}: a {@link #slots()} name, {@link #LAUNCHER} or {@link #LOOKUP}). */
    public boolean accepts(String slot, PadControl control) {
        if (control == null) return false;
        if (slot.equals(LAUNCHER) || slot.equals(LOOKUP)) return control.kind() != PadControl.Kind.STICK;
        PadControl s = slotOf(slot);
        if (s == null) return false;
        return stickOp(PadBindings.of(s)) == (control.kind() == PadControl.Kind.STICK);
    }

    /**
     * The layout with {@code slot} moved to {@code control}; whatever was on {@code control} takes the slot's old control (a swap). The
     * launcher and the lookup button swap with each other the same way. Returns this layout unchanged when the move is not allowed.
     */
    public PadLayout assign(String slot, PadControl control) {
        if (!accepts(slot, control)) return this;
        if (slot.equals(LAUNCHER)) return control == lookup ? new PadLayout(slots, control, launcher) : new PadLayout(slots, control, lookup);
        if (slot.equals(LOOKUP)) return control == launcher ? new PadLayout(slots, lookup, control) : new PadLayout(slots, launcher, control);
        PadControl s = slotOf(slot), from = slots.get(s);
        if (from == control) return this;
        Map<PadControl, PadControl> m = new EnumMap<>(slots);
        for (Map.Entry<PadControl, PadControl> e : m.entrySet()) {
            if (e.getValue() == control) { e.setValue(from); break; } // the slot that was on the target takes the freed control
        }
        m.put(s, control);
        return new PadLayout(m, launcher, lookup);
    }

    /** The layout with {@code slot} back on its default control (by the same swap). */
    public PadLayout reset(String slot) {
        if (slot.equals(LAUNCHER)) return assign(LAUNCHER, DEFAULT_LAUNCHER);
        if (slot.equals(LOOKUP)) return assign(LOOKUP, DEFAULT_LOOKUP);
        PadControl s = slotOf(slot);
        return s == null ? this : assign(slot, s);
    }

    /** The repeat period of a control in this layout (0: does not repeat), as {@link PadBindings#repeatMs}. */
    public int repeatMs(PadControl c, PadSettings settings) {
        PadBindings.Binding b = of(c);
        if (b == null || !b.repeats()) return 0;
        return b.zoomRate() ? settings.zoomRepeatIntervalMs() : settings.repeatIntervalMs();
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<PadControl, PadControl> e : slots.entrySet())
            if (e.getKey() != e.getValue()) append(sb, e.getKey().name(), e.getValue());
        if (launcher != DEFAULT_LAUNCHER) append(sb, LAUNCHER, launcher);
        if (lookup != DEFAULT_LOOKUP) append(sb, LOOKUP, lookup);
        return sb.toString();
    }

    /** The layout {@link #serialize} wrote; entries that are unknown or not allowed are skipped (the defaults stay). */
    public static PadLayout parse(String text) {
        PadLayout l = DEFAULTS;
        if (text == null || text.isBlank()) return l;
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String slot = part.substring(0, eq).trim();
            PadControl c = control(part.substring(eq + 1).trim());
            if (!slot.equals(LAUNCHER) && !slot.equals(LOOKUP)) slot = slot.toUpperCase(Locale.ROOT);
            if (c != null) l = l.assign(slot, c);
        }
        return l;
    }

    private static void append(StringBuilder sb, String slot, PadControl c) {
        if (sb.length() > 0) sb.append(';');
        sb.append(slot).append('=').append(c.name());
    }

    private PadControl slotOf(String slot) {
        PadControl c = control(slot);
        return c != null && slots.containsKey(c) ? c : null;
    }

    private static PadControl control(String name) {
        try {
            return PadControl.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean stickOp(PadBindings.Binding b) {
        return b.op() == PadBindings.Op.POINTER || b.op() == PadBindings.Op.SCROLL;
    }

    /** Whether a control counts as pressed in a snapshot: buttons when down, triggers past half travel, sticks past 0.6. */
    public static boolean pressed(PadSnapshot s, PadControl c) {
        if (s == null || c == null) return false;
        return switch (c.kind()) {
            case BUTTON -> s.down(c);
            case TRIGGER -> s.trigger(c) >= 0.55;
            case STICK -> {
                double x = c == PadControl.LEFT_STICK ? s.leftX() : s.rightX(), y = c == PadControl.LEFT_STICK ? s.leftY() : s.rightY();
                yield Math.hypot(x, y) >= 0.6;
            }
        };
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PadLayout l && l.slots.equals(slots) && l.launcher == launcher && l.lookup == lookup;
    }

    @Override
    public int hashCode() { return slots.hashCode() * 31 + launcher.hashCode() * 7 + lookup.hashCode(); }
}
