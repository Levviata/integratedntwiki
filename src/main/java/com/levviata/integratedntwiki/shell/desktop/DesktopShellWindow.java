package com.levviata.integratedntwiki.shell.desktop;

import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.PageKeys;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import com.levviata.integratedntwiki.shell.Shortcuts;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JTextField;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The browser shell as a native desktop window (Swing, undecorated), for when it has left the Minecraft window.
 * <p>
 * It uses the same geometry as the Minecraft-drawn shell ({@link ShellLayout}, one unit = one pixel here) and the same key rules
 * ({@code Shortcuts}, {@code PageKeys}), and it shows the page frames Chromium renders ({@link FrameSink}). It owns only what is
 * a window's business: moving, resizing, snapping and its preview, minimize / maximize, focus. Everything about the browser is
 * asked of the {@link DesktopHost}, which runs it on Minecraft's render thread.
 * <p>
 * Focus: nothing here polls or forces focus. The window takes focus when the user clicks it (or once, when it is opened by the
 * hotkey) and loses it when the user clicks anything else, exactly like any other window.
 * <p>
 * Here too: the controls key map ([Keys] button / the openControlList key), drawn from the same {@code ControlList} lines.
 * Also here: the zoom menu (- / + / Reset; the percentage is shown, not typed into) and per-tab icon, loading and pin marks.
 * Not in this window (they live in the Minecraft-drawn shell; "Dock into Minecraft" brings the window back to it): the marker panel,
 * find-in-page and the page and tab context menus. Zoom also works with Ctrl+wheel and Ctrl+plus/minus/0.
 */
public final class DesktopShellWindow {
    /** What the window draws of the browser's state; published by the game each frame (immutable, so safe to hand across threads). */
    public record TabInfo(String title, boolean pinned, boolean loading, BufferedImage icon) {
        public TabInfo(String title, boolean pinned) { this(title, pinned, false, null); }
    }

    public record Snapshot(List<TabInfo> tabs, int active, boolean canBack, boolean canForward, boolean loading,
                           String url, String title, String message, String dockLabel, int zoomPercent) {
        public static final Snapshot EMPTY = new Snapshot(List.of(), 0, false, false, false, "", "", "", "Dock", 100);
    }

    private static final Color BG = new Color(0x202020), EDGE = new Color(0x5A5A5A), TAB_BAR_BG = new Color(0x171717),
            TAB_ACTIVE = new Color(0x3A3A3A), TAB_IDLE = new Color(0x262626), TAB_HOVER = new Color(0x303030), PIN = new Color(0xD8A83A), TOOLBAR_BG = new Color(0x3A3A3A),
            BUTTON_HOVER = new Color(0x555555), CLOSE_HOVER = new Color(0xB02020), PAGE_BASE = new Color(0x101010),
            WARN = new Color(0xFF8A5C), TEXT = new Color(0xE6E6E6), TEXT_DIM = new Color(0x808080), ACCENT = new Color(0x4FA0FF), FIELD_BG = new Color(0x161616);
    private static final int RESIZE_MARGIN = 5, DRAG_THRESHOLD = 4, DOCK_W = 22;

    private final DesktopHost host;
    private final JFrame frame = new JFrame();
    private final Chrome chrome = new Chrome();
    private final JTextField addressField = new JTextField();
    private final JWindow preview = new JWindow();
    private final SnapDrag drag = new SnapDrag();
    private final ShellState state = new ShellState();
    private final Set<Integer> consumedKeys = new HashSet<>();

    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private volatile BufferedImage image;
    private volatile boolean pageHasKeyboard;
    private volatile int contentPixelsW = 1, contentPixelsH = 1;
    private volatile double scale = 1.0;
    private volatile SnapSettings settings = SnapSettings.DEFAULTS;
    private volatile boolean onTop;
    /** The key (GLFW code) of the open/close hotkey, so it also hides the window when the global hotkey is not in use. */
    private volatile int toggleKey = -1;
    /** The controls key map's key (GLFW code and modifier mask), and the panel's state (AWT thread only, except where volatile). */
    private volatile int controlsKey = -1, controlsMods;
    private volatile List<ControlList.Line> keysLines = List.of();
    private boolean keysOpen, zoomOpen;
    private int keysScroll;
    /** The magnifier of the Minecraft-drawn shell's zoom button (same pixels as {@code Icons.ZOOM}). */
    private static final String[] ZOOM_GLYPH = {
            "..111....", ".1...1...", "1.....1..", "1.....1..", "1.....1..", ".1...1...", "..111.1..", ".......1.", "........1"};
    /** The keyboard icon of the Minecraft-drawn shell's [Keys] button (same pixels as {@code Icons.KEYS}, which needs Minecraft classes). */
    private static final String[] KEYS_GLYPH = {
            ".........", "111111111", "1.1.1.1.1", "111111111", "1.1.1.1.1", "111111111", "1.11111.1", "111111111", "........."};

    private final AtomicBoolean repaintQueued = new AtomicBoolean();
    /** Runs only while a snap zone is waiting for its activation delay with the pointer held still (AWT sends no events then). */
    private final Timer snapTimer = new Timer(15, e -> snapTick());
    private Box snapArea;
    private boolean urlBarShown, maximized, windowDragging, moved, pageDragging, previewShown;
    private int pageButton = -1, pageClicks = 1, resizeMask;
    private Hit pressedHit = Hit.NONE;
    private boolean pressedDock;
    private Hit hover = Hit.NONE;
    private boolean hoverDock;
    private Box restoreBox, resizeStart;
    private Point pressScreen;
    private List<Monitor> monitors = List.of();
    private Rect lastContent = new Rect(0, 0, 1, 1);

    /** Must be called on the AWT thread. */
    public DesktopShellWindow(DesktopHost host, String title) {
        this.host = host;
        frame.setTitle(title);
        frame.setUndecorated(true);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setMinimumSize(new Dimension(ShellLayout.MIN_W, ShellLayout.MIN_H));
        frame.setBackground(BG);
        frame.setContentPane(chrome);
        chrome.setLayout(null);
        chrome.setFocusable(true);
        chrome.setFocusTraversalKeysEnabled(false); // Tab belongs to the page
        chrome.setOpaque(true);
        chrome.add(addressField);
        addressField.setVisible(false);
        addressField.setBackground(FIELD_BG);
        addressField.setForeground(TEXT);
        addressField.setCaretColor(TEXT);
        addressField.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 4, 0, 4));
        addressField.addActionListener(e -> {
            host.navigate(addressField.getText());
            hideAddressBar();
        });
        addressField.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) { hideAddressBar(); e.consume(); }
            }
        });
        addressField.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { setPageKeyboard(false); }
        });

        Mouse mouse = new Mouse();
        chrome.addMouseListener(mouse);
        chrome.addMouseMotionListener(mouse);
        chrome.addMouseWheelListener(mouse);
        chrome.addKeyListener(new Keys());
        chrome.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { setPageKeyboard(true); }
            @Override public void focusLost(FocusEvent e) { if (!addressField.isFocusOwner()) setPageKeyboard(false); }
        });
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { host.hide(); }
            @Override public void windowDeactivated(WindowEvent e) { setPageKeyboard(false); abandonDrag(); }
            @Override public void windowActivated(WindowEvent e) { if (!addressField.isFocusOwner()) setPageKeyboard(true); }
        });
        frame.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { geometryChanged(); }
            @Override public void componentMoved(ComponentEvent e) { geometryChanged(); }
        });

        preview.setFocusableWindowState(false);
        preview.setAutoRequestFocus(false);
        preview.setAlwaysOnTop(true);
        try {
            preview.setBackground(new Color(0, 0, 0, 0));
        } catch (UnsupportedOperationException e) { // no per-pixel translucency: a plain tinted box instead
            preview.setBackground(new Color(0x2A4A70));
            try { preview.setOpacity(0.45f); } catch (UnsupportedOperationException ignored) { }
        }
        preview.setContentPane(new JComponent() {
            @Override protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0;
                g.setColor(new Color(0x4F, 0xA0, 0xFF, 70));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(new Color(0x4F, 0xA0, 0xFF, 230));
                g.setStroke(new BasicStroke(3f));
                g.drawRect(1, 1, getWidth() - 3, getHeight() - 3);
            }
        });

        Timer cursorFix = new Timer(0, null); // placeholder so the class owns no stray timers; see repaintSoon
        cursorFix.stop();
    }

    // ---- what the game feeds the window

    /** The frame sink the active page's browser should render into. */
    public FrameSink sink() { return this::onFrame; }

    public void publish(Snapshot next) {
        if (next.equals(snapshot)) return;
        snapshot = next;
        SwingUtilities.invokeLater(() -> {
            String t = next.title() == null || next.title().isBlank() ? "" : next.title() + " - ";
            frame.setTitle(t + "Integrated NT Wiki");
            if (urlBarShown && !addressField.isFocusOwner() && !addressField.getText().equals(next.url())) addressField.setText(next.url());
            chrome.repaint();
        });
    }

    public void setSettings(SnapSettings s) { settings = s; }

    /** Keep the window above other windows (including Minecraft) for as long as it is shown. Cheap to call every frame. */
    public void setOnTop(boolean on) {
        if (onTop == on) return;
        onTop = on;
        SwingUtilities.invokeLater(() -> { if (frame.isAlwaysOnTopSupported()) frame.setAlwaysOnTop(on); });
    }
    public void setToggleKey(int glfwKey) { toggleKey = glfwKey; }
    public void setControlsKey(int glfwKey, int glfwMods) { controlsKey = glfwKey; controlsMods = glfwMods; }
    private volatile String controlsTitle = "Controls";
    public void setControlsTitle(String title) { controlsTitle = title; }

    /** Opens the controls key map with these lines (read by the game just now). */
    public void showControls(List<ControlList.Line> lines) {
        SwingUtilities.invokeLater(() -> {
            keysLines = lines;
            zoomOpen = false;
            keysOpen = true;
            keysScroll = 0;
            chrome.repaint();
        });
    }

    private void closeKeys() {
        if (!keysOpen) return;
        keysOpen = false;
        chrome.repaint();
    }

    private void toggleKeys() {
        if (keysOpen) closeKeys();
        else host.controls();
    }

    public int contentPixelsW() { return contentPixelsW; }
    public int contentPixelsH() { return contentPixelsH; }
    /** Whether the page owns the keyboard (the window is active and the address field is not focused). */
    public boolean pageKeyboard() { return pageHasKeyboard && frame.isActive(); }
    public boolean isShown() { return frame.isVisible(); }

    private void onFrame(ByteBuffer buffer, int w, int h, java.awt.Rectangle[] rects) {
        BufferedImage img = image;
        if (img == null || img.getWidth() != w || img.getHeight() != h) {
            img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            image = img;
            rects = new java.awt.Rectangle[]{new java.awt.Rectangle(0, 0, w, h)};
        }
        int[] pixels = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        IntBuffer in = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer(); // BGRA bytes read as ints are 0xAARRGGBB
        for (java.awt.Rectangle r : rects) {
            int x0 = Math.max(0, r.x), x1 = Math.min(w, r.x + r.width), y1 = Math.min(h, r.y + r.height);
            if (x1 <= x0) continue;
            for (int y = Math.max(0, r.y); y < y1; y++) {
                in.position(y * w + x0);
                in.get(pixels, y * w + x0, x1 - x0);
            }
        }
        repaintSoon();
    }

    private void repaintSoon() {
        if (repaintQueued.getAndSet(true)) return;
        SwingUtilities.invokeLater(() -> {
            repaintQueued.set(false);
            chrome.repaint(lastContent.x(), lastContent.y(), lastContent.w(), lastContent.h());
        });
    }

    // ---- showing, placing

    /** Shows the window at {@code bounds} (desktop space). {@code raise}: bring it in front once (the hotkey case) without making it stay on top. */
    public void show(Box bounds, boolean raise) {
        show(bounds, raise, true);
    }

    /** {@code focus} false: the window appears (or comes forward) without taking the keyboard from the game. */
    public void show(Box bounds, boolean raise, boolean focus) {
        frame.setBounds(bounds.x(), bounds.y(), bounds.w(), bounds.h());
        maximized = false;
        state.toDesktop();
        frame.setAutoRequestFocus(focus);
        if (!frame.isVisible()) frame.setVisible(true);
        frame.setAutoRequestFocus(true);
        if ((frame.getExtendedState() & JFrame.ICONIFIED) != 0) frame.setExtendedState(JFrame.NORMAL);
        geometryChanged();
        if (!focus) { frame.toFront(); return; }
        if (raise) raise();
        chrome.requestFocusInWindow();
    }

    private void raise() {
        if (frame.isAlwaysOnTopSupported()) {
            frame.setAlwaysOnTop(true);
            frame.toFront();
            Timer t = new Timer(500, e -> frame.setAlwaysOnTop(onTop)); // it came to the front; it stays only if "on top" is on
            t.setRepeats(false);
            t.start();
        } else {
            frame.toFront();
        }
        frame.requestFocus();
    }

    public void hide() {
        snapTimer.stop();
        hidePreview();
        drag.cancel();
        state.cancelDrag();
        frame.setVisible(false);
    }

    public void dispose() {
        snapTimer.stop();
        hidePreview();
        preview.dispose();
        frame.dispose();
    }

    public Box bounds() {
        java.awt.Rectangle r = frame.getBounds();
        return new Box(r.x, r.y, r.width, r.height);
    }

    // ---- a drag that began in Minecraft (the pointer is held by the game window until release)

    /** A shell pulled out of the Minecraft window: the window appears at {@code at}, held by the pointer at (grabX, grabY). */
    public void beginHandoff(Box at, int grabX, int grabY) {
        monitors = AwtMonitors.read();
        show(at, false);
        drag.beginAt(at, grabX, grabY);
        state.beginDrag();
        windowDragging = true;
        moved = true;
    }

    public void handoffTo(int pointerX, int pointerY) {
        if (windowDragging) dragWindow(pointerX, pointerY);
    }

    public void handoffRelease() {
        if (windowDragging) endWindowDrag();
        raise();
        chrome.requestFocusInWindow();
    }

    // ---- window dragging, snapping

    private void beginWindowDrag(Point screen) {
        monitors = AwtMonitors.read();
        Box restore = maximized || state.snapped().snapped() ? restoreBox : null;
        drag.begin(bounds(), screen.x, screen.y, restore);
        state.beginDrag();
        windowDragging = true;
        moved = false;
        pressScreen = screen;
    }

    private void dragWindow(int px, int py) {
        if (!moved) {
            if (pressScreen != null && Math.abs(px - pressScreen.x) < DRAG_THRESHOLD && Math.abs(py - pressScreen.y) < DRAG_THRESHOLD) return;
            moved = true;
        }
        if (monitors.isEmpty()) monitors = AwtMonitors.read();
        if (monitors.isEmpty()) return;
        Monitor m = Desktop.monitorAt(monitors, px, py);
        snapArea = m.work();
        SnapDrag.Frame f = drag.update(px, py, snapArea, settings, System.currentTimeMillis());
        maximized = false;
        frame.setBounds(f.window().x(), f.window().y(), f.window().w(), f.window().h()); // free: the window never jumps to the zone while previewing
        state.preview(f.zone());
        showPreview(f.preview());
        syncSnapTimer();
    }

    private void syncSnapTimer() {
        if (windowDragging && drag.waiting()) { if (!snapTimer.isRunning()) snapTimer.start(); }
        else snapTimer.stop();
    }

    private void snapTick() {
        if (!windowDragging || snapArea == null || !drag.waiting()) { snapTimer.stop(); return; }
        SnapDrag.Frame f = drag.tick(snapArea, settings, System.currentTimeMillis());
        state.preview(f.zone());
        showPreview(f.preview());
        syncSnapTimer();
    }

    private void endWindowDrag() {
        windowDragging = false;
        snapTimer.stop();
        hidePreview();
        if (!moved) { // a click, not a drag
            drag.cancel();
            state.cancelDrag();
            return;
        }
        Box free = drag.window();
        SnapDrag.Result r = drag.end();
        state.commit();
        if (r.zone().snapped()) {
            restoreBox = free;
            frame.setBounds(r.window().x(), r.window().y(), r.window().w(), r.window().h());
        } else if (!monitors.isEmpty()) {
            Box ok = Desktop.ensureReachable(r.window(), monitors, ShellLayout.TAB_BAR + ShellLayout.FRAME_TOP, 100);
            if (!ok.equals(r.window())) frame.setBounds(ok.x(), ok.y(), ok.w(), ok.h());
        }
    }

    /**
     * Focus left the window (Alt+Tab, a click on another monitor ...) in the middle of a drag: the button release may never
     * reach this window, and the always-on-top preview rectangle would stay over that part of the desktop and swallow its input.
     * The drag is cancelled and nothing is snapped; the window stays where the pointer last put it.
     */
    private void abandonDrag() {
        if (!windowDragging) return;
        windowDragging = false;
        snapTimer.stop();
        hidePreview();
        drag.cancel();
        state.cancelDrag();
        pageDragging = false;
        resizeMask = 0;
    }

    private void showPreview(Box box) {
        if (box == null) { hidePreview(); return; }
        preview.setBounds(box.x(), box.y(), box.w(), box.h());
        if (!previewShown) {
            previewShown = true;
            preview.setVisible(true);
        }
        frame.toFront(); // the shell stays above its own preview
    }

    private void hidePreview() {
        if (!previewShown) return;
        previewShown = false;
        preview.setVisible(false);
    }

    private void toggleMaximize() {
        monitors = AwtMonitors.read();
        if (maximized) {
            maximized = false;
            if (restoreBox != null) frame.setBounds(restoreBox.x(), restoreBox.y(), restoreBox.w(), restoreBox.h());
        } else if (!monitors.isEmpty()) {
            restoreBox = bounds();
            Box work = Desktop.monitorFor(monitors, restoreBox).work();
            frame.setBounds(work.x(), work.y(), work.w(), work.h());
            maximized = true;
        }
        state.freeform();
    }

    // ---- geometry

    private ShellLayout layout() {
        return new ShellLayout(0, 0, chrome.getWidth(), chrome.getHeight(), snapshot.tabs().size());
    }

    private void geometryChanged() {
        java.awt.geom.AffineTransform t = frame.getGraphicsConfiguration() == null ? null : frame.getGraphicsConfiguration().getDefaultTransform();
        scale = t == null ? 1.0 : t.getScaleX();
        Rect c = layout().content();
        contentPixelsW = Math.max(1, (int) Math.round(c.w() * scale));
        contentPixelsH = Math.max(1, (int) Math.round(c.h() * scale));
        layoutAddressField();
        if (frame.isVisible()) host.boundsChanged(bounds());
    }

    private Rect dockRect() {
        Rect t = layout().title();
        return new Rect(t.right() - DOCK_W, t.y() + 1, DOCK_W, t.h() - 2);
    }

    private void layoutAddressField() {
        Rect f = layout().urlField();
        addressField.setBounds(f.x(), f.y(), Math.max(0, f.w() - DOCK_W - 2), f.h());
    }

    private void showAddressBar() {
        urlBarShown = true;
        addressField.setText(snapshot.url());
        addressField.setVisible(true);
        layoutAddressField();
        addressField.requestFocusInWindow();
        addressField.selectAll();
        chrome.repaint();
    }

    private void hideAddressBar() {
        urlBarShown = false;
        addressField.setVisible(false);
        chrome.requestFocusInWindow();
        chrome.repaint();
    }

    private void setPageKeyboard(boolean has) {
        if (pageHasKeyboard == has) return;
        pageHasKeyboard = has;
        host.pageFocus(has && frame.isActive());
    }

    private int pagePx(double v, int origin) {
        return (int) Math.round((v - origin) * scale);
    }

    // ---- painting

    private final class Chrome extends JComponent {
        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(getFont().deriveFont(Font.PLAIN, 12f));
                scale = g.getTransform().getScaleX();
                paintShell(g);
            } finally {
                g.dispose();
            }
        }
    }

    private void paintShell(Graphics2D g) {
        Snapshot s = snapshot;
        ShellLayout lay = layout();
        Rect win = lay.window();
        g.setColor(EDGE);
        g.fillRect(win.x(), win.y(), win.w(), win.h());
        g.setColor(BG);
        g.fillRect(win.x() + 1, win.y() + 1, win.w() - 2, win.h() - 2);
        FontMetrics fm = g.getFontMetrics();

        Rect bar = lay.tabBar();
        g.setColor(TAB_BAR_BG);
        g.fillRect(bar.x(), bar.y(), bar.w(), bar.h());
        for (int i = 0; i < s.tabs().size(); i++) {
            Rect t = lay.tab(i);
            boolean active = i == s.active();
            TabInfo info = s.tabs().get(i);
            boolean tabHover = hover.index() == i && (hover.part() == Part.TAB || hover.part() == Part.TAB_CLOSE);
            g.setColor(active ? TAB_ACTIVE : tabHover ? TAB_HOVER : TAB_IDLE);
            g.fillRect(t.x(), t.y(), t.w(), t.h());
            if (info.loading()) { g.setColor(ACCENT); g.fillRect(t.x(), t.bottom() - 2, t.w(), 2); }
            if (info.pinned()) { g.setColor(PIN); g.fillRect(t.x(), t.y(), t.w(), 2); } // pinned: a gold line along the top
            int textX = t.x() + 5;
            if (info.icon() != null && t.w() >= 28) { // a very narrow tab has no room for its icon
                g.drawImage(info.icon(), t.x() + 4, t.y() + 1, 16, 16, null);
                textX = t.x() + 4 + 16 + 4;
            }
            int right = t.right() - 3;
            if (lay.tabCloseVisible(i, s.active()) && !info.pinned()) {
                Rect c = lay.tabClose(i);
                drawGlyph(g, c, "x", hover.part() == Part.TAB_CLOSE && hover.index() == i, false);
                right = c.x() - 2;
            }
            drawText(g, fm, info.title(), textX, t.y(), Math.max(0, right - textX), t.h(), TEXT);
        }
        drawGlyph(g, lay.newTabButton(), "+", hover.part() == Part.NEW_TAB, false);
        drawGlyph(g, lay.minimizeButton(), "_", hover.part() == Part.MINIMIZE, false);
        drawGlyph(g, lay.maximizeButton(), maximized ? "\u2750" : "\u25A1", hover.part() == Part.MAXIMIZE, false);
        drawGlyph(g, lay.closeButton(), "x", hover.part() == Part.CLOSE, true);

        Rect tool = lay.toolbar();
        g.setColor(TOOLBAR_BG);
        g.fillRect(tool.x(), tool.y(), tool.w(), tool.h());
        drawGlyph(g, lay.back(), "\u2190", hover.part() == Part.BACK, false, s.canBack());
        drawGlyph(g, lay.forward(), "\u2192", hover.part() == Part.FORWARD, false, s.canForward());
        drawGlyph(g, lay.reload(), s.loading() ? "x" : "\u21BB", hover.part() == Part.RELOAD, false);
        Rect title = lay.title();
        if (!urlBarShown) drawText(g, fm, s.title(), title.x(), title.y(), Math.max(0, title.w() - DOCK_W - 4), title.h(), TEXT);
        drawGlyph(g, dockRect(), "\u21F1", hoverDock, false);
        drawGlyph(g, lay.urlButton(), "\u2315", hover.part() == Part.URL_BUTTON, false);
        Rect keysButton = lay.keysButton();
        if (hover.part() == Part.KEYS_BUTTON) { g.setColor(BUTTON_HOVER); g.fillRect(keysButton.x(), keysButton.y(), keysButton.w(), keysButton.h()); }
        drawPixels(g, KEYS_GLYPH, keysButton, TEXT);
        if (keysOpen) { g.setColor(ACCENT); g.fillRect(keysButton.x() + 2, keysButton.bottom() - 2, keysButton.w() - 4, 2); }
        Rect zoomButton = lay.zoomButton();
        if (hover.part() == Part.ZOOM_BUTTON) { g.setColor(BUTTON_HOVER); g.fillRect(zoomButton.x(), zoomButton.y(), zoomButton.w(), zoomButton.h()); }
        drawPixels(g, ZOOM_GLYPH, zoomButton, TEXT);
        // like the Minecraft-drawn shell: marked while this page is not at 100%, and while the menu is open
        if (zoomOpen || s.zoomPercent() != 100) { g.setColor(ACCENT); g.fillRect(zoomButton.x() + 2, zoomButton.bottom() - 2, zoomButton.w() - 4, 2); }
        if (s.loading()) { // indeterminate bar along the bottom of the toolbar, like the Minecraft-drawn shell
            int seg = Math.max(40, tool.w() / 4);
            int pos = (int) ((System.currentTimeMillis() % 1400) / 1400.0 * (tool.w() + seg)) - seg;
            int x0 = Math.max(tool.x(), tool.x() + pos), x1 = Math.min(tool.right(), tool.x() + pos + seg);
            if (x1 > x0) { g.setColor(ACCENT); g.fillRect(x0, tool.bottom() - 2, x1 - x0, 2); }
        }

        Rect c = lay.content();
        lastContent = c;
        g.setColor(PAGE_BASE);
        g.fillRect(c.x(), c.y(), c.w(), c.h());
        BufferedImage img = image;
        if (img != null) g.drawImage(img, c.x(), c.y(), c.w(), c.h(), null);
        if (s.message() != null && !s.message().isBlank()) {
            int mw = Math.min(c.w() - 8, fm.stringWidth(s.message()) + 12);
            g.setColor(new Color(0, 0, 0, 190));
            g.fillRect(c.x() + 4, c.bottom() - fm.getHeight() - 10, mw, fm.getHeight() + 6);
            drawText(g, fm, s.message(), c.x() + 10, c.bottom() - fm.getHeight() - 10, mw - 12, fm.getHeight() + 6, TEXT);
        }
        if (zoomOpen) paintZoomMenu(g, lay, s);
        if (keysOpen) paintKeys(g, lay, fm);
    }

    /** "[-  100%  +  [Reset]]": the same cells as the Minecraft-drawn zoom menu (the percentage is shown, not typed into). */
    private void paintZoomMenu(Graphics2D g, ShellLayout lay, Snapshot s) {
        Rect m = lay.zoomMenu();
        g.setColor(EDGE);
        g.fillRect(m.x(), m.y(), m.w(), m.h());
        g.setColor(TAB_ACTIVE);
        g.fillRect(m.x() + 1, m.y() + 1, m.w() - 2, m.h() - 2);
        drawGlyph(g, lay.zoomOut(), "-", hover.part() == Part.ZOOM_OUT, false);
        drawGlyph(g, lay.zoomIn(), "+", hover.part() == Part.ZOOM_IN, false);
        Rect v = lay.zoomValue();
        drawGlyph(g, v, s.zoomPercent() + "%", false, false);
        Rect r = lay.zoomReset();
        g.setColor(hover.part() == Part.ZOOM_RESET ? BUTTON_HOVER : TAB_IDLE);
        g.fillRect(r.x(), r.y(), r.w(), r.h());
        drawGlyph(g, r, "Reset", false, false);
    }

    /** A 9x9 pixel glyph ("1" = on) centred in {@code r}, like the Minecraft-drawn shell's icons. */
    private static void drawPixels(Graphics2D g, String[] glyph, Rect r, Color color) {
        g.setColor(color);
        int ox = r.x() + (r.w() - 9) / 2, oy = r.y() + (r.h() - 9) / 2;
        for (int row = 0; row < glyph.length; row++)
            for (int col = 0; col < glyph[row].length(); col++)
                if (glyph[row].charAt(col) == '1') g.fillRect(ox + col, oy + row, 1, 1);
    }

    private static final int KEYS_NAME_PCT = 30, KEYS_NOTE_PCT = 55;

    private int keysRowH(FontMetrics fm) { return Math.max(ShellLayout.KEYS_ROW, fm.getHeight() + 2); }

    private int keysVisibleRows(ShellLayout lay, FontMetrics fm) { return Math.max(1, lay.keysBody().h() / keysRowH(fm)); }

    /** The controls key map: same lines, columns and colours as the Minecraft-drawn panel. */
    private void paintKeys(Graphics2D g, ShellLayout lay, FontMetrics fm) {
        Rect p = lay.keysPanel();
        g.setColor(EDGE);
        g.fillRect(p.x(), p.y(), p.w(), p.h());
        g.setColor(TAB_ACTIVE);
        g.fillRect(p.x() + 1, p.y() + 1, p.w() - 2, p.h() - 2);
        drawText(g, fm, controlsTitle, p.x() + 6, p.y(), p.w() - ShellLayout.KEYS_CELL - 14, ShellLayout.KEYS_HEADER, TEXT);
        Rect close = lay.keysClose();
        drawGlyph(g, close, "x", hover.part() == Part.KEYS_CLOSE, false);
        List<ControlList.Line> lines = keysLines;
        int rowH = keysRowH(fm), rows = keysVisibleRows(lay, fm);
        keysScroll = ControlList.clampScroll(keysScroll, lines.size(), rows);
        Rect body = lay.keysBody();
        int nameX = body.x() + 2, keysX = body.x() + body.w() * KEYS_NAME_PCT / 100, noteX = body.x() + body.w() * KEYS_NOTE_PCT / 100;
        for (int i = 0; i < rows && keysScroll + i < lines.size(); i++) {
            ControlList.Line line = lines.get(keysScroll + i);
            int y = body.y() + i * rowH;
            switch (line.type()) {
                case HEADING -> drawText(g, fm, line.left(), nameX, y, body.w(), rowH, ACCENT);
                case EMPTY -> drawText(g, fm, line.left(), nameX, y, body.w(), rowH, TEXT_DIM);
                case ROW -> {
                    boolean note = !line.note().isEmpty();
                    drawText(g, fm, line.left(), nameX, y, keysX - nameX - 4, rowH, TEXT);
                    drawText(g, fm, line.right(), keysX, y, (note ? noteX : body.right()) - keysX - 4, rowH, line.warn() ? WARN : TEXT_DIM);
                    if (note) drawText(g, fm, line.note(), noteX, y, body.right() - noteX - 4, rowH, line.warn() ? WARN : TEXT_DIM);
                }
            }
        }
        if (lines.size() > rows) { // thin scroll thumb at the panel's right edge
            int track = rows * rowH, thumb = Math.max(8, track * rows / lines.size());
            int ty = body.y() + (track - thumb) * keysScroll / Math.max(1, lines.size() - rows);
            g.setColor(TEXT_DIM);
            g.fillRect(p.right() - 3, ty, 2, thumb);
        }
    }

    private void drawGlyph(Graphics2D g, Rect r, String glyph, boolean hovered, boolean danger) {
        drawGlyph(g, r, glyph, hovered, danger, true);
    }

    private void drawGlyph(Graphics2D g, Rect r, String glyph, boolean hovered, boolean danger, boolean enabled) {
        if (hovered && enabled) {
            g.setColor(danger ? CLOSE_HOVER : BUTTON_HOVER);
            g.fillRect(r.x(), r.y(), r.w(), r.h());
        }
        g.setColor(enabled ? TEXT : TEXT_DIM);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(glyph, r.x() + (r.w() - fm.stringWidth(glyph)) / 2, r.y() + (r.h() + fm.getAscent() - fm.getDescent()) / 2);
    }

    private static void drawText(Graphics2D g, FontMetrics fm, String text, int x, int y, int w, int h, Color color) {
        if (text == null || text.isEmpty() || w <= 0) return;
        String shown = text;
        if (fm.stringWidth(shown) > w) {
            while (!shown.isEmpty() && fm.stringWidth(shown + "\u2026") > w) shown = shown.substring(0, shown.length() - 1);
            shown += "\u2026";
        }
        g.setColor(color);
        g.drawString(shown, x, y + (h + fm.getAscent() - fm.getDescent()) / 2);
    }

    // ---- mouse

    /** Which window edges (bit 1 left, 2 top, 4 right, 8 bottom) the point is on, for resizing; 0 when none or maximized. */
    private int edgeAt(int x, int y) {
        if (maximized) return 0;
        int m = 0;
        if (x < RESIZE_MARGIN) m |= 1;
        if (y < RESIZE_MARGIN) m |= 2;
        if (x >= chrome.getWidth() - RESIZE_MARGIN) m |= 4;
        if (y >= chrome.getHeight() - RESIZE_MARGIN) m |= 8;
        return m;
    }

    private static int cursorFor(int mask) {
        return switch (mask) {
            case 1 -> Cursor.W_RESIZE_CURSOR;
            case 2 -> Cursor.N_RESIZE_CURSOR;
            case 4 -> Cursor.E_RESIZE_CURSOR;
            case 8 -> Cursor.S_RESIZE_CURSOR;
            case 3 -> Cursor.NW_RESIZE_CURSOR;
            case 6 -> Cursor.NE_RESIZE_CURSOR;
            case 9 -> Cursor.SW_RESIZE_CURSOR;
            case 12 -> Cursor.SE_RESIZE_CURSOR;
            default -> Cursor.DEFAULT_CURSOR;
        };
    }

    private final class Mouse extends MouseAdapter {
        private Hit hitAt(MouseEvent e) {
            return layout().hit(e.getX(), e.getY(), snapshot.active(), urlBarShown, zoomOpen, false, 0, keysOpen);
        }

        private int mods(MouseEvent e) { return AwtKeys.glfwMods(e.getModifiersEx()); }

        @Override public void mouseMoved(MouseEvent e) {
            Hit h = hitAt(e);
            boolean dock = dockRect().contains(e.getX(), e.getY());
            if (!h.equals(hover) || dock != hoverDock) {
                hover = h;
                hoverDock = dock;
                chrome.repaint();
            }
            chrome.setCursor(Cursor.getPredefinedCursor(cursorFor(edgeAt(e.getX(), e.getY()))));
            if (h.part() == Part.CONTENT) host.mouseMove(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), mods(e));
        }

        @Override public void mouseExited(MouseEvent e) {
            if (hover.part() != Part.NONE || hoverDock) { hover = Hit.NONE; hoverDock = false; chrome.repaint(); }
            if (!pageDragging) host.mouseExit(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()));
        }

        @Override public void mousePressed(MouseEvent e) {
            chrome.requestFocusInWindow();
            if (addressField.isVisible() && !addressField.getBounds().contains(e.getPoint())) { /* clicking elsewhere keeps the bar open, like the shell */ }
            if (e.getButton() == MouseEvent.BUTTON1) {
                int edge = edgeAt(e.getX(), e.getY());
                if (edge != 0) {
                    resizeMask = edge;
                    resizeStart = bounds();
                    pressScreen = e.getLocationOnScreen();
                    return;
                }
            }
            Hit h = hitAt(e);
            // the controls panel closes on a click anywhere else (its button toggles it itself)
            if (keysOpen && h.part() != Part.KEYS_PANEL && h.part() != Part.KEYS_CLOSE && h.part() != Part.KEYS_BUTTON) closeKeys();
            if (zoomOpen && !isZoomPart(h.part())) { zoomOpen = false; chrome.repaint(); } // the zoom button toggles it itself
            if (h.part() == Part.CONTENT) {
                int button = AwtKeys.mouseButton(e.getButton());
                if (button < 0 || pageButton >= 0) return;
                pageButton = button;
                pageClicks = Math.max(1, Math.min(3, e.getClickCount()));
                pageDragging = true;
                host.mousePress(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), button, pageClicks, mods(e));
                return;
            }
            if (e.getButton() == MouseEvent.BUTTON2 && h.part() == Part.TAB) { host.closeTab(h.index()); return; }
            if (e.getButton() != MouseEvent.BUTTON1) return;
            pressedDock = dockRect().contains(e.getX(), e.getY());
            pressedHit = h;
            if (pressedDock) return;
            if (h.part() == Part.TAB) { host.selectTab(h.index()); pressedHit = Hit.NONE; return; }
            if (h.part() == Part.DRAG || h.part() == Part.EDGE_RIGHT || h.part() == Part.EDGE_BOTTOM || h.part() == Part.CORNER) {
                if (e.getClickCount() == 2 && layout().tabBar().contains(e.getX(), e.getY())) { toggleMaximize(); pressedHit = Hit.NONE; return; }
                beginWindowDrag(e.getLocationOnScreen());
            }
        }

        @Override public void mouseDragged(MouseEvent e) {
            if (resizeMask != 0) { resize(e.getLocationOnScreen()); return; }
            if (pageDragging) { host.mouseMove(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), mods(e)); return; }
            if (windowDragging) {
                Point p = e.getLocationOnScreen();
                dragWindow(p.x, p.y);
            }
        }

        @Override public void mouseReleased(MouseEvent e) {
            if (resizeMask != 0 && e.getButton() == MouseEvent.BUTTON1) { resizeMask = 0; state.freeform(); return; }
            if (pageDragging && AwtKeys.mouseButton(e.getButton()) == pageButton) {
                host.mouseRelease(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), pageButton, pageClicks, mods(e));
                pageButton = -1;
                pageDragging = false;
                return;
            }
            if (e.getButton() != MouseEvent.BUTTON1) return;
            if (windowDragging) endWindowDrag();
            Hit down = pressedHit;
            boolean dock = pressedDock;
            pressedHit = Hit.NONE;
            pressedDock = false;
            if (dock && dockRect().contains(e.getX(), e.getY())) { host.dock(); return; }
            if (down.part() != Part.NONE && down.equals(hitAt(e)) && !(moved && down.part() == Part.DRAG)) activate(down);
        }

        @Override public void mouseWheelMoved(MouseWheelEvent e) {
            Part over = hitAt(e).part();
            if (over == Part.KEYS_PANEL || over == Part.KEYS_CLOSE) { // the controls panel scrolls its lines
                FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
                keysScroll = ControlList.clampScroll(keysScroll + (int) Math.signum(e.getPreciseWheelRotation()) * 3,
                        keysLines.size(), keysVisibleRows(layout(), fm));
                chrome.repaint();
                return;
            }
            if (over != Part.CONTENT) return; // the zoom menu swallows the wheel like the Minecraft-drawn shell
            int px = pagePx(e.getX(), lastContent.x()), py = pagePx(e.getY(), lastContent.y());
            if (e.isControlDown()) { // Ctrl+wheel zooms the page, like the shell
                host.shortcut(new Shortcuts.Match(e.getPreciseWheelRotation() < 0 ? Shortcuts.Action.ZOOM_IN : Shortcuts.Action.ZOOM_OUT, 0));
                return;
            }
            host.wheel(px, py, -e.getPreciseWheelRotation(), mods(e)); // AWT: negative = wheel turned up; the game's wheel: positive = up
        }
    }

    private static boolean isZoomPart(Part p) {
        return p == Part.ZOOM_BUTTON || p == Part.ZOOM_MENU || p == Part.ZOOM_OUT || p == Part.ZOOM_VALUE || p == Part.ZOOM_IN || p == Part.ZOOM_RESET;
    }

    private void resize(Point screen) {
        if (resizeStart == null || pressScreen == null) return;
        int dx = screen.x - pressScreen.x, dy = screen.y - pressScreen.y;
        int x = resizeStart.x(), y = resizeStart.y(), w = resizeStart.w(), h = resizeStart.h();
        if ((resizeMask & 4) != 0) w = resizeStart.w() + dx;
        if ((resizeMask & 8) != 0) h = resizeStart.h() + dy;
        if ((resizeMask & 1) != 0) { w = resizeStart.w() - dx; x = resizeStart.x() + dx; }
        if ((resizeMask & 2) != 0) { h = resizeStart.h() - dy; y = resizeStart.y() + dy; }
        if (w < ShellLayout.MIN_W) { if ((resizeMask & 1) != 0) x -= ShellLayout.MIN_W - w; w = ShellLayout.MIN_W; }
        if (h < ShellLayout.MIN_H) { if ((resizeMask & 2) != 0) y -= ShellLayout.MIN_H - h; h = ShellLayout.MIN_H; }
        frame.setBounds(x, y, w, h);
        maximized = false;
    }

    private void activate(Hit hit) {
        switch (hit.part()) {
            case TAB_CLOSE -> host.closeTab(hit.index());
            case NEW_TAB -> host.newTab();
            case BACK -> host.back();
            case FORWARD -> host.forward();
            case RELOAD -> host.reloadOrStop();
            case URL_BUTTON -> { if (urlBarShown) hideAddressBar(); else showAddressBar(); }
            case ZOOM_BUTTON -> { zoomOpen = !zoomOpen; if (zoomOpen) closeKeys(); chrome.repaint(); }
            case ZOOM_OUT -> host.shortcut(new Shortcuts.Match(Shortcuts.Action.ZOOM_OUT, 0));
            case ZOOM_IN -> host.shortcut(new Shortcuts.Match(Shortcuts.Action.ZOOM_IN, 0));
            case ZOOM_RESET -> host.shortcut(new Shortcuts.Match(Shortcuts.Action.ZOOM_RESET, 0));
            case KEYS_BUTTON -> toggleKeys();
            case KEYS_CLOSE -> closeKeys();
            case MINIMIZE -> frame.setExtendedState(JFrame.ICONIFIED);
            case MAXIMIZE -> toggleMaximize();
            case CLOSE -> host.closeSession();
            default -> { }
        }
    }

    // ---- keyboard

    private final class Keys extends KeyAdapter {
        @Override public void keyPressed(KeyEvent e) {
            int key = AwtKeys.toGlfw(e.getKeyCode(), e.getKeyLocation());
            if (key < 0) return;
            int mods = AwtKeys.glfwMods(e.getModifiersEx());
            if (key == toggleKey && mods == 0) { // the open/close key (F9): put the window away
                consumedKeys.add(key);
                host.hide();
                return;
            }
            if (key == controlsKey && mods == controlsMods) { // the controls key map's own key: shows or hides it
                consumedKeys.add(key);
                toggleKeys();
                return;
            }
            if (key == AwtKeys.GLFW_ESCAPE && mods == 0 && (keysOpen || zoomOpen)) { // Esc closes the open panel / menu first
                consumedKeys.add(key);
                if (keysOpen) closeKeys();
                else { zoomOpen = false; chrome.repaint(); }
                return;
            }
            Shortcuts.Match match = Shortcuts.match(key, mods, 24);
            if (match != null) {
                consumedKeys.add(key);
                if (match.action() == Shortcuts.Action.FOCUS_ADDRESS_BAR) showAddressBar();
                else host.shortcut(match);
                return;
            }
            PageKeys.Clip clip = PageKeys.clip(key, mods);
            if (clip != null) {
                consumedKeys.add(key);
                host.clip(clip == PageKeys.Clip.CUT);
                return;
            }
            host.keyPress(key, mods);
        }

        @Override public void keyReleased(KeyEvent e) {
            int key = AwtKeys.toGlfw(e.getKeyCode(), e.getKeyLocation());
            if (key < 0) return;
            if (consumedKeys.remove(key)) return; // a key this window handled is never half-delivered to the page
            host.keyRelease(key, AwtKeys.glfwMods(e.getModifiersEx()));
        }

        @Override public void keyTyped(KeyEvent e) {
            char c = e.getKeyChar();
            if (c == KeyEvent.CHAR_UNDEFINED || c < 32 || c == 127) return; // control chars are keys, not text (Enter is sent by the key press)
            if (e.isControlDown() && !e.isAltDown()) return; // Ctrl+letter is a shortcut, not text (AltGr reports Ctrl+Alt and does type)
            host.keyTyped(c, c == ' ' && e.isShiftDown() ? AwtKeys.GLFW_MOD_SHIFT : 0);
        }
    }

    /** For tests and diagnostics. */
    public ShellState state() { return state; }
}
