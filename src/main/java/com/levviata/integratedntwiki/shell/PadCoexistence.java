package com.levviata.integratedntwiki.shell;

/**
 * Phase 7 (coexistence): the meeting point between this mod's controller support and another controller mod that has an
 * integration (today: Controlify, see {@code client/controlify} in the NeoForge 26.2 project). Shared code never names the other mod; it
 * only tells the registered {@link Peer} two things:
 * <ul>
 *   <li>{@link #beforeSyntheticPointer()}: the controller pointer is about to move the system cursor. A move made with
 *       {@code glfwSetCursorPos} reaches every listener of the window as an ordinary mouse movement (on Windows it comes back as a
 *       {@code WM_MOUSEMOVE}), so an input system that switches between "controller" and "mouse" modes on mouse movement has to be
 *       told beforehand, or it flips modes on every frame.</li>
 *   <li>{@link #released()}: this mod stopped driving the browser window (closed, unfocused, controller support turned off).</li>
 * </ul>
 * With no peer registered (no other controller mod, or another loader / version) both calls do nothing.
 *
 * <p>{@link ModeSwitch} is the pure decision used by the Controlify peer, kept here so it is tested with the other Phase 7 tests.
 */
public final class PadCoexistence {
    private PadCoexistence() {}

    /** What another controller mod does when this mod is about to move the cursor, or stops driving the browser window. */
    public interface Peer {
        String name();

        void beforeSyntheticPointer();

        void released();

        /**
         * The controller as the other mod reads it, or null when it has none (this mod then reads the hardware itself). A mod that
         * opens the device itself can take it away from other readers (SDL's HIDAPI driver switches a DualSense to its extended
         * reports, which the system's own gamepad API then no longer decodes), so when the other mod has the pad, this mod reads
         * that mod's state instead of the hardware: one reader per device.
         */
        default Reading read(boolean swapNintendoFace) { return null; }
    }

    /** A controller state supplied by a {@link Peer}: the snapshot, who the pad is, and its name for the log. */
    public record Reading(PadSnapshot snapshot, PadIdentity.Result identity, String device) {}

    private static volatile Peer peer;

    /** Called once by an integration when the other mod loads it. The peer handles (and logs) its own failures: it must not throw. */
    public static void register(Peer p) {
        peer = p;
    }

    /** The integrated mod's name, or null when none registered. */
    public static String peerName() {
        Peer p = peer;
        return p == null ? null : p.name();
    }

    public static void beforeSyntheticPointer() {
        Peer p = peer;
        if (p != null) p.beforeSyntheticPointer();
    }

    public static void released() {
        Peer p = peer;
        if (p != null) p.released();
    }

    /** The controller from the registered peer, or null (no peer, or the peer has no controller). */
    public static Reading read(boolean swapNintendoFace) {
        Peer p = peer;
        return p == null ? null : p.read(swapNintendoFace);
    }

    /** The other mod's input modes, as far as this decision needs them. */
    public enum Mode { KEYBOARD_MOUSE, CONTROLLER, MIXED }

    /**
     * Puts the other mod into its mixed mode (controller and mouse at the same time: a mouse movement shows the cursor instead of
     * switching modes) while this mod moves the cursor, and puts back the mode it found when this mod lets go. Only a mode this switch
     * set is ever put back: if the player or the other mod changed it meanwhile, it is left alone.
     */
    public static final class ModeSwitch {
        private Mode before; // the mode found when switching to MIXED; null while nothing was switched

        /** The mode to switch to before the cursor moves, or null to leave the mode as it is. */
        public Mode beforePointer(Mode current) {
            return current == Mode.MIXED ? null : Mode.MIXED;
        }

        /** The switch to MIXED (asked for by {@link #beforePointer}) happened; {@code from} is the mode it replaced. */
        public void switched(Mode from) {
            if (before == null) before = from;
        }

        /** The mode to put back when this mod lets go, or null for none. Forgets the switch either way. */
        public Mode release(Mode current) {
            Mode back = before;
            before = null;
            return back != null && current == Mode.MIXED ? back : null;
        }

        public boolean switchedAway() { return before != null; }
    }
}
