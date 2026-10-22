package com.levviata.integratedntwiki.mcef;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Routes Minecraft input to one {@link MCEFBrowser} and makes keyboard ownership explicit.
 * <pre>
 *   Owner.BROWSER   (page, form field or address bar focused) -> Chromium gets keys and text; Minecraft does not.
 *   Owner.MINECRAFT (a Minecraft shell widget focused)        -> keys/text are NOT consumed here, the screen handles them.
 * </pre>
 * Mouse events are owned by whatever is under the cursor: inside the view they go to Chromium, elsewhere the
 * screen's own widgets get them. A key or button event is never delivered to both sides.
 * All coordinates are Minecraft GUI units; the view is placed with {@link #setViewport}.
 */
public final class BrowserInput {
    public enum Owner { BROWSER, MINECRAFT }

    /** GLFW buttons 0..2 (left, right, middle) are forwarded; extra buttons (3, 4) are handled by the shell, not Chromium. */
    private static final int MAX_FORWARDED_BUTTON = GLFW.GLFW_MOUSE_BUTTON_MIDDLE;

    private final MCEFBrowser browser;
    private Owner owner = Owner.BROWSER;
    private boolean windowFocused = true;
    private int viewX, viewY, viewWidth, viewHeight;
    private float scale = 1F;
    private int modifiers; // GLFW modifier bits from the latest key event
    private final ClickCounter clicks = new ClickCounter();
    /** Click count sent with each button's press, repeated on its release (indexed by GLFW button 0..2). */
    private final int[] pressCount = {1, 1, 1};

    public BrowserInput(MCEFBrowser browser) {
        this.browser = browser;
        applyFocus();
    }

    /** Where the browser is drawn, in GUI units, and the GUI scale (browser pixels per GUI unit). */
    public void setViewport(int x, int y, int width, int height, float guiScale) {
        viewX = x;
        viewY = y;
        viewWidth = width;
        viewHeight = height;
        scale = guiScale;
    }

    public boolean inView(double x, double y) {
        return x >= viewX && x < viewX + viewWidth && y >= viewY && y < viewY + viewHeight;
    }

    public Owner owner() {
        return owner;
    }

    public void focusBrowser() {
        owner = Owner.BROWSER;
        applyFocus();
    }

    public void focusMinecraft() {
        owner = Owner.MINECRAFT;
        applyFocus();
    }

    /** Call every frame: tells Chromium when the whole game window loses or regains OS focus (alt-tab). */
    public void updateWindowFocus() {
        boolean focused = GLFW.glfwGetWindowAttrib(GLFW.glfwGetCurrentContext(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
        if (focused != windowFocused) {
            windowFocused = focused;
            applyFocus();
        }
    }

    private void applyFocus() {
        browser.setFocus(owner == Owner.BROWSER && windowFocused);
    }

    private int pixelX(double gui) {
        return (int) Math.round((gui - viewX) * scale);
    }

    private int pixelY(double gui) {
        return (int) Math.round((gui - viewY) * scale);
    }

    // ---- mouse

    public void mouseMoved(double x, double y) {
        browser.sendMouseMove(pixelX(x), pixelY(y), modifiers);
    }

    /**
     * @param doubleClick Minecraft's own double-click flag; Chromium needs a real click count, see {@link ClickCounter}
     * @return true if Chromium took the click (it was inside the view, on a forwarded button)
     */
    public boolean mousePressed(double x, double y, int button, boolean doubleClick, int eventModifiers) {
        if (!inView(x, y) || button > MAX_FORWARDED_BUTTON) return false;
        modifiers = eventModifiers;
        focusBrowser();
        int px = pixelX(x), py = pixelY(y);
        int count = clicks.press(button, px, py, System.nanoTime(), doubleClick);
        pressCount[button] = count;
        browser.sendMousePress(px, py, button, count, modifiers);
        return true;
    }

    /** Releases are always forwarded, even outside the view, so a button can never stay stuck down in the page. */
    public boolean mouseReleased(double x, double y, int button, int eventModifiers) {
        if (button > MAX_FORWARDED_BUTTON) return false;
        modifiers = eventModifiers;
        browser.sendMouseRelease(pixelX(x), pixelY(y), button, pressCount[button], modifiers);
        return true;
    }

    /** The pointer left the view with no button held: clear hover state in the page. */
    public void mouseLeftView(double x, double y) {
        browser.sendMouseExit(pixelX(x), pixelY(y));
    }

    public boolean buttonsDown() {
        return browser.hasButtonsDown();
    }

    /** Dragging continues outside the view (text selection, scrollbar thumbs keep following the pointer). */
    public void mouseDragged(double x, double y, int eventModifiers) {
        modifiers = eventModifiers;
        browser.sendMouseMove(pixelX(x), pixelY(y), modifiers);
    }

    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (!inView(x, y)) return false;
        if (scrollX != 0 && scrollY == 0) browser.sendMouseWheel(pixelX(x), pixelY(y), scrollX, modifiers | org.cef.misc.EventFlags.EVENTFLAG_SHIFT_DOWN);
        else browser.sendMouseWheel(pixelX(x), pixelY(y), scrollY, modifiers);
        return true;
    }

    // ---- keyboard and text (only while the browser owns the keyboard)

    public boolean keyPressed(KeyEvent event) {
        modifiers = event.modifiers();
        if (owner != Owner.BROWSER) return false;
        browser.sendKeyPress(event.key(), event.scancode(), event.modifiers());
        return true;
    }

    public boolean keyReleased(KeyEvent event) {
        modifiers = event.modifiers();
        if (owner != Owner.BROWSER) return false;
        browser.sendKeyRelease(event.key(), event.scancode(), event.modifiers());
        return true;
    }

    /**
     * Text input arrives as Unicode code points, separate from key presses, so dead keys, AltGr and non-ASCII
     * layouts type real characters. Modifiers are deliberately not attached: on Windows AltGr is reported as
     * Ctrl+Alt, and Chromium would then treat the character as a shortcut instead of inserting it.
     */
    public boolean charTyped(CharacterEvent event) {
        if (owner != Owner.BROWSER) return false;
        for (char c : Character.toChars(event.codepoint())) browser.sendKeyTyped(c, 0);
        return true;
    }
}
