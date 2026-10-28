package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.MouseButtonEvent;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.shell.PadRequest;
import com.levviata.integratedntwiki.shell.PadTarget;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

/**
 * Phase 7 (Cleanroom 1.12.2 / Forge 1.7.10 version of the NeoForge 26.2 class of the same name; same behaviour over the LWJGL 2 input
 * API both games use, so the one source serves both): carries out controller requests on the open browser window
 * ({@link ChromiumProofScreen}) through the same public input methods the game calls for the mouse and keyboard.
 * <p>
 * The pointer is a virtual position in GUI units. It starts where the real cursor is, follows the left stick, and also moves the real
 * cursor ({@link Mouse#setCursorPosition}) where the runtime allows it, so hover and the cursor on screen agree; if the runtime refuses
 * (Cleanroom's SDL-backed LWJGL 2 layer may), the pointer still drives the window and the system cursor stays where it is.
 * LWJGL 2 reports the mouse in physical pixels from the bottom-left corner; this class converts with the open screen's own size
 * ({@code displayWidth / width}), the same ratio the compat screens use for real mouse events.
 */
final class ScreenPadTarget implements PadTarget {
    private double px, py;
    private boolean havePointer;
    private int seenX = Integer.MIN_VALUE, seenY = Integer.MIN_VALUE, warpX = Integer.MIN_VALUE, warpY = Integer.MIN_VALUE;
    private int heldButton = -1;
    private boolean warpBroken;
    /**
     * lwjgl3ify (Minecraft 1.7.10 on LWJGL 3 / SDL 3) provides the LWJGL 2 API from {@code org.lwjglx}. Its {@code Mouse.getY()} counts from the
     * bottom ({@code height - y}) but its {@code setCursorPosition} hands the value to {@code SDL_WarpMouseInWindow} without flipping it
     * (read in its source, 3.x), so the warp target is given from the top there. The string is not rewritten by its class redirect.
     */
    private static final boolean LWJGL3IFY = classExists("org.lwjglx.input.Mouse");

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, ScreenPadTarget.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static GuiScreen current() { return net.minecraft.client.Minecraft.getMinecraft().currentScreen; }

    private static boolean windowActive() {
        try {
            return Display.isActive();
        } catch (RuntimeException | LinkageError e) {
            return true; // a runtime that cannot say: do not lock the controller out
        }
    }

    /** Whether the game window has the OS focus (the launcher button is only read then). */
    boolean focused() {
        return windowActive();
    }

    /** The launcher button ({@link com.levviata.integratedntwiki.shell.PadLauncher}): tap = browser window, hold = desktop window. */
    void launch(com.levviata.integratedntwiki.shell.PadLauncher.Action action) {
        if (action == com.levviata.integratedntwiki.shell.PadLauncher.Action.OPEN_BROWSER) ChromiumProofScreen.open(com.levviata.integratedntwiki.compat.Minecraft.getInstance());
        else com.levviata.integratedntwiki.desktop.DesktopShell.launch(false); // the controller is only read while the game has the focus: the window must not take it
    }

    @Override
    public boolean ready() {
        return windowActive() && current() instanceof ChromiumProofScreen;
    }

    @Override
    public String context() {
        if (!(current() instanceof ChromiumProofScreen)) return "no browser window is open";
        if (!windowActive()) return "browser window open, game window not focused";
        return String.format(java.util.Locale.ROOT, "browser window, pointer %.0f, %.0f", px, py);
    }

    /** Forgets the virtual pointer, so the next move starts from the real cursor (browser window opened again). */
    void reset() {
        havePointer = false;
        heldButton = -1;
        seenX = seenY = warpX = warpY = Integer.MIN_VALUE;
    }

    @Override
    public Outcome accept(PadRequest request) {
        if (!(current() instanceof ChromiumProofScreen screen)) return Outcome.blocked("no browser window is open");
        switch (request.type()) {
            case POINTER -> {
                sync(screen);
                double nx = clamp(px + request.x(), 0, screen.width - 1), ny = clamp(py + request.y(), 0, screen.height - 1);
                double dx = nx - px, dy = ny - py;
                px = nx; py = ny;
                warp(screen);
                screen.mouseMoved(px, py);
                if (heldButton >= 0) screen.mouseDragged(new MouseButtonEvent(px, py, heldButton, 0), dx, dy);
                return Outcome.accepted(String.format(java.util.Locale.ROOT, "pointer %.0f, %.0f", px, py));
            }
            case MOUSE -> {
                sync(screen);
                MouseButtonEvent e = new MouseButtonEvent(px, py, request.button(), 0);
                if (request.down()) {
                    boolean handled = screen.mouseClicked(e, false);
                    if (handled) heldButton = request.button();
                    return handled ? Outcome.accepted("click at " + (int) px + ", " + (int) py) : Outcome.ignored("nothing there took the click");
                }
                heldButton = -1;
                screen.mouseReleased(e);
                return Outcome.accepted("button released");
            }
            case WHEEL -> {
                sync(screen);
                boolean handled = screen.mouseScrolled(px, py, request.x(), request.y());
                return handled ? Outcome.accepted("scrolled") : Outcome.ignored("the page did not scroll");
            }
            case KEY -> {
                KeyEvent e = new KeyEvent(request.key(), 0, request.modifiers());
                boolean handled = screen.keyPressed(e);
                screen.keyReleased(e);
                return handled ? Outcome.accepted(request.label()) : Outcome.ignored(request.label() + ": the window did not use it");
            }
            case OPEN_CONTROLS -> {
                ChromiumProofScreen.openControls(com.levviata.integratedntwiki.compat.Minecraft.getInstance(), null);
                return Outcome.accepted("controls key map toggled");
            }
        }
        return Outcome.ignored("unknown request");
    }

    /** Adopts the real cursor when the player moved the mouse (it changed, and not because of our own warp). */
    private void sync(GuiScreen screen) {
        int cx = Mouse.getX(), cy = Mouse.getY();
        boolean moved = cx != seenX || cy != seenY;
        boolean ours = Math.abs(cx - warpX) <= 1 && Math.abs(cy - warpY) <= 1;
        if (!havePointer || (moved && !ours)) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            px = cx * (double) screen.width / Math.max(1, mc.displayWidth);
            py = screen.height - cy * (double) screen.height / Math.max(1, mc.displayHeight) - 1;
            havePointer = true;
        }
        seenX = cx;
        seenY = cy;
    }

    private void warp(GuiScreen screen) {
        if (warpBroken) return;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        warpX = (int) Math.round(px * mc.displayWidth / (double) Math.max(1, screen.width));
        warpY = (int) Math.round((screen.height - 1 - py) * mc.displayHeight / (double) Math.max(1, screen.height));
        try {
            // lwjgl3ify hands the value to SDL (top-left origin) unflipped, so give it the y counted from the top; elsewhere LWJGL 2's own bottom-left value
            Mouse.setCursorPosition(warpX, LWJGL3IFY ? mc.displayHeight - warpY : warpY);
        } catch (RuntimeException | LinkageError e) { // this runtime's LWJGL 2 layer cannot move the cursor: the virtual pointer still works
            warpBroken = true;
            warpX = warpY = Integer.MIN_VALUE;
            com.levviata.integratedntwiki.WikiLog.info("The system cursor cannot be moved here ({}); the controller pointer drives the window without it", e.toString());
        }
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
}
