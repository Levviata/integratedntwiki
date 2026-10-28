package com.levviata.integratedntwiki.client;

import com.levviata.integratedntwiki.compat.KeyEvent;
import com.levviata.integratedntwiki.compat.MouseButtonEvent;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.shell.PadCoexistence;
import com.levviata.integratedntwiki.shell.PadRequest;
import com.levviata.integratedntwiki.shell.PadTarget;
import com.levviata.integratedntwiki.shell.PointerSync;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Phase 7 (1.20.1 / 1.21.1 version of the NeoForge 26.2 class of the same name; same behaviour over the 26.x-shaped stand-ins): carries out controller requests on the open browser window ({@link ChromiumProofScreen}) through the same public
 * input methods the game calls for the mouse and keyboard, so the window cannot tell a controller from a mouse and nothing is
 * handled twice. Only a browser window that is the current screen, while the game window has the OS focus, is ever a target.
 * <p>
 * The pointer is a virtual position in GUI units. It starts where the real cursor is, follows the left stick, and also moves the real
 * cursor ({@code glfwSetCursorPos}) where the platform allows it, so hover and the cursor on screen agree. If the player moves the
 * mouse itself, the virtual position adopts the mouse's. Where the real cursor cannot be moved (Wayland) the pointer still drives the
 * window but the system cursor stays where it is.
 */
final class ScreenPadTarget implements PadTarget {
    private double px, py;
    private boolean havePointer;
    private double seenX = Double.NaN, seenY = Double.NaN, warpX = Double.NaN, warpY = Double.NaN;
    private int heldButton = -1;

    /** Whether the game window has the OS focus (the launcher button is only read then). */
    boolean focused() {
        return Minecraft.getInstance().isWindowActive();
    }

    /** The launcher button ({@link com.levviata.integratedntwiki.shell.PadLauncher}): tap = browser window, hold = desktop window. */
    void launch(com.levviata.integratedntwiki.shell.PadLauncher.Action action) {
        if (action == com.levviata.integratedntwiki.shell.PadLauncher.Action.OPEN_BROWSER) ChromiumProofScreen.open(Minecraft.getInstance());
        else com.levviata.integratedntwiki.desktop.DesktopShell.launch(false); // the controller is only read while the game has the focus: the window must not take it
    }

    @Override
    public boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        return mc.isWindowActive() && mc.screen instanceof ChromiumProofScreen;
    }

    @Override
    public String context() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ChromiumProofScreen)) return "no browser window is open";
        if (!mc.isWindowActive()) return "browser window open, game window not focused";
        return String.format(java.util.Locale.ROOT, "browser window, pointer %.0f, %.0f", px, py);
    }

    /** Forgets the virtual pointer, so the next move starts from the real cursor (browser window opened again). */
    void reset() {
        havePointer = false;
        heldButton = -1;
        seenX = seenY = warpX = warpY = Double.NaN;
    }

    @Override
    public Outcome accept(PadRequest request) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ChromiumProofScreen screen)) return Outcome.blocked("no browser window is open");
        switch (request.type()) {
            case POINTER -> {
                sync(mc);
                Window w = mc.getWindow();
                double nx = clamp(px + request.x(), 0, w.getGuiScaledWidth() - 1), ny = clamp(py + request.y(), 0, w.getGuiScaledHeight() - 1);
                double dx = nx - px, dy = ny - py;
                px = nx; py = ny;
                warp(mc);
                screen.mouseMoved(px, py);
                if (heldButton >= 0) screen.mouseDragged(new MouseButtonEvent(px, py, heldButton, 0), dx, dy);
                return Outcome.accepted(String.format(java.util.Locale.ROOT, "pointer %.0f, %.0f", px, py));
            }
            case MOUSE -> {
                sync(mc);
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
                sync(mc);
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
                ChromiumProofScreen.openControls(mc, null);
                return Outcome.accepted("controls key map toggled");
            }
        }
        return Outcome.ignored("unknown request");
    }

    /**
     * Adopts the real cursor when the player moved the mouse (it changed, and not because of our own warp); a cursor outside the window (another
     * input mod parks it there) is never adopted ({@link PointerSync}).
     */
    private void sync(Minecraft mc) {
        Window w = mc.getWindow();
        double cx = mc.mouseHandler.xpos(), cy = mc.mouseHandler.ypos();
        switch (PointerSync.decide(havePointer, cx, cy, seenX, seenY, warpX, warpY, w.getScreenWidth(), w.getScreenHeight())) {
            case ADOPT -> {
                px = cx * w.getGuiScaledWidth() / (double) w.getScreenWidth();
                py = cy * w.getGuiScaledHeight() / (double) w.getScreenHeight();
                havePointer = true;
            }
            case CENTER -> {
                px = w.getGuiScaledWidth() / 2.0;
                py = w.getGuiScaledHeight() / 2.0;
                havePointer = true;
            }
            case KEEP -> { }
        }
        seenX = cx;
        seenY = cy;
    }

    private void warp(Minecraft mc) {
        if (wayland()) return; // the compositor does not allow clients to move the cursor
        Window w = mc.getWindow();
        if (GLFW.glfwGetInputMode(w.getWindow(), GLFW.GLFW_CURSOR) == GLFW.GLFW_CURSOR_DISABLED) return; // captured by someone else: not ours to move
        PadCoexistence.beforeSyntheticPointer(); // the move below reaches every listener as a mouse movement
        warpX = px * w.getScreenWidth() / (double) w.getGuiScaledWidth();
        warpY = py * w.getScreenHeight() / (double) w.getGuiScaledHeight();
        GLFW.glfwSetCursorPos(w.getWindow(), warpX, warpY);
    }

    private static Boolean wayland;

    private static boolean wayland() {
        if (wayland == null) {
            try {
                // glfwGetPlatform is GLFW 3.4 (LWJGL 3.3.3+): looked up by name so an older LWJGL (1.20.1 ships 3.3.1) still compiles
                wayland = (int) GLFW.class.getMethod("glfwGetPlatform").invoke(null) == 0x00060004; // GLFW_PLATFORM_WAYLAND
            } catch (Throwable t) { // an older GLFW without the call
                wayland = false;
            }
        }
        return wayland;
    }

    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
}
