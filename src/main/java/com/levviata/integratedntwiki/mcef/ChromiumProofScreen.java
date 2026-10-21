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
    private static final int MARGIN = 10, GRIP = 10, MIN_SIZE = 100;
    private static final int ERROR_COLOR = 0xFFFF5555;

    /** Ctrl+Shift+F1..F9 load these through the browser to prove the boundary; all but the first must be blocked. */
    private static final String[] BOUNDARY_TESTS = {
            "https://nucleartech.wiki/wiki/Main_Page",
            "https://example.com/",
            "file:///C:/Windows/win.ini",
            "http://localhost:8080/",
            "https://nucleartech.wiki.example.com/",
            "https://example.com/nucleartech.wiki",
            "https://nucleartech.wiki@example.com/",
            "ftp://nucleartech.wiki/",
            "data:text/html,<h1>not allowed</h1>"
    };

    private final Screen parent;
    private MCEFBrowser browser;
    private BrowserInput input;
    private int pixelWidth, pixelHeight;
    // The browser frame in GUI units: drag its bottom-right corner to resize (exercises MCEFBrowser.resize).
    private int frameW, frameH;
    private boolean resizing;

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
        if (frameW == 0) {
            frameW = width - 2 * MARGIN;
            frameH = height - 2 * MARGIN;
        }
        frameW = Math.max(MIN_SIZE, Math.min(frameW, width - MARGIN));
        frameH = Math.max(MIN_SIZE, Math.min(frameH, height - MARGIN));
    }

    private boolean inFrame(double x, double y) {
        return x >= MARGIN && x < MARGIN + frameW && y >= MARGIN && y < MARGIN + frameH;
    }

    private boolean inGrip(double x, double y) {
        return x >= MARGIN + frameW - GRIP && x < MARGIN + frameW && y >= MARGIN + frameH - GRIP && y < MARGIN + frameH;
    }

    private float scale() {
        return (float) minecraft.getWindow().getGuiScale();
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

        int w = Math.round(frameW * scale()), h = Math.round(frameH * scale());
        if (browser == null) {
            browser = MCEF.createBrowser(URL, false, w, h);
            input = new BrowserInput(browser);
        } else if (w != pixelWidth || h != pixelHeight) {
            browser.resize(w, h);
        }
        pixelWidth = w;
        pixelHeight = h;
        input.setViewport(MARGIN, MARGIN, frameW, frameH, scale());
        input.updateWindowFocus();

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
        g.fill(MARGIN + frameW - GRIP, MARGIN + frameH - GRIP, MARGIN + frameW, MARGIN + frameH, 0xAAFFFFFF);
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (input != null) input.mouseMoved(x, y);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (inGrip(event.x(), event.y())) { // the resize handle belongs to Minecraft, not to the page
            resizing = true;
            return true;
        }
        if (input != null && !input.mousePressed(event.x(), event.y(), event.button(), doubleClick) && !inFrame(event.x(), event.y()))
            input.focusMinecraft(); // clicked outside the page: keyboard goes back to Minecraft
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (resizing) {
            resizing = false;
            return true;
        }
        if (input != null) input.mouseReleased(event.x(), event.y(), event.button());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (resizing) {
            frameW = Math.max(MIN_SIZE, Math.min((int) event.x() - MARGIN, width - MARGIN));
            frameH = Math.max(MIN_SIZE, Math.min((int) event.y() - MARGIN, height - MARGIN));
            return true;
        }
        if (input != null) input.mouseDragged(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (input != null) input.mouseScrolled(x, y, scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        // Test hooks (Ctrl+Shift+F1..F9) and Esc belong to this screen and are never sent to the page.
        int mods = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT;
        int test = key - GLFW.GLFW_KEY_F1;
        if (browser != null && (event.modifiers() & mods) == mods && test >= 0 && test < BOUNDARY_TESTS.length) {
            browser.loadURL(BOUNDARY_TESTS[test]);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return input != null && input.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return input != null && input.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return input != null && input.charTyped(event);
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
            input = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
