package com.levviata.integratedntwiki.compat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import com.levviata.integratedntwiki.compat.sdl.GLFW;
import com.levviata.integratedntwiki.compat.sdl.SdlBackend;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Base class of the shared screens on Cleanroom 1.12.2 (named like the 26.x class they extend). It declares the 26.x-shaped
 * hooks the shared screens override ({@code init}, {@code extractRenderState(GuiGraphicsExtractor, ...)}, {@code mouseClicked(MouseButtonEvent, boolean)},
 * {@code keyPressed(KeyEvent)}, {@code charTyped(CharacterEvent)}, {@code mouseMoved}, {@code removed}, {@code onClose}, {@code isPauseScreen}) and
 * routes 1.12.2's polled input ({@link GuiScreen#handleMouseInput}, {@link GuiScreen#handleKeyboardInput}) into them, so the shared screen
 * code runs unchanged. Mouse positions are GUI units, keys are GLFW key codes (see {@link GLFW}).
 * <p>
 * Input comes from Cleanroom's SDL 3 window through the two channels 1.12.2 has: the LWJGL 2-shaped event queues Cleanroom fills from its
 * SDL pump ({@code handleMouseInput} / {@code handleKeyboardInput}), and Cleanroom's SDL event bus for what those queues cannot carry
 * (the horizontal wheel, see {@link SdlBackend#listenForHorizontalWheel}). Modifiers are SDL's. No second SDL event loop runs here.
 * <p>
 * Limits: mouse events carry no modifiers of their own (SDL's keyboard state is read when the event is handled), no double-click flag
 * (the shared {@code ClickCounter} counts clicks itself).
 */
public abstract class Screen extends GuiScreen {
    protected Minecraft minecraft = Minecraft.getInstance();
    protected Font font;
    protected final Component title;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private AbstractWidget focused;
    private int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE, heldButton = -1;

    protected Screen(Component title) {
        this.title = title;
    }

    // ---- 26.x-shaped hooks ------------------------------------------------------------------------------------------

    protected void init() {}

    public void removed() {}

    public void onClose() {
        minecraft.gui.setScreen(null);
    }

    public boolean isPauseScreen() {
        return true;
    }

    protected <T extends AbstractWidget> T addRenderableWidget(T widget) {
        widgets.add(widget);
        return widget;
    }

    public void setFocused(AbstractWidget widget) {
        if (focused != null) focused.setFocused(false);
        focused = widget;
        if (widget != null) widget.setFocused(true);
    }

    public AbstractWidget getFocused() {
        return focused;
    }

    /** Draws the screen. Default: the widgets. */
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        for (AbstractWidget w : widgets) w.render(g, mouseX, mouseY, partialTick);
    }

    /**
     * 26.x: draws the dimmed background. Here too: 1.12.2 redraws nothing behind a screen opened over the title screen (no world is
     * rendered there), so without a background every frame was drawn over the previous one (a hall of mirrors that grew as the shell
     * moved or resized). Over a world this is the usual dimming gradient.
     */
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
    }

    public void mouseMoved(double mouseX, double mouseY) {}

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = widgets.size() - 1; i >= 0; i--) {
            AbstractWidget w = widgets.get(i);
            if (w.visible && w.mouseClicked(event.x(), event.y(), event.button())) {
                setFocused(w.isFocusable() ? w : null);
                return true;
            }
        }
        setFocused(null);
        return false;
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return false;
    }

    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return false;
    }

    public boolean keyPressed(KeyEvent event) {
        if (focused != null && focused.keyPressed(event)) return true;
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return false;
    }

    public boolean keyReleased(KeyEvent event) {
        return false;
    }

    public boolean charTyped(CharacterEvent event) {
        return focused != null && focused.charTyped(event);
    }

    // ---- 1.12.2 entry points, routed into the hooks above ---------------------------------------------------------

    @Override
    public final void initGui() {
        minecraft = Minecraft.getInstance();
        font = minecraft.font();
        SdlBackend.listenForHorizontalWheel();
        SdlBackend.discardHorizontalScroll();
        widgets.clear();
        focused = null;
        Keyboard.enableRepeatEvents(true);
        init();
    }

    @Override
    public final void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        removed();
    }

    @Override
    public final boolean doesGuiPauseGame() {
        return isPauseScreen();
    }

    @Override
    public final void drawScreen(int mouseX, int mouseY, float partialTicks) {
        double sideways = SdlBackend.takeHorizontalScroll();
        if (sideways != 0.0) mouseScrolled(mouseX, mouseY, sideways, 0.0);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor();
        extractBackground(g, mouseX, mouseY, partialTicks);
        extractRenderState(g, mouseX, mouseY, partialTicks);
    }

    @Override
    public final void handleMouseInput() throws IOException {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        int button = Mouse.getEventButton();
        int wheel = Mouse.getEventDWheel();
        int mods = GLFW.heldModifiers();
        GLFW.inputSeen();
        if (button >= 0 || wheel != 0) {
            com.levviata.integratedntwiki.WikiLog.debug("1.12.2 mouse event: button={} down={} wheel={} gui=({},{}) screen={}x{} display={}x{}",
                    button, Mouse.getEventButtonState(), wheel, x, y, width, height, mc.displayWidth, mc.displayHeight);
        }
        if (x != lastX || y != lastY) {
            int dx = lastX == Integer.MIN_VALUE ? 0 : x - lastX, dy = lastY == Integer.MIN_VALUE ? 0 : y - lastY;
            lastX = x;
            lastY = y;
            mouseMoved(x, y);
            if (heldButton >= 0 && button < 0) mouseDragged(new MouseButtonEvent(x, y, heldButton, mods), dx, dy);
        }
        if (button >= 0) {
            if (Mouse.getEventButtonState()) {
                heldButton = button;
                mouseClicked(new MouseButtonEvent(x, y, button, mods), false);
            } else {
                if (heldButton == button) heldButton = -1;
                mouseReleased(new MouseButtonEvent(x, y, button, mods));
            }
        }
        if (wheel != 0) mouseScrolled(x, y, 0.0, wheel / 120.0);
    }

    @Override
    public final void handleKeyboardInput() throws IOException {
        GLFW.inputSeen();
        int lwjgl = Keyboard.getEventKey();
        char ch = Keyboard.getEventCharacter();
        int key = GLFW.fromLwjgl(lwjgl), mods = GLFW.heldModifiers();
        if (Keyboard.getEventKeyState()) {
            if (key != -1 || lwjgl != 0) keyPressed(new KeyEvent(key, lwjgl, mods));
            if (ch >= 32 && ch != 127) charTyped(new CharacterEvent(ch, mods));
        } else if (lwjgl != 0) {
            keyReleased(new KeyEvent(key, lwjgl, mods));
        }
    }

    /** The shared code's view of any screen: ours as they are, anything else wrapped (null stays null). */
    public static Screen wrap(GuiScreen screen) {
        if (screen == null) return null;
        return screen instanceof Screen s ? s : Foreign.of(screen);
    }

    // ---- other screens, handed out by Minecraft.gui.screen() --------------------------------------------------------

    /** A vanilla (or another mod's) screen seen through the shared code's {@code Screen} type; never displayed itself. */
    public static final class Foreign extends Screen {
        private static final Map<GuiScreen, Foreign> CACHE = new IdentityHashMap<>();
        private final GuiScreen inner;

        private Foreign(GuiScreen inner) {
            super(Component.empty());
            this.inner = inner;
        }

        static synchronized Foreign of(GuiScreen inner) {
            if (CACHE.size() > 16) CACHE.clear();
            return CACHE.computeIfAbsent(inner, Foreign::new);
        }

        public GuiScreen inner() {
            return inner;
        }
    }
}
