package com.levviata.integratedntwiki.shell;

/**
 * Phase 7: the launcher chord, the launcher button (default: left shoulder, PlayStation L1) together with the lookup button
 * (default: right shoulder, R1; either one first). Neither button launches anything alone: inside the browser window each keeps its
 * own browser binding (previous / next tab), which also fires when the two are pressed together. Held together for {@link #HOLD_MS} the chord opens the desktop window,
 * at that moment, without waiting for the release; released before that it is a wiki lookup, like the H key, on the release (outside the
 * browser window only: {@code tapAllowed} false inside). Which two buttons these are is the player's {@link PadLayout}.
 *
 * <p>Buttons already down when the launcher starts listening (held while the browser window closed, or while the game window regained
 * focus) do nothing until all have been seen released: {@link #reset()} disarms them. After a chord, a button still held does nothing
 * until both are released. Pure.
 */
public final class PadLauncher {
    public static final long HOLD_MS = 1000;

    /** {@code OPEN_BROWSER} is no longer raised (a tap of the launcher button opens nothing); the targets still handle it. */
    public enum Action { OPEN_BROWSER, OPEN_DESKTOP, OPEN_WIKI }

    private boolean armed;
    private boolean spent; // a chord just ended while a button is still down: wait for both to be released
    private long downAt = -1; // when both buttons were down together
    private boolean held; // the hold already fired for this chord

    /** {@link #update(boolean, boolean, long, boolean)} with the lookup button released. */
    public Action update(boolean down, long now, boolean tapAllowed) {
        return update(down, false, now, tapAllowed);
    }

    /**
     * @param down       whether the launcher button is down now
     * @param chordDown  whether the lookup button is down now
     * @param now        a millisecond clock
     * @param tapAllowed outside the browser window: releasing the chord early looks up (false inside: only the hold acts)
     * @return what to do now, or null
     */
    public Action update(boolean down, boolean chordDown, long now, boolean tapAllowed) {
        boolean none = !down && !chordDown;
        if (!armed) {
            if (none) armed = true;
            return null;
        }
        if (down && chordDown) {
            if (spent) return null;
            if (downAt < 0) {
                downAt = now;
                held = false;
            }
            if (!held && now - downAt >= HOLD_MS) {
                held = true;
                return Action.OPEN_DESKTOP;
            }
            return null;
        }
        Action result = null;
        if (downAt >= 0) { // the chord ended
            if (!held && tapAllowed) result = Action.OPEN_WIKI;
            downAt = -1;
            held = false;
            spent = !none;
        } else if (none) {
            spent = false;
        }
        return result;
    }

    /** Forgets the current press; buttons still down are ignored until released. */
    public void reset() {
        armed = false;
        spent = false;
        downAt = -1;
        held = false;
    }
}
