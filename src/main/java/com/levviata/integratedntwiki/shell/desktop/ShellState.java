package com.levviata.integratedntwiki.shell.desktop;

/**
 * The shell's mode and what the pointer is doing to it, so transitions are explicit and predictable:
 * <pre>
 *   MINECRAFT / OVERLAY --tearOff or popOut--> DESKTOP --dock--> MINECRAFT
 *   idle --beginDrag--> dragging --preview(zone)--> dragging + preview --commit--> idle + snapped(zone)
 *                           |  preview(NONE) clears it; cancel returns to idle with nothing changed
 * </pre>
 * Moving, resizing or maximizing a snapped shell un-snaps it. Pure (no Minecraft or AWT types).
 */
public final class ShellState {
    private ShellMode mode = ShellMode.MINECRAFT;
    private boolean dragging;
    private SnapZone preview = SnapZone.NONE, snapped = SnapZone.NONE;

    public ShellMode mode() { return mode; }
    public boolean dragging() { return dragging; }
    public SnapZone preview() { return preview; }
    public SnapZone snapped() { return snapped; }
    public boolean previewing() { return dragging && preview.snapped(); }
    public boolean onDesktop() { return mode == ShellMode.DESKTOP; }

    /** The shell is shown inside Minecraft, over nothing (false) or over another screen (true). */
    public void showInMinecraft(boolean overlay) {
        endInteraction();
        mode = overlay ? ShellMode.OVERLAY : ShellMode.MINECRAFT;
    }

    /** The shell moves to a native window. Whatever the pointer was doing is kept (a tear-off continues as a drag). */
    public void toDesktop() {
        mode = ShellMode.DESKTOP;
        snapped = SnapZone.NONE;
    }

    /** The shell returns into Minecraft. */
    public void dock(boolean overlay) {
        showInMinecraft(overlay);
        snapped = SnapZone.NONE;
    }

    public void beginDrag() {
        dragging = true;
        preview = SnapZone.NONE;
        snapped = SnapZone.NONE; // picking a snapped shell up frees it
    }

    /** The pointer is (or is no longer) in a snap zone. Ignored when no drag is running. */
    public void preview(SnapZone zone) {
        if (dragging) preview = zone == null ? SnapZone.NONE : zone;
    }

    /** The button was released: the previewed zone (if any) becomes the snapped zone. Returns it (NONE: nothing to snap). */
    public SnapZone commit() {
        SnapZone zone = dragging ? preview : SnapZone.NONE;
        dragging = false;
        preview = SnapZone.NONE;
        snapped = zone;
        return zone;
    }

    /** Esc during a drag, focus lost ...: nothing is committed. */
    public void cancelDrag() {
        dragging = false;
        preview = SnapZone.NONE;
    }

    /** Resizing or maximizing: the shell is no longer in its snapped rectangle. */
    public void freeform() {
        snapped = SnapZone.NONE;
    }

    private void endInteraction() {
        dragging = false;
        preview = SnapZone.NONE;
    }
}
