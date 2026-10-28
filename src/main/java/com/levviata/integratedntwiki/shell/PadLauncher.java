package com.levviata.integratedntwiki.shell;

/**
 * Phase 7: the Secondary Menu button (PlayStation Create / "Share", Xbox View, Switch −) as a launcher. A tap (released within
 * {@link #HOLD_MS}) opens the browser window; holding it for {@link #HOLD_MS} opens the desktop window, at that moment, without waiting
 * for the release. Inside the browser window the tap keeps its browser binding ({@link PadBindings}: focus the address bar), so only
 * the hold is used there ({@link #update}'s {@code tapAllowed} false). Pressed together with the lookup button (PlayStation Options, Xbox
 * Menu, Switch +; either one first) it is a wiki lookup instead, like the H key: that press then neither taps nor holds. Which two buttons
 * these are is the player's {@link PadLayout}.
 *
 * <p>A button that is already down when the launcher starts listening (it was held while the browser window closed, or while the game
 * window regained focus) does nothing until it has been seen released: {@link #reset()} disarms it. Pure.
 */
public final class PadLauncher {
    public static final long HOLD_MS = 1000;

    public enum Action { OPEN_BROWSER, OPEN_DESKTOP, OPEN_WIKI }

    private boolean armed;
    private long downAt = -1;
    private boolean held; // the hold already fired for this press
    private boolean used; // this press became a lookup (or a chord inside the browser window): no tap, no hold

    /** {@link #update(boolean, boolean, long, boolean)} with the lookup button released. */
    public Action update(boolean down, long now, boolean tapAllowed) {
        return update(down, false, now, tapAllowed);
    }

    /**
     * @param down       whether the launcher button is down now
     * @param chordDown  whether the lookup button is down now
     * @param now        a millisecond clock
     * @param tapAllowed outside the browser window: a tap opens it and the chord looks up (false inside: only the hold acts)
     * @return what to do now, or null
     */
    public Action update(boolean down, boolean chordDown, long now, boolean tapAllowed) {
        if (!armed) {
            if (!down) armed = true;
            return null;
        }
        if (down) {
            if (downAt < 0) {
                downAt = now;
                held = false;
                used = false;
            }
            if (!used && !held && chordDown) {
                used = true;
                return tapAllowed ? Action.OPEN_WIKI : null;
            }
            if (!used && !held && now - downAt >= HOLD_MS) {
                held = true;
                return Action.OPEN_DESKTOP;
            }
            return null;
        }
        if (downAt < 0) return null;
        boolean tap = !held && !used;
        downAt = -1;
        held = false;
        used = false;
        return tap && tapAllowed ? Action.OPEN_BROWSER : null;
    }

    /** Forgets the current press; a button still down is ignored until released. */
    public void reset() {
        armed = false;
        downAt = -1;
        held = false;
        used = false;
    }
}
