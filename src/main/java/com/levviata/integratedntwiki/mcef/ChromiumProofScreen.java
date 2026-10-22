package com.levviata.integratedntwiki.mcef;

import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.shell.BrowserSession;
import com.levviata.integratedntwiki.shell.BrowserTab;
import com.levviata.integratedntwiki.shell.Favicons;
import com.levviata.integratedntwiki.shell.Icons;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import com.levviata.integratedntwiki.shell.ShellScale;
import com.levviata.integratedntwiki.shell.TextField;
import com.levviata.integratedntwiki.shell.UrlBarState;
import java.awt.Point;
import java.util.HashSet;
import java.util.Set;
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
 * <p>
 * Size: the shell is laid out in "shell units" of {@link ShellScale#unit} physical pixels each (setting {@code shellScale},
 * 0 = follow the GUI scale), independent of the Chromium page, whose size is the content rectangle in physical pixels.
 * All mouse coordinates are converted to shell units on entry; the shell is drawn under one pose scale.
 * (Still named ChromiumProofScreen: the legacy WikiScreen keeps serving the H key until the NTM integration phase.)
 */
public final class ChromiumProofScreen extends Screen {
    private static final int BG = 0xFF202020, EDGE = 0xFF5A5A5A, TAB_BAR_BG = 0xFF171717,
            TAB_ACTIVE = 0xFF3A3A3A, TAB_IDLE = 0xFF262626, TAB_HOVER = 0xFF303030, TOOLBAR_BG = 0xFF3A3A3A,
            BUTTON_HOVER = 0xFF555555, BUTTON_PRESSED = 0xFF6E6E6E, CLOSE_HOVER = 0xFFB02020, PAGE_BASE = 0xFF101010,
            TEXT = 0xFFE6E6E6, TEXT_DIM = 0xFF808080, ACCENT = 0xFF4FA0FF, ERROR_COLOR = 0xFFFF5555,
            FIELD_BG = 0xFF161616, SELECTION = 0xAA3A6EA5;
    private static final long STATUS_MILLIS = 4000, CARET_BLINK_MILLIS = 530, CHARS_AFTER_HOTKEY_IGNORED_MILLIS = 120;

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

    // URL bar (Phase 5). Visibility rules live in the session's UrlBarState; this is the editing side.
    private final TextField urlText = new TextField();
    private boolean urlFocused, urlDragging;
    /** The tab URL the field was last filled from; while the field is not being edited it follows the tab. */
    private String syncedUrl = "";
    private long caretBlinkStart, ignoreCharsUntil, statusUntil;
    private String status = "";

    // Chromium Find in Page is owned by the shell; the actual matching/highlighting remains CEF's.
    private final TextField findText = new TextField();
    private boolean findOpen;
    private final Set<Integer> consumedKeys = new HashSet<>();
    private int lastMouseX, lastMouseY;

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
        session.useUnit(unit());
        session.place(shellW(), shellH());
        if (!shown) {
            shown = true;
            session.onScreenShown();
        }
    }

    private double guiScale() {
        return minecraft.getWindow().getGuiScale();
    }

    /** Physical screen pixels per shell unit (the shell size setting). */
    private int unit() {
        return ShellScale.unit(WikiConfig.SHELL_SCALE.get(), guiScale());
    }

    private int shellW() {
        return ShellScale.extent(width, guiScale(), unit());
    }

    private int shellH() {
        return ShellScale.extent(height, guiScale(), unit());
    }

    private double toShell(double guiCoordinate) {
        return ShellScale.toShell(guiCoordinate, guiScale(), unit());
    }

    private Hit hitAt(double guiX, double guiY) {
        return session.layout().hit(toShell(guiX), toShell(guiY), session.activeIndex(), session.urlBar().visible());
    }

    /** The setting changed (Ctrl+scroll, or the config screen): keep the window's physical size and position. */
    private void syncUnit() {
        int unit = unit();
        if (unit == session.unit()) return;
        session.useUnit(unit);
        session.place(shellW(), shellH());
    }

    private TextField.Metrics metrics() {
        return (String text) -> font.width(text);
    }

    private static boolean ctrlDown() {
        long window = GLFW.glfwGetCurrentContext();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    private void adjustShellScale(int direction) {
        int next = ShellScale.step(unit(), direction);
        if (next == unit()) return;
        WikiConfig.SHELL_SCALE.set(next);
        WikiConfig.SHELL_SCALE.save();
    }

    private void showStatus(String message) {
        status = message;
        statusUntil = System.currentTimeMillis() + STATUS_MILLIS;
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

        syncUnit();
        int unit = session.unit();
        Rect content = session.layout().content();
        int pw = content.w() * unit, ph = content.h() * unit;
        session.ensureFirstTab(pw, ph);
        session.openPending(pw, ph);
        BrowserTab tab = session.active();
        if (tab == null) return;
        tab.resizeIfNeeded(pw, ph);
        tab.input().setViewport(content.x(), content.y(), content.w(), content.h(), unit);
        tab.input().updateWindowFocus();
        updateUrlBar(tab, (int) Math.floor(toShell(mouseX)), (int) Math.floor(toShell(mouseY)));

        MCEF.pump();
        float scale = (float) (unit / guiScale());
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        drawShell(g, session.layout(), tab, (int) Math.floor(toShell(mouseX)), (int) Math.floor(toShell(mouseY)), unit);
        g.pose().popMatrix();
        if (System.currentTimeMillis() < statusUntil) g.text(font, status, 4, height - 12, ERROR_COLOR, true);
    }

    /** Draws the shell; everything here is in shell units (the caller applied the pose scale), mouse included. */
    private void drawShell(GuiGraphicsExtractor g, ShellLayout layout, BrowserTab active, int mouseX, int mouseY, int unit) {
        Hit hover = drag == Drag.NONE ? layout.hit(mouseX, mouseY, session.activeIndex(), session.urlBar().visible()) : Hit.NONE;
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
        if (session.urlBar().visible()) drawUrlField(g, layout);
        else g.text(font, fit(active.displayTitle(), title.w()), title.x(), title.y() + (title.h() - font.lineHeight) / 2, TEXT, false);
        Rect urlButton = layout.urlButton();
        button(g, urlButton, hover.part() == Part.URL_BUTTON, Part.URL_BUTTON, true, Icons.GLOBE, false);
        if (session.urlBar().pinned()) g.fill(urlButton.x() + 2, urlButton.bottom() - 2, urlButton.right() - 2, urlButton.bottom(), ACCENT);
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
            MCEFRenderer r = active.browser().getRenderer();
            // The page is physical pixels: draw it 1:1 by undoing the shell scale. Drawing only the part of the texture
            // that fits the content rectangle clips a frame that is still the old size while the window is resized.
            int drawW = Math.min(r.getWidth(), c.w() * unit), drawH = Math.min(r.getHeight(), c.h() * unit);
            g.pose().pushMatrix();
            g.pose().scale(1F / unit, 1F / unit);
            g.blit(RenderPipelines.GUI_TEXTURED, texture, c.x() * unit, c.y() * unit,
                    0F, 0F, drawW, drawH, r.getWidth(), r.getHeight());
            g.pose().popMatrix();
        }

        if (findOpen) drawFindBar(g, layout);

        // resize grip in the frame corner
        int rx = win.right(), by = win.bottom();
        g.fill(rx - 3, by - 3, rx - 1, by - 1, TEXT_DIM);
        g.fill(rx - 6, by - 3, rx - 4, by - 1, TEXT_DIM);
        g.fill(rx - 3, by - 6, rx - 1, by - 4, TEXT_DIM);
    }

    private void drawFindBar(GuiGraphicsExtractor g, ShellLayout layout) {
        Rect c = layout.content();
        int w = Math.min(220, Math.max(120, c.w() - 8));
        int x = c.right() - w - 4, y = c.y() + 4;
        g.fill(x, y, x + w, y + 18, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + 17, FIELD_BG);
        String text = findText.view(metrics(), w - 8);
        g.text(font, text, x + 4, y + 3, TEXT, false);
        if ((System.currentTimeMillis() - caretBlinkStart) / CARET_BLINK_MILLIS % 2 == 0) {
            int caretX = x + 4 + font.width(findText.text().substring(findText.first(), findText.caret()));
            g.fill(caretX, y + 2, caretX + 1, y + 15, TEXT);
        }
    }

    private void drawUrlField(GuiGraphicsExtractor g, ShellLayout layout) {
        Rect f = layout.urlField();
        int inner = f.w() - 8;
        g.fill(f.x(), f.y(), f.right(), f.bottom(), urlFocused ? ACCENT : EDGE);
        g.fill(f.x() + 1, f.y() + 1, f.right() - 1, f.bottom() - 1, FIELD_BG);
        String visible = urlText.view(metrics(), inner);
        int textX = f.x() + 4, textY = f.y() + (f.h() - font.lineHeight) / 2, first = urlText.first();
        if (urlText.text().isEmpty()) {
            g.text(font, fit(Component.translatable("integratedntwiki.urlbar.hint").getString(), inner), textX, textY, TEXT_DIM, false);
            return;
        }
        if (urlFocused && urlText.hasSelection()) {
            int from = Math.max(first, urlText.selectionStart()), to = Math.min(first + visible.length(), urlText.selectionEnd());
            if (to > from) {
                int x0 = textX + font.width(urlText.text().substring(first, from)), x1 = textX + font.width(urlText.text().substring(first, to));
                g.fill(x0, textY - 1, x1, textY + font.lineHeight, SELECTION);
            }
        }
        g.text(font, visible, textX, textY, TEXT, false);
        if (urlFocused && (System.currentTimeMillis() - caretBlinkStart) / CARET_BLINK_MILLIS % 2 == 0) {
            int caretX = textX + font.width(urlText.text().substring(first, urlText.caret()));
            g.fill(caretX, textY - 1, caretX + 1, textY + font.lineHeight, TEXT);
        }
    }

    /** Hover reveal / auto-hide, and keeping the field in step with the tab's address while it is not being edited. */
    private void updateUrlBar(BrowserTab tab, int shellX, int shellY) {
        ShellLayout layout = session.layout();
        UrlBarState bar = session.urlBar();
        boolean inTopStrip = drag == Drag.NONE && layout.hoverZone().contains(shellX, shellY);
        boolean overBar = layout.title().contains(shellX, shellY) || layout.urlButton().contains(shellX, shellY);
        bar.update(inTopStrip, overBar, urlFocused, System.currentTimeMillis());
        if (!bar.visible() && urlFocused) blurUrlField(true);
        if (!urlFocused && !tab.url().equals(syncedUrl)) {
            syncedUrl = tab.url();
            urlText.setText(syncedUrl);
        }
    }

    private void focusUrlField(boolean selectAll) {
        BrowserTab tab = session.active();
        urlFocused = true;
        caretBlinkStart = System.currentTimeMillis();
        if (tab != null) tab.input().focusMinecraft(); // the browser must not also receive what is typed here
        if (selectAll) urlText.selectAll();
    }

    /** Leaves the field, discarding unsent edits. {@code returnToPage} gives the keyboard back to the page. */
    private void blurUrlField(boolean returnToPage) {
        BrowserTab tab = session.active();
        urlFocused = false;
        urlDragging = false;
        if (tab != null) {
            syncedUrl = tab.url();
            urlText.setText(syncedUrl);
            if (returnToPage) tab.input().focusBrowser();
        }
    }

    /** The globe button and the keybind: pin the bar open (focused) or close it. */
    private void toggleUrlBar() {
        if (session.urlBar().toggle()) {
            focusUrlField(true);
            ignoreCharsUntil = System.currentTimeMillis() + CHARS_AFTER_HOTKEY_IGNORED_MILLIS;
        } else if (urlFocused) {
            blurUrlField(true);
        }
    }

    /** Ctrl+L / Alt+D: show the bar if hidden and put the caret in it with the address selected. */
    private void revealUrlBar() {
        session.urlBar().reveal();
        focusUrlField(true);
        ignoreCharsUntil = System.currentTimeMillis() + CHARS_AFTER_HOTKEY_IGNORED_MILLIS;
    }

    private void clickUrlField(double shellX, boolean doubleClick) {
        boolean wasFocused = urlFocused;
        focusUrlField(false);
        if (!wasFocused || doubleClick) { // like a browser: the first click selects the whole address
            urlText.selectAll();
            urlDragging = false;
        } else {
            urlText.setCaretFromX((int) shellX - (session.layout().urlField().x() + 4), false, metrics());
            urlDragging = true;
        }
    }

    private void submitUrl(BrowserTab tab) {
        var url = UrlInput.toUrl(urlText.text());
        if (url.isEmpty()) return;
        if (!WikiUrls.isTopLevelAllowed(url.get())) { // stays open so it can be corrected
            showStatus(Component.translatable("integratedntwiki.urlbar.blocked").getString());
            return;
        }
        tab.browser().loadURL(url.get());
        session.urlBar().dismissTemporary(); // a temporary reveal ends; a pinned bar stays
        blurUrlField(true);
    }

    /** Esc in the field: first reverts unsent edits, then returns to the page. */
    private void escapeUrlField(BrowserTab tab) {
        if (!urlText.text().equals(tab.url())) {
            urlText.setText(tab.url());
            urlText.selectAll();
            return;
        }
        session.urlBar().dismissTemporary();
        blurUrlField(true);
    }

    private boolean urlKey(BrowserTab tab, KeyEvent event) {
        int key = event.key();
        boolean ctrl = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0, shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
        long window = GLFW.glfwGetCurrentContext();
        caretBlinkStart = System.currentTimeMillis();
        switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> submitUrl(tab);
            case GLFW.GLFW_KEY_ESCAPE -> escapeUrlField(tab);
            case GLFW.GLFW_KEY_LEFT -> urlText.left(shift, ctrl);
            case GLFW.GLFW_KEY_RIGHT -> urlText.right(shift, ctrl);
            case GLFW.GLFW_KEY_HOME -> urlText.home(shift);
            case GLFW.GLFW_KEY_END -> urlText.end(shift);
            case GLFW.GLFW_KEY_BACKSPACE -> urlText.backspace(ctrl);
            case GLFW.GLFW_KEY_DELETE -> urlText.delete(ctrl);
            case GLFW.GLFW_KEY_A -> {
                if (ctrl) urlText.selectAll();
            }
            case GLFW.GLFW_KEY_C -> {
                if (ctrl && urlText.hasSelection()) GLFW.glfwSetClipboardString(window, urlText.selectedText());
            }
            case GLFW.GLFW_KEY_X -> {
                if (ctrl && urlText.hasSelection()) {
                    GLFW.glfwSetClipboardString(window, urlText.selectedText());
                    urlText.deleteSelection();
                }
            }
            case GLFW.GLFW_KEY_V -> {
                if (ctrl) paste(window);
            }
            case GLFW.GLFW_KEY_INSERT -> {
                if (shift) paste(window);
                else if (ctrl && urlText.hasSelection()) GLFW.glfwSetClipboardString(window, urlText.selectedText());
            }
            default -> { }
        }
        return true; // while the field is focused nothing reaches the page
    }

    private void paste(long window) {
        String clip = GLFW.glfwGetClipboardString(window);
        if (clip != null) urlText.insert(clip);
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

    /** Shortens text with "..." so it fits in {@code maxWidth} shell units. */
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
    public void mouseMoved(double guiX, double guiY) {
        BrowserTab tab = session.active();
        if (tab == null || drag != Drag.NONE) return;
        boolean inContent = hitAt(guiX, guiY).part() == Part.CONTENT;
        double x = toShell(guiX), y = toShell(guiY);
        lastMouseX = (int) Math.floor(x);
        lastMouseY = (int) Math.floor(y);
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
        double x = toShell(event.x()), y = toShell(event.y());
        int button = event.button();
        Hit hit = hitAt(event.x(), event.y());
        if (findOpen) closeFind();
        if (hit.part() == Part.CONTENT) {
            if (urlFocused) blurUrlField(false);
            if (button == GLFW.GLFW_MOUSE_BUTTON_4) {
                tab.input().focusBrowser();
                if (tab.canGoBack()) tab.browser().goBack();
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_5) {
                tab.input().focusBrowser();
                if (tab.canGoForward()) tab.browser().goForward();
                return true;
            }
            tab.input().mousePressed(x, y, button, doubleClick);
            return true;
        }
        if (urlFocused && hit.part() != Part.URL_FIELD) blurUrlField(false);
        tab.input().focusMinecraft(); // clicking anything that is not the page takes the keyboard from it
        if (hit.part() == Part.NONE) return true;
        if (hit.part() == Part.URL_FIELD) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) clickUrlField(x, doubleClick);
            return true;
        }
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
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) urlDragging = false;
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && (pressed != null || drag != Drag.NONE)) {
            Hit down = pressed;
            pressed = null;
            drag = Drag.NONE;
            // a button fires only when released over the control it was pressed on
            if (down != null && down.equals(hitAt(event.x(), event.y()))) activate(down);
            return true;
        }
        BrowserTab tab = session.active();
        if (tab != null) tab.input().mouseReleased(toShell(event.x()), toShell(event.y()), event.button());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double x = toShell(event.x()), y = toShell(event.y());
        if (urlDragging) {
            urlText.setCaretFromX((int) x - (session.layout().urlField().x() + 4), true, metrics());
            return true;
        }
        switch (drag) {
            case MOVE -> session.moveTo((int) x - grabX, (int) y - grabY, shellW(), shellH());
            case RIGHT -> session.resizeTo((int) x - session.windowX() + 1, session.windowH(), shellW(), shellH());
            case BOTTOM -> session.resizeTo(session.windowW(), (int) y - session.windowY() + 1, shellW(), shellH());
            case CORNER -> session.resizeTo((int) x - session.windowX() + 1, (int) y - session.windowY() + 1, shellW(), shellH());
            case NONE -> {
                BrowserTab tab = session.active();
                if (pressed == null && tab != null) tab.input().mouseDragged(x, y);
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double guiX, double guiY, double scrollX, double scrollY) {
        Part over = hitAt(guiX, guiY).part();
        // Ctrl+scroll over the shell (not the page, where it zooms the page) resizes the shell itself
        if (over != Part.CONTENT && over != Part.NONE && scrollY != 0 && ctrlDown()) {
            adjustShellScale(scrollY > 0 ? 1 : -1);
            return true;
        }
        BrowserTab tab = session.active();
        if (tab != null) tab.input().mouseScrolled(toShell(guiX), toShell(guiY), scrollX, scrollY);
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
                session.openTab(WikiUrls.HOME_URL, true, c.w() * session.unit(), c.h() * session.unit());
            }
            case URL_BUTTON -> toggleUrlBar();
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
        int modifiers = event.modifiers();
        BrowserTab tab = session.active();

        // Phase 5 boundary-test hooks remain shell-owned.
        int testMods = GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT;
        int test = key - GLFW.GLFW_KEY_F1;
        if (tab != null && (modifiers & testMods) == testMods && test >= 0 && test < BOUNDARY_TESTS.length) {
            tab.browser().loadURL(BOUNDARY_TESTS[test]);
            consumeKey(key);
            return true;
        }

        if (WikiKeys.pressed(WikiKeys.TOGGLE_URL_BAR, event)) {
            toggleUrlBar();
            consumeKey(key);
            return true;
        }

        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        boolean alt = (modifiers & GLFW.GLFW_MOD_ALT) != 0;
        if (alt && !ctrl && !shift && key == GLFW.GLFW_KEY_F4) {
            closeWindow();
            consumeKey(key);
            return true;
        }

        // Browser-shell shortcuts take precedence over page/Minecraft input.
        if ((ctrl && key == GLFW.GLFW_KEY_L) || (alt && !ctrl && !shift && key == GLFW.GLFW_KEY_D)) {
            revealUrlBar();
            consumeKey(key);
            return true;
        }
        if (key == GLFW.GLFW_KEY_F6) {
            if (shift) {
                if (urlFocused) blurUrlField(true);
                else focusUrlField(true);
            } else {
                if (urlFocused) blurUrlField(true);
                else revealUrlBar();
            }
            consumeKey(key);
            return true;
        }

        if (tab != null && ctrl && !alt) {
            if (shift && key == GLFW.GLFW_KEY_T) {
                reopenClosedTab();
                consumeKey(key);
                return true;
            }
            if (shift && key == GLFW.GLFW_KEY_W) {
                closeWindow();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_T) {
                openNewTab();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_W || (key == GLFW.GLFW_KEY_F4 && !shift)) {
                closeTabAt(session.activeIndex());
                consumeKey(key);
                return true;
            }
            if (shift && (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_PAGE_UP)) {
                selectRelative(-1);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_TAB || key == GLFW.GLFW_KEY_PAGE_DOWN) {
                selectRelative(1);
                consumeKey(key);
                return true;
            }
            if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_8) {
                int index = key - GLFW.GLFW_KEY_1;
                if (index < session.tabCount()) session.select(index);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_9) {
                if (session.tabCount() > 0) session.select(session.tabCount() - 1);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_F) {
                openFind();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_G) {
                if (!findOpen) openFind();
                findNext(!shift);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_P) {
                tab.browser().print();
                consumeKey(key);
                return true;
            }
            if (shift && key == GLFW.GLFW_KEY_I) {
                tab.browser().getDevTools();
                consumeKey(key);
                return true;
            }
            if (shift && key == GLFW.GLFW_KEY_J) {
                tab.browser().getDevTools();
                consumeKey(key);
                return true;
            }
            if (shift && key == GLFW.GLFW_KEY_C) {
                tab.browser().getDevTools(new Point(lastMouseX, lastMouseY));
                consumeKey(key);
                return true;
            }
            if (shift && key == GLFW.GLFW_KEY_R) {
                tab.browser().reloadIgnoreCache();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_R) {
                tab.browser().reload();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_KP_ADD) {
                tab.browser().setZoomLevel(Math.min(9, tab.browser().getZoomLevel() + 1));
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_MINUS || key == GLFW.GLFW_KEY_KP_SUBTRACT) {
                tab.browser().setZoomLevel(Math.max(-9, tab.browser().getZoomLevel() - 1));
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_0) {
                tab.browser().setZoomLevel(0);
                consumeKey(key);
                return true;
            }
        }

        if (tab != null && alt && !ctrl && !shift) {
            if (key == GLFW.GLFW_KEY_LEFT) {
                if (tab.canGoBack()) tab.browser().goBack();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_RIGHT) {
                if (tab.canGoForward()) tab.browser().goForward();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_HOME) {
                tab.browser().loadURL(WikiUrls.HOME_URL);
                consumeKey(key);
                return true;
            }
        }

        if (findOpen) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                closeFind();
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                findNext(!shift);
                consumeKey(key);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_A) {
                findText.selectAll();
                consumeKey(key);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_C) {
                copyField(findText);
                consumeKey(key);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_X) {
                cutField(findText);
                consumeKey(key);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_V) {
                pasteField(findText);
                findNext(true);
                consumeKey(key);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_Z) {
                findText.undo();
                findNext(true);
                consumeKey(key);
                return true;
            }
            if (ctrl && (key == GLFW.GLFW_KEY_Y || (shift && key == GLFW.GLFW_KEY_Z))) {
                findText.redo();
                findNext(true);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_LEFT) {
                findText.left(shift, ctrl);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_RIGHT) {
                findText.right(shift, ctrl);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_HOME) {
                findText.home(shift);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_END) {
                findText.end(shift);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                findText.backspace(ctrl);
                findNext(true);
                consumeKey(key);
                return true;
            }
            if (key == GLFW.GLFW_KEY_DELETE) {
                findText.delete(ctrl);
                findNext(true);
                consumeKey(key);
                return true;
            }
            return true;
        }

        if (urlFocused && tab != null) {
            if (ctrl && key == GLFW.GLFW_KEY_Z) {
                urlText.undo();
                consumeKey(key);
                return true;
            }
            if (ctrl && (key == GLFW.GLFW_KEY_Y || (shift && key == GLFW.GLFW_KEY_Z))) {
                urlText.redo();
                consumeKey(key);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_INSERT) {
                copyField(urlText);
                consumeKey(key);
                return true;
            }
            return urlKey(tab, event);
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (tab != null && tab.loading()) tab.browser().stopLoad();
            else if (tab != null && tab.browser().getDragContext().isDragging()) tab.browser().cancelDrag();
            else if (tab != null) tab.browser().stopFinding(true);
            consumeKey(key);
            return true;
        }

        // CEF receives all remaining browser-owned keyboard input, including normal text editing,
        // clipboard shortcuts, Home/End, arrows, Delete, undo/redo, save, etc.
        return tab != null && tab.input().keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (consumedKeys.remove(event.key())) return true;
        BrowserTab tab = session.active();
        return tab != null && tab.input().keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (findOpen) {
            findText.insert(new String(Character.toChars(event.codepoint())));
            findNext(true);
            caretBlinkStart = System.currentTimeMillis();
            return true;
        }
        if (urlFocused) {
            // The hotkey that opened the field may also deliver its character.
            if (System.currentTimeMillis() >= ignoreCharsUntil) {
                urlText.insert(new String(Character.toChars(event.codepoint())));
                caretBlinkStart = System.currentTimeMillis();
            }
            return true;
        }
        BrowserTab tab = session.active();
        return tab != null && tab.input().charTyped(event);
    }

    private void consumeKey(int key) {
        consumedKeys.add(key);
    }

    private void openNewTab() {
        BrowserTab tab = session.active();
        if (tab == null) return;
        Rect c = session.layout().content();
        session.openTab(WikiUrls.HOME_URL, true, c.w() * session.unit(), c.h() * session.unit());
    }

    private void reopenClosedTab() {
        Rect c = session.layout().content();
        session.reopenClosedTab(c.w() * session.unit(), c.h() * session.unit());
    }

    private void selectRelative(int delta) {
        int count = session.tabCount();
        if (count < 2) return;
        int next = Math.floorMod(session.activeIndex() + delta, count);
        session.select(next);
    }

    private void openFind() {
        BrowserTab tab = session.active();
        if (tab == null) return;
        if (urlFocused) blurUrlField(false);
        findOpen = true;
        tab.input().focusMinecraft();
        findText.selectAll();
        caretBlinkStart = System.currentTimeMillis();
    }

    private void closeFind() {
        BrowserTab tab = session.active();
        findOpen = false;
        if (tab != null) {
            tab.browser().stopFinding(true);
            tab.input().focusBrowser();
        }
    }

    private void findNext(boolean forward) {
        BrowserTab tab = session.active();
        if (tab == null || !findOpen) return;
        String query = findText.text();
        if (query.isEmpty()) {
            tab.browser().stopFinding(true);
            return;
        }
        tab.browser().find(query, forward, false, true);
    }

    private void copyField(TextField field) {
        if (field.hasSelection()) GLFW.glfwSetClipboardString(GLFW.glfwGetCurrentContext(), field.selectedText());
    }

    private void cutField(TextField field) {
        if (!field.hasSelection()) return;
        copyField(field);
        field.deleteSelection();
    }

    private void pasteField(TextField field) {
        String clip = GLFW.glfwGetClipboardString(GLFW.glfwGetCurrentContext());
        if (clip != null) field.insert(clip);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    /** Runs whenever the screen is replaced or closed. The browsers stay in the session unless it was disposed. */
    @Override
    public void removed() {
        urlFocused = false;
        urlDragging = false;
        if (!disposed) {
            session.urlBar().dismissTemporary(); // a peeking bar does not survive minimizing; a pinned one does
            session.onScreenHidden();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
