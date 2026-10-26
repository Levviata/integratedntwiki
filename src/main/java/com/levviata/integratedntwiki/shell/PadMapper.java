package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Phase 7: turns a stream of {@link PadSnapshot}s into discrete events: a button went down, went up, repeats while held, or a stick
 * moved. This is where "held" stops being "pressed again": polling a held button every frame yields one PRESS, then (only for
 * controls that repeat) REPEATs on a timer, then one RELEASE. Pure; time is passed in, so every behaviour is testable.
 * <ul>
 *   <li><b>Sticks</b> get a radial dead zone and are rescaled so the output still reaches 1 at full deflection; one STICK event per
 *       update while off centre, and one last all-zero STICK event when the stick returns to centre.</li>
 *   <li><b>Triggers</b> are pressed at {@link PadSettings#triggerPress}, released at {@link PadSettings#triggerRelease} (hysteresis,
 *       so a trigger hovering at the threshold does not flutter).</li>
 *   <li><b>D-pad</b>: one direction is active at a time (the first pressed). Opposite directions pressed together cancel. When the
 *       active one is released while another is still held, that one is promoted with a fresh PRESS. A diagonal therefore never
 *       fires two actions.</li>
 *   <li><b>Held at (re)start</b>: after {@link #reset()} (screen opened, window focused again, controller changed) whatever is already
 *       held is ignored until it is let go, so a button held on the way in cannot click something.</li>
 * </ul>
 */
public final class PadMapper {
    public enum Kind { PRESS, RELEASE, REPEAT, STICK }

    /**
     * @param x,y   for STICK: the dead-zone-corrected vector (length 0..1); otherwise 0
     * @param value for PRESS / REPEAT / RELEASE of a trigger: its travel 0..1; for STICK: the vector's length; otherwise 1 (0 on RELEASE)
     */
    public record Event(Kind kind, PadControl control, double x, double y, double value, long timeMs) {}

    private final PadSettings settings;
    private final ToIntFunction<PadControl> repeatMs;
    private final EnumSet<PadControl> held = EnumSet.noneOf(PadControl.class);
    private final EnumSet<PadControl> latched = EnumSet.noneOf(PadControl.class);
    private final EnumMap<PadControl, Long> nextRepeat = new EnumMap<>(PadControl.class);
    private final List<PadControl> dpadOrder = new ArrayList<>();
    private final EnumSet<PadControl> sticksActive = EnumSet.noneOf(PadControl.class);
    private boolean primed;

    /** @param repeatMs the repeat period of a control in milliseconds, 0 for a control that must never repeat */
    public PadMapper(PadSettings settings, ToIntFunction<PadControl> repeatMs) {
        this.settings = settings;
        this.repeatMs = repeatMs;
    }

    /** Forgets everything; the next {@link #update} treats what is held as already held (see the class comment). */
    public void reset() {
        held.clear();
        latched.clear();
        nextRepeat.clear();
        dpadOrder.clear();
        sticksActive.clear();
        primed = false;
    }

    /** The controls currently counted as held (after dead zones, hysteresis and D-pad arbitration). */
    public EnumSet<PadControl> held() { return held.clone(); }

    /** RELEASE events for everything held and a zero STICK event for every active stick; the mapper is then reset. */
    public List<Event> releaseAll(long now) {
        List<Event> out = new ArrayList<>();
        for (PadControl c : held) out.add(new Event(Kind.RELEASE, c, 0, 0, 0, now));
        for (PadControl s : sticksActive) out.add(new Event(Kind.STICK, s, 0, 0, 0, now));
        reset();
        return out;
    }

    public List<Event> update(PadSnapshot snap, long now) {
        EnumSet<PadControl> want = wanted(snap);
        if (!primed) {
            primed = true;
            latched.addAll(want);
        }
        // a latched control stays ignored until it has been seen released
        latched.removeIf(c -> !want.contains(c));
        want.removeAll(latched);

        List<Event> out = new ArrayList<>();
        // releases first, so a promoted D-pad direction (below) always follows the release it replaces
        for (PadControl c : PadControl.values()) {
            if (held.contains(c) && !want.contains(c)) {
                held.remove(c);
                nextRepeat.remove(c);
                out.add(new Event(Kind.RELEASE, c, 0, 0, 0, now));
            }
        }
        for (PadControl c : PadControl.values()) {
            double v = c.kind() == PadControl.Kind.TRIGGER ? snap.trigger(c) : 1;
            if (want.contains(c) && !held.contains(c)) {
                held.add(c);
                int period = repeatMs.applyAsInt(c);
                if (period > 0) nextRepeat.put(c, now + settings.repeatDelayMs());
                out.add(new Event(Kind.PRESS, c, 0, 0, v, now));
            } else if (want.contains(c) && held.contains(c)) {
                int period = repeatMs.applyAsInt(c);
                Long due = nextRepeat.get(c);
                if (period > 0 && due != null && now >= due) {
                    nextRepeat.put(c, now + period); // one repeat per update however long the frame was: no burst after a stall
                    out.add(new Event(Kind.REPEAT, c, 0, 0, v, now));
                }
            }
        }
        stick(PadControl.LEFT_STICK, snap.leftX(), snap.leftY(), now, out);
        stick(PadControl.RIGHT_STICK, snap.rightX(), snap.rightY(), now, out);
        return out;
    }

    private void stick(PadControl which, double x, double y, long now, List<Event> out) {
        double[] v = deadzone(x, y, settings.stickDeadzone());
        double length = Math.hypot(v[0], v[1]);
        if (length > 0) {
            sticksActive.add(which);
            out.add(new Event(Kind.STICK, which, v[0], v[1], length, now));
        } else if (sticksActive.remove(which)) {
            out.add(new Event(Kind.STICK, which, 0, 0, 0, now)); // the stick came back to centre: say so once
        }
    }

    /**
     * Radial dead zone: inside {@code zone} the stick is centred; outside, the length is rescaled from [zone, 1] to [0, 1] and the
     * direction kept, so the output is continuous at the edge of the zone and full deflection still gives exactly 1.
     */
    public static double[] deadzone(double x, double y, double zone) {
        double raw = Math.hypot(x, y);
        if (raw <= zone || raw == 0) return new double[]{0, 0};
        double scaled = Math.min(1.0, (Math.min(raw, 1.0) - zone) / (1.0 - zone));
        return new double[]{x / raw * scaled, y / raw * scaled};
    }

    /** Which digital controls are down now: buttons as read, triggers through the hysteresis, D-pad through the arbitration. */
    private EnumSet<PadControl> wanted(PadSnapshot snap) {
        EnumSet<PadControl> want = EnumSet.noneOf(PadControl.class);
        for (PadControl c : PadControl.values()) {
            switch (c.kind()) {
                case BUTTON -> { if (!c.isDpad() && snap.down(c)) want.add(c); }
                case TRIGGER -> {
                    double t = snap.trigger(c);
                    if (held.contains(c) || latched.contains(c)) { if (t > settings.triggerRelease()) want.add(c); }
                    else if (t >= settings.triggerPress()) want.add(c);
                }
                case STICK -> { }
            }
        }
        PadControl dpad = dpad(snap);
        if (dpad != null) want.add(dpad);
        return want;
    }

    private PadControl dpad(PadSnapshot snap) {
        boolean up = snap.down(PadControl.DPAD_UP), down = snap.down(PadControl.DPAD_DOWN);
        boolean left = snap.down(PadControl.DPAD_LEFT), right = snap.down(PadControl.DPAD_RIGHT);
        if (up && down) { up = false; down = false; }       // opposite directions cancel
        if (left && right) { left = false; right = false; }
        EnumSet<PadControl> down4 = EnumSet.noneOf(PadControl.class);
        if (up) down4.add(PadControl.DPAD_UP);
        if (down) down4.add(PadControl.DPAD_DOWN);
        if (left) down4.add(PadControl.DPAD_LEFT);
        if (right) down4.add(PadControl.DPAD_RIGHT);
        dpadOrder.removeIf(c -> !down4.contains(c));
        for (PadControl c : down4) if (!dpadOrder.contains(c)) dpadOrder.add(c); // new ones queue behind those already held
        return dpadOrder.isEmpty() ? null : dpadOrder.get(0);
    }

    /** For tests and diagnostics: the controls that are down but ignored (held on the way in, or a D-pad direction behind the active one). */
    public Map<PadControl, String> ignored(PadSnapshot snap) {
        Map<PadControl, String> out = new EnumMap<>(PadControl.class);
        for (PadControl c : latched) out.put(c, "held before input started: release it first");
        for (PadControl c : PadControl.values())
            if (c.isDpad() && snap.down(c) && !held.contains(c) && !latched.contains(c)) out.put(c, "another D-pad direction is active");
        return out;
    }
}
