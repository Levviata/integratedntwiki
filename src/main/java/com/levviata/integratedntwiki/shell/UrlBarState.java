package com.levviata.integratedntwiki.shell;

/**
 * When the URL bar is visible. Three ways to show it, one rule for hiding it:
 * <ul>
 *   <li><b>pinned</b>: opened with the toolbar button or the keybind; stays until toggled off.</li>
 *   <li><b>revealed</b>: opened by hovering the top-edge strip or by Ctrl+L; temporary. It stays while the pointer is
 *       over the bar or the field is being edited, and only after the pointer has been away for {@link #GRACE_MILLIS}
 *       does it hide, so moving the pointer towards the bar never makes it vanish.</li>
 * </ul>
 */
public final class UrlBarState {
    public static final long GRACE_MILLIS = 900;

    private boolean pinned, revealed;
    private long hideAt = -1;

    public boolean visible() { return pinned || revealed; }
    public boolean pinned() { return pinned; }

    /**
     * The button / keybind. Pins the bar if it is not pinned (even when a hover already shows it, so clicking the
     * button while it is peeking keeps it), otherwise hides it.
     * @return true if the bar is now pinned open (the caller focuses the field)
     */
    public boolean toggle() {
        pinned = !pinned;
        revealed = false;
        hideAt = -1;
        return pinned;
    }

    /** Ctrl+L: shows the bar temporarily if it is hidden. */
    public void reveal() {
        if (!pinned) {
            revealed = true;
            hideAt = -1;
        }
    }

    /** Enter or Esc finished the edit: a temporary reveal ends, a pinned bar stays. */
    public void dismissTemporary() {
        revealed = false;
        hideAt = -1;
    }

    /** Call every frame with where the pointer is. */
    public void update(boolean inTopStrip, boolean overBar, boolean editing, long now) {
        if (pinned) {
            revealed = false;
            hideAt = -1;
        } else if (inTopStrip) {
            revealed = true;
            hideAt = -1;
        } else if (revealed) {
            if (overBar || editing) hideAt = -1;
            else if (hideAt < 0) hideAt = now + GRACE_MILLIS;
            else if (now >= hideAt) dismissTemporary();
        }
    }
}
