package com.levviata.integratedntwiki.shell;

import java.util.EnumSet;

/**
 * Phase 7: a controller that exists only in code. Presses are named the way the platform prints them ("× Cross", "A", "ZR", "+"),
 * resolved through {@link PadProfile#controlFor} exactly as the spreadsheet words them, and produce the same {@link PadSnapshot}s a real
 * pad would, so the tests and the keyboard diagnostics drive the real pipeline. It can only press what the platform has; asking for
 * a control the platform lacks is an error, not a silent no-op. Pure.
 */
public final class SimulatedPad {
    private PadProfile profile;
    private final EnumSet<PadControl> down = EnumSet.noneOf(PadControl.class);
    private double lx, ly, rx, ry, lt, rt;

    public SimulatedPad(PadProfile profile) { this.profile = profile; }

    public PadProfile profile() { return profile; }

    public void profile(PadProfile p) { profile = p; clear(); }

    public void clear() { down.clear(); lx = ly = rx = ry = lt = rt = 0; }

    /** Presses by printed label; throws if this platform has no such label. */
    public PadControl press(String printed) {
        PadControl c = profile.controlFor(printed).orElseThrow(() -> new IllegalArgumentException(profile.displayName() + " has no control printed '" + printed + "'"));
        press(c);
        return c;
    }

    public PadControl release(String printed) {
        PadControl c = profile.controlFor(printed).orElseThrow(() -> new IllegalArgumentException(profile.displayName() + " has no control printed '" + printed + "'"));
        release(c);
        return c;
    }

    public void press(PadControl c) {
        require(c);
        switch (c) {
            case LEFT_TRIGGER -> lt = 1;
            case RIGHT_TRIGGER -> rt = 1;
            case LEFT_STICK, RIGHT_STICK -> throw new IllegalArgumentException("sticks are moved, not pressed: use left()/right()");
            default -> down.add(c);
        }
    }

    public void release(PadControl c) {
        require(c);
        switch (c) {
            case LEFT_TRIGGER -> lt = 0;
            case RIGHT_TRIGGER -> rt = 0;
            case LEFT_STICK, RIGHT_STICK -> throw new IllegalArgumentException("sticks are moved, not pressed: use left()/right()");
            default -> down.remove(c);
        }
    }

    /** Sets a trigger's travel 0..1. */
    public void trigger(PadControl c, double travel) {
        require(c);
        if (c == PadControl.LEFT_TRIGGER) lt = travel;
        else if (c == PadControl.RIGHT_TRIGGER) rt = travel;
        else throw new IllegalArgumentException(c + " is not a trigger");
    }

    public void left(double x, double y) { require(PadControl.LEFT_STICK); lx = x; ly = y; }
    public void right(double x, double y) { require(PadControl.RIGHT_STICK); rx = x; ry = y; }

    public boolean isDown(PadControl c) {
        return switch (c) { case LEFT_TRIGGER -> lt > 0; case RIGHT_TRIGGER -> rt > 0; default -> down.contains(c); };
    }

    private void require(PadControl c) {
        if (!profile.has(c)) throw new IllegalArgumentException(profile.displayName() + " has no " + c.specName());
    }

    public PadSnapshot snapshot() {
        PadSnapshot.Builder b = PadSnapshot.builder().left(lx, ly).right(rx, ry).leftTrigger(lt).rightTrigger(rt);
        for (PadControl c : down) b.down(c);
        return b.build();
    }
}
