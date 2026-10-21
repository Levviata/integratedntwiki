package com.levviata.integratedntwiki.mcef;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Phase 1 proof screen: nothing but a Chromium page drawn inside Minecraft, with raw input forwarded.
 * Replaced by the real WikiScreen in later phases. Esc closes it.
 */
public final class ChromiumProofScreen extends Screen {
    private static final String URL = "https://nucleartech.wiki/";
    private static final int MARGIN = 10;
    private static final int ERROR_COLOR = 0xFFFF5555;

    private final Screen parent;
    private MCEFBrowser browser;
    private int pixelWidth, pixelHeight;

    private ChromiumProofScreen(Screen parent) {
        super(Component.translatable("integratedntwiki.title"));
        this.parent = parent;
    }

    public static void open(net.minecraft.client.Minecraft minecraft) {
        minecraft.gui.setScreen(new ChromiumProofScreen(minecraft.gui.screen()));
    }

    @Override
    protected void init() {
        MCEF.prepare();
    }

    private float scale() {
        return (float) minecraft.getWindow().getGuiScale();
    }

    /** GUI coordinate -> browser pixel coordinate. */
    private int px(double gui) {
        return (int) Math.round((gui - MARGIN) * scale());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        if (MCEF.state() == MCEF.State.FAILED) {
            g.centeredText(font, Component.translatable("integratedntwiki.chromium.failed"), width / 2, height / 2, ERROR_COLOR);
            return;
        }
        if (MCEF.state() == MCEF.State.DOWNLOADING) {
            MCEFDownloadListener d = MCEFDownloadListener.INSTANCE;
            g.centeredText(font, Component.translatable("integratedntwiki.chromium.downloading",
                    String.valueOf(d.getTask()), Math.round(d.getProgress() * 100)), width / 2, height / 2, 0xFFFFFFFF);
            return;
        }
        if (!MCEF.initialize()) return;

        int w = Math.round((width - 2 * MARGIN) * scale()), h = Math.round((height - 2 * MARGIN) * scale());
        if (browser == null) {
            browser = MCEF.createBrowser(URL, false, w, h);
            browser.setFocus(true);
        } else if (w != pixelWidth || h != pixelHeight) {
            browser.resize(w, h);
        }
        pixelWidth = w;
        pixelHeight = h;

        MCEF.pump();
        Identifier texture = browser.getRenderer().getTexture();
        if (texture == null) return;
        // The texture is in physical pixels; draw it 1:1 by undoing the GUI scale.
        float scale = scale();
        g.pose().pushMatrix();
        g.pose().scale(1F / scale, 1F / scale);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, Math.round(MARGIN * scale), Math.round(MARGIN * scale),
                0F, 0F, browser.getRenderer().getWidth(), browser.getRenderer().getHeight(),
                browser.getRenderer().getWidth(), browser.getRenderer().getHeight());
        g.pose().popMatrix();
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (browser != null) browser.sendMouseMove(px(x), px(y));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (browser != null) {
            browser.setFocus(true);
            browser.sendMousePress(px(event.x()), px(event.y()), event.button());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (browser != null) browser.sendMouseRelease(px(event.x()), px(event.y()), event.button());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (browser != null) browser.sendMouseMove(px(event.x()), px(event.y()));
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (browser != null) browser.sendMouseWheel(px(x), px(y), scrollY, 0);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (browser != null) browser.sendKeyPress(event.key(), event.scancode(), event.modifiers());
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (browser != null) browser.sendKeyRelease(event.key(), event.scancode(), event.modifiers());
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (browser != null) for (char c : Character.toChars(event.codepoint())) browser.sendKeyTyped(c, 0);
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /** Runs whenever the screen is replaced or closed: the browser must never outlive its screen. */
    @Override
    public void removed() {
        if (browser != null) {
            browser.setFocus(false);
            browser.close();
            browser = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
