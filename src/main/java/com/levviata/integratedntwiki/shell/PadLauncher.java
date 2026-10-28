package com.levviata.integratedntwiki.shell;

/**
 * Phase 7: the Secondary Menu button (PlayStation Create / "Share", Xbox View, Switch −) as a launcher. A tap (released within
 * {@link #HOLD_MS}) opens the browser window; holding it for {@link #HOLD_MS} opens the desktop window, at that moment, without waiting
 * for the release. Inside the browser window the tap keeps its browser binding ({@link PadBindings}: focus the address bar), so only
 * the hold is used there ({@link #update}'s {@code tapAllowed} false).
 *
 * <p>A button that is already down when the launcher starts listening (it was held while the browser window closed, or while the game
 * window regained focus) does nothing until it has been seen released: {@link #reset()} disarms it. Pure.
 */
public final class PadLauncher {
    public static final long HOLD_MS = 1000;

    public enum Action { OPEN_BROWSER, OPEN_DESKTOP }

    private boolean armed;
    private long downAt = -1;
    private boolean held; // the hold already fired for this press

    /**
     * @param down       whether the button is down now
     * @param now        a millisecond clock
     * @param tapAllowed whether a tap opens the browser window (false inside it)
     * @return what to do now, or null
     */
    public Action update(boolean down, long now, boolean tapAllowed) {
        if (!armed) {
            if (!down) armed = true;
            return null;
        }
        if (down) {
            if (downAt < 0) {
                downAt = now;
                held = false;
                return null;
            }
            if (!held && now - downAt >= HOLD_MS) {
                held = true;
                return Action.OPEN_DESKTOP;
            }
            return null;
        }
        if (downAt < 0) return null;
        boolean tap = !held;
        downAt = -1;
        held = false;
        return tap && tapAllowed ? Action.OPEN_BROWSER : null;
    }

    /** Forgets the current press; a button still down is ignored until released. */
    public void reset() {
        armed = false;
        downAt = -1;
        held = false;
    }
}
