package com.levviata.integratedntwiki.shell;

import java.util.EnumSet;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Phase 7: "press a controller button" for the Controls menu. A menu row starts a capture ({@link #begin}); the controller code offers
 * every reading to it ({@link #offer}) and, while a capture runs, sends nothing to the browser window, so the press that is captured does
 * not also act. The first control that goes down <em>after</em> the capture began (a control already down then must be released first:
 * the button that clicked the row does not count) and that the slot accepts is delivered, once. Sticks count when pushed past 0.6,
 * triggers past half travel ({@link PadLayout#pressed}).
 *
 * <p>Thread-safe: the menus start and cancel captures on their own threads (the desktop window's is Swing's), readings arrive on the
 * render thread, and the callback runs on the render thread.
 */
public final class PadCapture {
    private record Request(String slot, Predicate<PadControl> accepts, Consumer<PadControl> done) {}

    private static Request pending;
    private static EnumSet<PadControl> blocked; // down when the capture began (or since): ignored until released

    private PadCapture() {}

    /** Starts waiting for a control for {@code slot}; replaces a capture already running. */
    public static synchronized void begin(String slot, Predicate<PadControl> accepts, Consumer<PadControl> done) {
        pending = new Request(slot, accepts, done);
        blocked = null;
    }

    public static synchronized void cancel() {
        pending = null;
        blocked = null;
    }

    /** The slot being captured, or null. */
    public static synchronized String slot() {
        return pending == null ? null : pending.slot();
    }

    public static synchronized boolean active() { return pending != null; }

    /**
     * Offers a reading (null: no controller). @return true while a capture runs (the caller then sends nothing to the browser window).
     */
    public static boolean offer(PadSnapshot s) {
        Request r;
        PadControl hit = null;
        synchronized (PadCapture.class) {
            r = pending;
            if (r == null) return false;
            if (s == null) return true;
            if (blocked == null) { // first reading: whatever is down now is the click that started the capture
                blocked = EnumSet.noneOf(PadControl.class);
                for (PadControl c : PadControl.values()) if (PadLayout.pressed(s, c)) blocked.add(c);
                return true;
            }
            for (PadControl c : PadControl.values()) {
                boolean down = PadLayout.pressed(s, c);
                if (!down) { blocked.remove(c); continue; }
                if (blocked.contains(c)) continue;
                if (r.accepts().test(c)) { hit = c; break; }
                blocked.add(c); // not for this slot: ignore it until it is released and pressed again
            }
            if (hit == null) return true;
            pending = null;
            blocked = null;
        }
        r.done().accept(hit); // outside the lock: the callback may start another capture
        return true;
    }
}
