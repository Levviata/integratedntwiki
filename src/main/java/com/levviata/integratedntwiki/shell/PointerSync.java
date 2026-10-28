package com.levviata.integratedntwiki.shell;

/**
 * Phase 7 (coexistence): decides whether the controller pointer takes over the position of the real cursor. Pure, so the rule can
 * be tested without a window.
 *
 * <p>The controller pointer starts where the cursor is and follows it whenever the cursor moves for a reason other than our own
 * move ({@code glfwSetCursorPos}): that is how the player's mouse and the stick share one pointer. A position <em>outside</em> the window
 * is never taken over, though. Input systems park the cursor there to clear hover states (Controlify moves it to -50, -50 every time
 * it switches to controller input), and following it would throw the pointer into the corner.
 */
public final class PointerSync {
    private PointerSync() {}

    public enum Action {
        /** Use the cursor's position as the pointer's. */
        ADOPT,
        /** Keep the pointer where it is. */
        KEEP,
        /** There is no pointer yet and the cursor is outside the window: start in the middle of the window. */
        CENTER
    }

    /**
     * @param havePointer whether the pointer already has a position
     * @param cx          the cursor now, in window pixels
     * @param seenX       the cursor the last time this was asked (NaN at first)
     * @param warpX       where our own last move put the cursor (NaN if none)
     * @param width       the window's width in pixels (same unit as the cursor)
     */
    public static Action decide(boolean havePointer, double cx, double cy, double seenX, double seenY, double warpX, double warpY,
                                double width, double height) {
        boolean inside = cx >= 0 && cy >= 0 && cx < width && cy < height;
        if (!havePointer) return inside ? Action.ADOPT : Action.CENTER;
        if (!inside) return Action.KEEP; // parked or outside: not a move of the player's mouse over the window
        boolean moved = cx != seenX || cy != seenY;
        boolean ours = cx == warpX && cy == warpY;
        return moved && !ours ? Action.ADOPT : Action.KEEP;
    }
}
