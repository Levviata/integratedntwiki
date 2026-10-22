package com.levviata.integratedntwiki.mcef;

import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.shell.BrowserSession;
import com.levviata.integratedntwiki.shell.BrowserTab;
import com.levviata.integratedntwiki.shell.Favicons;
import com.levviata.integratedntwiki.shell.Icons;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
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
 * The integrated browser window: a Minecraft-drawn shell (frame, tabs, window and navigation buttons) around Chromium's view.
 * Chromium still renders the page and owns everything inside it; this screen only owns the shell, and routes the mouse to
 * whichever side is under the pointer. Tabs and the window rectangle live in {@link BrowserSession}, so Esc / the minimize
 * button only close this screen, while the close button ends the session.
 * (Still named ChromiumProofScreen: the legacy WikiScreen keeps serving the H key until the NTM integration phase.)
 */
public final class ChromiumProofScreen extends Screen {
    private static final int BG = 0xFF202020, EDGE = 0xFF5A5A5A, TAB_BAR_BG = 0xFF171717,
            TAB_ACTIVE = 0xFF3A3A3A, TAB_IDLE = 0xFF262626, TAB_HOVER = 0xFF303030, TOOLBAR_BG = 0xFF3A3A3A,
            BUTTON_HOVER = 0xFF555555, BUTTON_PRESSED = 0xFF6E6E6E, CLOSE_HOVER = 0xFFB02020, PAGE_BASE = 0xFF101010,
            TEXT = 0xFFE6E6E6, TEXT_DIM = 0xFF808080, ACCENT = 0xFF4FA0FF, ERROR_COLOR = 0xFFFF5555;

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

    private enum Drag { NONE, MOVE, RIGHT, BOTTOM, CORNER }

    private final Screen parent;
    private BrowserSession session;
    private boolean shown, disposed, overContent;
    private Drag drag = Drag.NONE;
    private int grabX, grabY;
    /** The shell control the left button went down on; it only fires if the button is released on the same control. */
    private Hit pressed;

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
        session = BrowserSession.get();
        session.place(width, height);
        if (!shown) {
            shown = true;
            session.onScreenShown();
        }
    }

    private float scale() {
        return (float) minecraft.getWindow().getGuiScale();
    }

    private int pixels(int guiUnits) {
        return Math.round(guiUnits * scale());
    }

    // ---- drawing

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
        session.ensureHandlers();

        Rect content = session.layout().content();
        int pw = pixels(content.w()), ph = pixels(content.h());
        session.ensureFirstTab(pw, ph);
        session.openPending(pw, ph);
        BrowserTab tab = session.active();
        if (tab == null) return;
        tab.resizeIfNeeded(pw, ph);
        tab.input().setViewport(content.x(), content.y(), content.w(), content.h(), scale());
        tab.input().updateWindowFocus();

        MCEF.pump();
        drawShell(g, session.layout(), tab, mouseX, mouseY);
    }

    private void drawShell(GuiGraphicsExtractor g, ShellLayout layout, BrowserTab active, int mouseX, int mouseY) {
        Hit hover = drag == Drag.NONE ? layout.hit(mouseX, mouseY, session.activeIndex()) : Hit.NONE;
        Rect win = layout.window();
        g.fill(win.x(), win.y(), win.right(), win.bottom(), EDGE);
        g.fill(win.x() + 1, win.y() + 1, win.right() - 1, win.bottom() - 1, BG);

        // tab bar
        Rect bar = layout.tabBar();
        g.fill(bar.x(), bar.y(), bar.right(), bar.bottom(), TAB_BAR_BG);
        for (int i = 0; i < session.tabCount(); i++) drawTab(g, layout, i, hover);
        button(g, layout.newTabButton(), hover.part() == Part.NEW_TAB, Part.NEW_TAB, true, Icons.PLUS, false);
        button(g, layout.minimizeButton(), hover.part() == Part.MINIMIZE, Part.MINIMIZE, true, Icons.MINIMIZE, false);
        button(g, layout.closeButton(), hover.part() == Part.CLOSE, Part.CLOSE, true, Icons.CLOSE, true);

        // toolbar
        Rect tool = layout.toolbar();
        g.fill(tool.x(), tool.y(), tool.right(), tool.bottom(), TOOLBAR_BG);
        button(g, layout.back(), hover.part() == Part.BACK, Part.BACK, active.canGoBack(), Icons.BACK, false);
        button(g, layout.forward(), hover.part() == Part.FORWARD, Part.FORWARD, active.canGoForward(), Icons.FORWARD, false);
        button(g, layout.reload(), hover.part() == Part.RELOAD, Part.RELOAD, true, active.loading() ? Icons.CLOSE : Icons.RELOAD, false);
        Rect title = layout.title();
        g.text(font, fit(active.displayTitle(), title.w()), title.x(), title.y() + (title.h() - font.lineHeight) / 2, TEXT, false);
        if (active.loading()) { // indeterminate bar along the bottom of the toolbar
            int seg = Math.max(40, tool.w() / 4);
            int pos = (int) ((System.currentTimeMillis() % 1400) / 1400.0 * (tool.w() + seg)) - seg;
            int x0 = Math.max(tool.x(), tool.x() + pos), x1 = Math.min(tool.right(), tool.x() + pos + seg);
            if (x1 > x0) g.fill(x0, tool.bottom() - 2, x1, tool.bottom(), ACCENT);
        }

        // the Chromium view
        Rect c = layout.content();
        g.fill(c.x(), c.y(), c.right(), c.bottom(), PAGE_BASE);
        Identifier texture = active.browser().getRenderer().getTexture();
        if (texture != null) {
            float scale = scale();
            MCEFRenderer r = active.browser().getRenderer();
            g.enableScissor(c.x(), c.y(), c.right(), c.bottom());
            g.pose().pushMatrix();
            g.pose().scale(1F / scale, 1F / scale);
            g.blit(RenderPipelines.GUI_TEXTURED, texture, Math.round(c.x() * scale), Math.round(c.y() * scale),
                    0F, 0F, r.getWidth(), r.getHeight(), r.getWidth(), r.getHeight());
            g.pose().popMatrix();
            g.disableScissor();
        }

        // resize grip in the frame corner
        int rx = win.right(), by = win.bottom();
        g.fill(rx - 3, by - 3, rx - 1, by - 1, TEXT_DIM);
        g.fill(rx - 6, by - 3, rx - 4, by - 1, TEXT_DIM);
        g.fill(rx - 3, by - 6, rx - 1, by - 4, TEXT_DIM);
    }

    private void drawTab(GuiGraphicsExtractor g, ShellLayout layout, int i, Hit hover) {
        BrowserTab tab = session.tab(i);
        Rect t = layout.tab(i);
        boolean isActive = i == session.activeIndex();
        boolean hovered = hover.index() == i && (hover.part() == Part.TAB || hover.part() == Part.TAB_CLOSE);
        g.fill(t.x(), t.y(), t.right(), t.bottom(), isActive ? TAB_ACTIVE : hovered ? TAB_HOVER : TAB_IDLE);
        if (tab.loading()) g.fill(t.x(), t.bottom() - 2, t.right(), t.bottom(), ACCENT);

        int textX = t.x() + 5;
        Identifier icon = Favicons.texture(tab.icon());
        if (icon != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, icon, t.x() + 4, t.y() + 1, 0F, 0F, 16, 16, 16, 16);
            textX = t.x() + 4 + 16 + 4;
        }
        boolean closeShown = layout.tabCloseVisible(i, session.activeIndex());
        int textRight = closeShown ? layout.tabClose(i).x() - 2 : t.right() - 4;
        if (textRight - textX > 8) g.text(font, fit(tab.displayTitle(), textRight - textX), textX, t.y() + (t.h() - font.lineHeight) / 2, TEXT, false);
        if (closeShown) {
            Rect cr = layout.tabClose(i);
            boolean over = hover.part() == Part.TAB_CLOSE && hover.index() == i;
            if (over) g.fill(cr.x(), cr.y(), cr.right(), cr.bottom(), pressed != null && pressed.equals(hover) ? BUTTON_PRESSED : BUTTON_HOVER);
            Icons.drawCentered(g, Icons.CLOSE, cr.x(), cr.y(), cr.w(), cr.h(), over ? TEXT : TEXT_DIM);
        }
    }

    private void button(GuiGraphicsExtractor g, Rect r, boolean hovered, Part part, boolean enabled, String[] glyph, boolean danger) {
        if (enabled && hovered) {
            boolean down = pressed != null && pressed.part() == part;
            g.fill(r.x(), r.y(), r.right(), r.bottom(), down ? BUTTON_PRESSED : danger ? CLOSE_HOVER : BUTTON_HOVER);
        }
        Icons.drawCentered(g, glyph, r.x(), r.y(), r.w(), r.h(), enabled ? TEXT : 0xFF555555);
    }

    /** Shortens text with "..." so it fits in {@code maxWidth} GUI units. */
    private String fit(String text, int maxWidth) {
        if (maxWidth <= 0) return "";
        if (font.width(text) <= maxWidth) return text;
        String ellipsis = "...";
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end)) + font.width(ellipsis) > maxWidth) end--;
        return text.substring(0, end).stripTrailing() + ellipsis;
    }

    // ---- mouse: the shell and Chromium share the screen, whatever is under the pointer gets the event

    @Override
    public void mouseMoved(double x, double y) {
        BrowserTab tab = session.active();
        if (tab == null || drag != Drag.NONE) return;
        boolean inContent = session.layout().hit(x, y, session.activeIndex()).part() == Part.CONTENT;
        BrowserInput input = tab.input();
        if (inContent) {
            if (!overContent) { // re-entering: Chromium only re-sends its cursor when it changes
                overContent = true;
                tab.browser().restoreCursor();
            }
            input.mouseMoved(x, y);
        } else if (overContent) {
            if (input.buttonsDown()) { // a drag that left the view keeps following the pointer
                input.mouseMoved(x, y);
            } else {
                overContent = false;
                input.mouseLeftView(x, y);
                tab.browser().getCursorChangeListener().onCursorChange(0); // arrow over the shell
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        BrowserTab tab = session.active();
        if (tab == null) return true;
        double x = event.x(), y = event.y();
        int button = event.button();
        Hit hit = session.layout().hit(x, y, session.activeIndex());
        if (hit.part() == Part.CONTENT) {
            tab.input().mousePressed(x, y, button, doubleClick);
            return true;
        }
        tab.input().focusMinecraft(); // clicking anything that is not the page takes the keyboard from it
        if (hit.part() == Part.NONE) return true;
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pressed = hit;
            switch (hit.part()) {
                case DRAG -> {
                    drag = Drag.MOVE;
                    grabX = (int) x - session.windowX();
                    grabY = (int) y - session.windowY();
                }
                case EDGE_RIGHT -> drag = Drag.RIGHT;
                case EDGE_BOTTOM -> drag = Drag.BOTTOM;
                case CORNER -> drag = Drag.CORNER;
                default -> { }
            }
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE && hit.part() == Part.TAB) {
            closeTabAt(hit.index());
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && (pressed != null || drag != Drag.NONE)) {
            Hit down = pressed;
            pressed = null;
            drag = Drag.NONE;
            // a button fires only when released over the control it was pressed on
            if (down != null && down.equals(session.layout().hit(event.x(), event.y(), session.activeIndex()))) activate(down);
            return true;
        }
        BrowserTab tab = session.active();
        if (tab != null) tab.input().mouseReleased(event.x(), event.y(), event.button());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        switch (drag) {
            case MOVE -> session.moveTo((int) event.x() - grabX, (int) event.y() - grabY, width, height);
            case RIGHT -> session.resizeTo((int) event.x() - session.windowX() + 1, session.windowH(), width, height);
            case BOTTOM -> session.resizeTo(session.windowW(), (int) event.y() - session.windowY() + 1, width, height);
            case CORNER -> session.resizeTo((int) event.x() - session.windowX() + 1, (int) event.y() - session.windowY() + 1, width, height);
            case NONE -> {
                BrowserTab tab = session.active();
                if (pressed == null && tab != null) tab.input().mouseDragged(event.x(), event.y());
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        BrowserTab tab = session.active();
        if (tab != null) tab.input().mouseScrolled(x, y, scrollY);
        return true;
    }

    // ---- shell actions

    private void activate(Hit hit) {
        BrowserTab tab = session.active();
        switch (hit.part()) {
            case TAB -> session.select(hit.index());
            case TAB_CLOSE -> closeTabAt(hit.index());
            case NEW_TAB -> {
                Rect c = session.layout().content();
                session.openTab(WikiUrls.HOME_URL, true, pixels(c.w()), pixels(c.h()));
            }
            case MINIMIZE -> onClose();
            case CLOSE -> closeWindow();
            case BACK -> {
                if (tab != null && tab.canGoBack()) tab.browser().goBack();
            }
            case FORWARD -> {
                if (tab != null && tab.canGoForward()) tab.browser().goForward();
            }
            case RELOAD -> {
                if (tab != null) {
                    if (tab.loading()) tab.browser().stopLoad();
                    else tab.browser().reload();
                }
            }
            default -> { }
        }
    }

    private void closeTabAt(int index) {
        if (session.closeTab(index)) closeWindow();
    }

    /** Close button / last tab closed: the session ends and every Chromium browser is released. */
    private void closeWindow() {
        disposed = true;
        session.dispose();
        onClose();
    }

    // ---- keyboard

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        BrowserTab tab = session.active();
        // Test hooks (Ctrl+Shift+F1..F9) and Esc belong to this screen and are never sent to the page.
        int mods = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT;
        int test = key - GLFW.GLFW_KEY_F1;
        if (tab != null && (event.modifiers() & mods) == mods && test >= 0 && test < BOUNDARY_TESTS.length) {
            tab.browser().loadURL(BOUNDARY_TESTS[test]);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose(); // minimize: the tabs stay alive in the session
            return true;
        }
        return tab != null && tab.input().keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        BrowserTab tab = session.active();
        return tab != null && tab.input().keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        BrowserTab tab = session.active();
        return tab != null && tab.input().charTyped(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /** Runs whenever the screen is replaced or closed. The browsers stay in the session unless it was disposed. */
    @Override
    public void removed() {
        if (!disposed) session.onScreenHidden();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
