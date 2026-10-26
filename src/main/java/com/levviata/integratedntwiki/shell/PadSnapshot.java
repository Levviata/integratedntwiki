package com.levviata.integratedntwiki.shell;

import java.util.EnumSet;

/**
 * Phase 7: one reading of a controller, already independent of the platform: which buttons are down, where the two sticks are
 * and how far each trigger is pulled. Real input ({@link PadRawGamepad} over GLFW's gamepad state) and simulated input
 * ({@link SimulatedPad}) both produce this, and everything after it ({@link PadMapper}, {@link PadDispatcher}) is the same code.
 * Immutable. Pure.
 * <p>
 * Stick axes use GLFW's convention: x grows to the right, y grows <i>downwards</i> (stick pushed up = -1), both in -1..1.
 * Triggers are 0 (released) .. 1 (fully pulled). Trigger and stick "buttons" are not buttons here: their {@link PadControl#kind()}
 * is not BUTTON, and {@link #down} is false for them.
 */
public final class PadSnapshot {
    public static final PadSnapshot NEUTRAL = new Builder().build();

    private final EnumSet<PadControl> down;
    private final double leftX, leftY, rightX, rightY, leftTrigger, rightTrigger;

    private PadSnapshot(Builder b) {
        this.down = b.down.clone();
        this.leftX = b.lx;
        this.leftY = b.ly;
        this.rightX = b.rx;
        this.rightY = b.ry;
        this.leftTrigger = b.lt;
        this.rightTrigger = b.rt;
    }

    public boolean down(PadControl c) { return down.contains(c); }

    public double leftX() { return leftX; }
    public double leftY() { return leftY; }
    public double rightX() { return rightX; }
    public double rightY() { return rightY; }
    public double leftTrigger() { return leftTrigger; }
    public double rightTrigger() { return rightTrigger; }

    /** The analog value of a trigger (0..1), or 0 for any other control. */
    public double trigger(PadControl c) {
        return c == PadControl.LEFT_TRIGGER ? leftTrigger : c == PadControl.RIGHT_TRIGGER ? rightTrigger : 0;
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final EnumSet<PadControl> down = EnumSet.noneOf(PadControl.class);
        private double lx, ly, rx, ry, lt, rt;

        /** Marks a BUTTON control as down; any other kind is ignored (sticks and triggers are set with their own methods). */
        public Builder down(PadControl c) {
            if (c.kind() == PadControl.Kind.BUTTON) down.add(c);
            return this;
        }

        public Builder left(double x, double y) { lx = limit(x, -1, 1); ly = limit(y, -1, 1); return this; }
        public Builder right(double x, double y) { rx = limit(x, -1, 1); ry = limit(y, -1, 1); return this; }
        public Builder leftTrigger(double v) { lt = limit(v, 0, 1); return this; }
        public Builder rightTrigger(double v) { rt = limit(v, 0, 1); return this; }

        public PadSnapshot build() { return new PadSnapshot(this); }

        private static double limit(double v, double lo, double hi) {
            return Double.isNaN(v) ? 0 : Math.max(lo, Math.min(hi, v));
        }
    }
}
