package com.levviata.integratedntwiki.shell.desktop;

/**
 * Decides <i>when</i> a snap preview appears, on top of {@link SnapEngine#detect} (which decides <i>where</i>). Reaching the
 * activation band is not proof that the user wants to snap, so the zone first has to be held for a short time:
 * <ul>
 *   <li><b>deliberate</b> (the pointer was moving towards that edge at {@code intentSpeed} or faster in the last moments, or
 *       is pressed right against the border): {@code intentDelayMillis};</li>
 *   <li><b>otherwise</b> (slow drift, passing along an edge, stopping near it): {@code idleDelayMillis}.</li>
 * </ul>
 * Leaving the zone (beyond the hysteresis exit distance) cancels everything, so a pass through the band never snaps. An
 * already active preview stays (the engine's hysteresis) without any new wait, so it cannot flicker on and off; changing
 * directly to another zone (a corner) needs the short delay once. One timestamped input stream, no timers of its own: the
 * caller feeds positions and, while {@link #pending} is true, calls {@link #tick} on every frame / timer tick.
 * Pure: times are passed in, nothing reads a clock.
 */
public final class SnapIntent {
    private static final long SAMPLE_MILLIS = 40, MEMORY_MILLIS = 250;

    private SnapZone active = SnapZone.NONE, pending = SnapZone.NONE;
    private long pendingSince;
    private boolean haveLast, switching;
    private int lastX, lastY, anchorX, anchorY;
    private long anchorTime;
    private double approach; // pixels per second towards the zone's edge, remembered for MEMORY_MILLIS
    private long approachTime;

    /** The zone whose preview is showing (NONE: none). */
    public SnapZone active() { return active; }
    /** A zone is being waited for. The caller must keep calling {@link #tick} while this is true. */
    public boolean pending() { return pending != SnapZone.NONE; }
    public SnapZone pendingZone() { return pending; }

    public void reset() {
        active = pending = SnapZone.NONE;
        haveLast = switching = false;
        approach = 0;
    }

    /** A new pointer position. @return the zone to preview now (NONE: none). */
    public SnapZone update(Box area, int px, int py, long now, SnapSettings s) {
        track(area, px, py, now);
        lastX = px;
        lastY = py;
        haveLast = true;
        return evaluate(area, px, py, now, s);
    }

    /** Time passed with the pointer where it was (it may be held still at the edge). */
    public SnapZone tick(Box area, long now, SnapSettings s) {
        if (!haveLast) return active;
        return evaluate(area, lastX, lastY, now, s);
    }

    private SnapZone evaluate(Box area, int px, int py, long now, SnapSettings s) {
        SnapZone current = active != SnapZone.NONE ? active : pending;
        SnapZone seen = SnapEngine.detect(area, px, py, current, s);
        if (seen == SnapZone.NONE) { // left every zone: nothing pending, nothing showing
            active = pending = SnapZone.NONE;
            switching = false;
            approach = 0;
            return active;
        }
        if (seen == active) { // already showing it (hysteresis keeps it)
            pending = SnapZone.NONE;
            return active;
        }
        if (seen != pending) { // a new candidate: its wait starts now
            pending = seen;
            pendingSince = now;
            switching = active != SnapZone.NONE;
        }
        long delay = switching || deliberate(area, seen, px, py, now, s) ? s.intentDelayMillis() : s.idleDelayMillis();
        if (now - pendingSince >= delay) {
            active = pending;
            pending = SnapZone.NONE;
            switching = false;
        }
        return active;
    }

    private boolean deliberate(Box area, SnapZone zone, int px, int py, long now, SnapSettings s) {
        if (now - approachTime <= MEMORY_MILLIS && approach >= s.intentSpeed()) return true;
        int pressed = Math.max(1, Math.min(3, s.activation() / 8)); // right against the border: the pointer cannot go further
        return SnapEngine.distance(area, zone, px, py) <= pressed;
    }

    /** Remembers how fast the pointer is approaching the edge of the zone it is near, measured over samples of at least 40 ms. */
    private void track(Box area, int px, int py, long now) {
        if (!haveLast) {
            anchorX = px;
            anchorY = py;
            anchorTime = now;
            return;
        }
        long dt = now - anchorTime;
        if (dt < SAMPLE_MILLIS) return;
        SnapZone near = SnapZone.NONE;
        int best = Integer.MAX_VALUE;
        for (SnapZone z : SnapZone.values()) {
            if (z == SnapZone.NONE) continue;
            int d = SnapEngine.distance(area, z, px, py);
            if (d < best) { best = d; near = z; }
        }
        if (near != SnapZone.NONE) {
            double speed = (SnapEngine.distance(area, near, anchorX, anchorY) - SnapEngine.distance(area, near, px, py)) * 1000.0 / dt;
            if (speed > 0 && (speed >= approach || now - approachTime > MEMORY_MILLIS)) {
                approach = speed;
                approachTime = now;
            }
        }
        anchorX = px;
        anchorY = py;
        anchorTime = now;
    }
}
