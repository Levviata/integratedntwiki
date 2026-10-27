package com.levviata.integratedntwiki.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Base class of the shared screens on 1.20.1. The NeoForge 26.2 screens override 26.x-shaped methods
 * ({@code extractRenderState(GuiGraphicsExtractor, ...)}, {@code mouseClicked(MouseButtonEvent, boolean)},
 * {@code keyPressed(KeyEvent)}, ...). This class declares exactly those methods (default behaviour = the vanilla super call)
 * and routes the 1.20.1 vanilla entry points into them, so the shared screen code runs unchanged.
 * <p>
 * Known 1.20.1 limits: the horizontal wheel is never delivered (vanilla 1.20.1 passes only the vertical delta, so
 * {@code scrollX} is always 0), mouse callbacks carry no modifiers (read from the keyboard instead), and there is no
 * "double click" flag (always false; the shared {@code ClickCounter} counts clicks itself).
 */
public abstract class ScreenBridge extends Screen {
    protected ScreenBridge(Component title) {
        super(title);
    }

    // ---- 26.x-shaped hooks: what the shared screens override ----------------------------------------------------------

    /**
     * 26.x: draws the screen. Default: the background (as 26.x's {@code extractRenderState} does through {@code extractBackground}), then
     * vanilla widget rendering. 1.20.1's {@code Screen.render} draws no background itself, and with none a screen opened over the title
     * screen was drawn over the previous frame again and again (a hall of mirrors that grew as the shell moved; the same thing 1.12.2
     * and 1.7.10 had until their {@code Screen} drew {@code drawDefaultBackground}).
     */
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        extractBackground(g, mouseX, mouseY, partialTick);
        super.render(g.graphics(), mouseX, mouseY, partialTick);
    }

    /** 26.x: draws the background: vanilla's dimmed world, or the dirt texture when there is no world. */
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g.graphics());
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    public boolean keyReleased(KeyEvent event) {
        return super.keyReleased(event.key(), event.scancode(), event.modifiers());
    }

    public boolean charTyped(CharacterEvent event) {
        return super.charTyped((char) event.codepoint(), event.modifiers());
    }

    /** Renders another (vanilla) screen underneath, as the shared overlay code does with its parent. */
    public static void renderParent(Screen parent, GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        parent.render(g.graphics(), mouseX, mouseY, partialTick);
    }

    // ---- 1.20.1 vanilla entry points, routed into the hooks above -----------------------------------------------------

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        extractRenderState(new GuiGraphicsExtractor(graphics), mouseX, mouseY, partialTick);
    }

    @Override
    public final boolean mouseClicked(double x, double y, int button) {
        return mouseClicked(new MouseButtonEvent(x, y, button, MouseButtonEvent.heldModifiers()), false);
    }

    @Override
    public final boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(new MouseButtonEvent(x, y, button, MouseButtonEvent.heldModifiers()));
    }

    @Override
    public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return mouseDragged(new MouseButtonEvent(x, y, button, MouseButtonEvent.heldModifiers()), dx, dy);
    }

    @Override
    public final boolean mouseScrolled(double x, double y, double delta) {
        return mouseScrolled(x, y, 0.0, delta);
    }

    @Override
    public final boolean keyPressed(int key, int scancode, int modifiers) {
        return keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    @Override
    public final boolean keyReleased(int key, int scancode, int modifiers) {
        return keyReleased(new KeyEvent(key, scancode, modifiers));
    }

    @Override
    public final boolean charTyped(char character, int modifiers) {
        return charTyped(new CharacterEvent(character, modifiers));
    }
}
