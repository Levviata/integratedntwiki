package com.levviata.integratedntwiki.shell.desktop;

import com.levviata.integratedntwiki.shell.FrameProbe;
import com.levviata.integratedntwiki.shell.ContextMenu;
import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.KeyRebind;
import com.levviata.integratedntwiki.shell.IconGlyphs;
import com.levviata.integratedntwiki.shell.PageKeys;
import com.levviata.integratedntwiki.shell.ScrollBar;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.WindowResize;
import com.levviata.integratedntwiki.shell.Tooltips;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import com.levviata.integratedntwiki.shell.Shortcuts;
import com.levviata.integratedntwiki.shell.TabOrder;
import com.levviata.integratedntwiki.shell.UrlBarState;
import com.levviata.integratedntwiki.shell.Zoom;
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
 * Also here, as in the Minecraft-drawn shell: find-in-page (Ctrl+F / Ctrl+G / Ctrl+Shift+G), the marker panel (Ctrl+D, Ctrl+Shift+O,
 * right-click menu on a row), the page, tab and marker context menus, the hover-to-reveal / pinned URL bar, tab drag-reorder, the
 * load-error page, F6 pane cycling and a typed zoom percentage. Zoom also works with Ctrl+wheel and Ctrl+plus/minus/0.
 * Not in this window: the autoscroll (middle-click) cursor.
 */
public final class DesktopShellWindow {
    /** What the window draws of the browser's state; published by the game each frame (immutable, so safe to hand across threads). */
    public record TabInfo(String title, boolean pinned, boolean loading, BufferedImage icon) {
        public TabInfo(String title, boolean pinned) { this(title, pinned, false, null); }
    }

    /** Why the page could not load, already in words (the game translates it): drawn over the page area like the Minecraft-drawn shell does. */
    public record ErrorInfo(String title, String why, String url, String code, String retry) {}

    public record Snapshot(List<TabInfo> tabs, int active, boolean canBack, boolean canForward, boolean loading,
                           String url, String title, String message, String dockLabel, int zoomPercent, ErrorInfo error, boolean pageHasMarkers) {
        public static final Snapshot EMPTY = new Snapshot(List.of(), 0, false, false, false, "", "", "", "Dock", 100, null, false);
    }

    public record MarkerRow(String id, String name, boolean here) {}

    /** What the marker panel shows. {@code open}: show the panel if it is closed; {@code rename}: the id of a marker whose name is to be edited now. */
    public record MarkerPanel(List<MarkerRow> rows, String title, String empty, String highlight, String rename, boolean open) {}

    private static final Color ERROR = new Color(0xFF5555);
    private static final Color BG = new Color(0x202020), EDGE = new Color(0x5A5A5A), TAB_BAR_BG = new Color(0x171717),
            TAB_ACTIVE = new Color(0x3A3A3A), TAB_IDLE = new Color(0x262626), TAB_HOVER = new Color(0x303030), PIN = new Color(0xD8A83A), TOOLBAR_BG = new Color(0x3A3A3A),
            BUTTON_HOVER = new Color(0x555555), CLOSE_HOVER = new Color(0xB02020), PAGE_BASE = new Color(0x101010),
            WARN = new Color(0xFF8A5C), TEXT = new Color(0xE6E6E6), TEXT_DIM = new Color(0x808080), ACCENT = new Color(0x4FA0FF), FIELD_BG = new Color(0x161616);
    private static final int MAX_SHELL_UNIT = 8; // same range as ShellScale.MAX_UNIT (the Minecraft-drawn shell)
    private static final int RESIZE_MARGIN = 5, DRAG_THRESHOLD = 4, DOCK_W = 22;

    private final DesktopHost host;
    private final JFrame frame = new JFrame();
    private final Chrome chrome = new Chrome();
    private final JTextField addressField = new JTextField();
    private final HintField findField = new HintField();
    private final JTextField zoomField = new JTextField(), markerField = new JTextField();
    private final UrlBarState urlBar = new UrlBarState();
    private final JWindow preview = new JWindow();
    private final SnapDrag drag = new SnapDrag();
    private final ShellState state = new ShellState();
    private final Set<Integer> consumedKeys = new HashSet<>();

    private volatile Snapshot snapshot = Snapshot.EMPTY;
    private volatile BufferedImage image;
    private final Object imageLock = new Object();
    private volatile boolean pageHasKeyboard;
    private volatile int contentPixelsW = 1, contentPixelsH = 1;
    private volatile double scale = 1.0;
    /** Pixels per shell unit (1..8): the size of the tabs and toolbar, not the page. Ctrl+wheel over the shell changes it, like the Minecraft-drawn shell. */
    private volatile int unit = 1;
    /** Width in screen pixels of the strip along each edge that resizes the window (config {@code resizeGrabSize}). */
    private volatile int resizeGrab = WindowResize.DEFAULT_GRAB;
    private volatile SnapSettings settings = SnapSettings.DEFAULTS;
    private volatile boolean onTop;
    /** The key (GLFW code) of the open/close hotkey, so it also hides the window when the global hotkey is not in use. */
    private volatile int toggleKey = -1;
    /** The controls key map's key (GLFW code and modifier mask), and the panel's state (AWT thread only, except where volatile). */
    private volatile int controlsKey = -1, controlsMods;
    private volatile List<ControlList.Line> keysLines = List.of();
    private boolean keysOpen, zoomOpen;
    private int keysScroll;
    /** The key mapping waiting for its new key (a click on its row started it), or null. */
    private String rebindId;
    private volatile String pressKeyLabel = "Press a key (Esc: unbind)";
    public void setPressKeyLabel(String label) { pressKeyLabel = label; }
    private volatile String pressPadLabel = "Press a controller button...";
    public void setPressPadLabel(String label) { pressPadLabel = label; }
    private volatile String resetPadLabel = "Reset Controller", resetKeysLabel = "Reset Mod Keybinds";
    public void setResetLabels(String controller, String keys) { resetPadLabel = controller; resetKeysLabel = keys; }
    /** Turns a tooltip language key ({@link Tooltips}) into the player's text, or null when there is none; set by the host (it owns the game's language). */
    private volatile java.util.function.Function<String, String> tipText = k -> null;
    public void setTooltipText(java.util.function.Function<String, String> translate) { tipText = translate; }
    private final AtomicBoolean repaintQueued = new AtomicBoolean();
    /** Runs only while a snap zone is waiting for its activation delay with the pointer held still (AWT sends no events then). */
    private final Timer snapTimer = new Timer(15, e -> snapTick());
    private Box snapArea;
    private boolean maximized, windowDragging, moved, pageDragging, previewShown;
    // find bar, marker panel, context menu, zoom field (AWT thread only)
    private boolean findOpen, zoomEditing, markerOpen, menuOpen;
    private String searchedText = "", markerTitle = "", markerEmpty = "", markerHighlight, markerRenameId;
    private List<MarkerRow> markerRows = List.of();
    private int markerScroll, menuHover = -1, dragTab = -1, shownActive = -1;
    private List<ContextMenu.Item> menuItems = List.of();
    /** First row and number of rows shown of a menu longer than the window (the tab list). */
    private int menuScroll, menuRows;
    /** A scroll bar being dragged with the left button, and where on its thumb it was grabbed. */
    private enum BarDrag { NONE, MENU, MARKERS, KEYS }
    private BarDrag barDrag = BarDrag.NONE;
    private int barGrab;
    private Rect menuBox = new Rect(0, 0, 0, 0);
    /** Where the last right-click went down (window units): menus opened by it appear there. */
    private Point lastRight = new Point(0, 0);
    /** The pointer inside the window (null: outside), for the URL bar's hover reveal. */
    private Point pointer;
    private int lastClickMods;
    private final Timer barTimer = new Timer(50, e -> barTick());
    private int pageButton = -1, pageClicks = 1, resizeMask;
    /** The pointer actually moved since the resize began (a plain click on the frame changes nothing). */
    private boolean resized;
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
        frame.setMinimumSize(new Dimension(ShellLayout.MIN_W * unit, ShellLayout.MIN_H * unit));
        frame.setBackground(BG);
        frame.setContentPane(chrome);
        chrome.setLayout(null);
        chrome.setFocusable(true);
        chrome.setFocusTraversalKeysEnabled(false); // Tab belongs to the page
        javax.swing.ToolTipManager.sharedInstance().setInitialDelay((int) Tooltips.DELAY_MS);
        chrome.setOpaque(true);
        chrome.add(addressField);
        addressField.setVisible(false);
        addressField.setBackground(FIELD_BG);
        addressField.setForeground(TEXT);
        addressField.setCaretColor(TEXT);
        addressField.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 4, 0, 4));
        addressField.addActionListener(e -> {
            consumedKeys.add(AwtKeys.GLFW_ENTER); // the key's release arrives after the focus moved: it is not the page's
            host.navigate(addressField.getText());
            hideAddressBar();
        });
        addressField.addKeyListener(new FieldKeys(() -> hideAddressBar(), null));
        for (JTextField f : new JTextField[]{findField, zoomField, markerField}) {
            chrome.add(f);
            f.setVisible(false);
            f.setBackground(FIELD_BG);
            f.setForeground(TEXT);
            f.setCaretColor(TEXT);
            f.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 4, 0, 4));
        }
        for (JTextField f : new JTextField[]{addressField, findField, zoomField, markerField}) {
            f.setFocusTraversalKeysEnabled(false);
            f.addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { setPageKeyboard(false); }
            });
        }
        findField.getDocument().addDocumentListener(new SimpleDocListener(this::liveFind));
        findField.addKeyListener(new FieldKeys(this::closeFind, shift -> findStep(!shift)));
        zoomField.addKeyListener(new FieldKeys(this::endZoomEdit, shift -> applyZoomText()));
        markerField.addKeyListener(new FieldKeys(this::cancelMarkerRename, shift -> commitMarkerRename()));

        Mouse mouse = new Mouse();
        chrome.addMouseListener(mouse);
        chrome.addMouseMotionListener(mouse);
        chrome.addMouseWheelListener(mouse);
        chrome.addKeyListener(new Keys());
        chrome.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { setPageKeyboard(true); }
            @Override public void focusLost(FocusEvent e) { if (!fieldFocused()) setPageKeyboard(false); }
        });
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { host.hide(); }
            @Override public void windowDeactivated(WindowEvent e) { setPageKeyboard(false); abandonDrag(); closeMenu(true); }
            @Override public void windowActivated(WindowEvent e) { if (!fieldFocused()) setPageKeyboard(true); }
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
    public FrameSink sink() {
        return new FrameSink() {
            @Override public void onFrame(ByteBuffer buffer, int w, int h, java.awt.Rectangle[] rects) { DesktopShellWindow.this.onFrame(buffer, w, h, rects); }
            @Override public void onCursor(String cefCursorName) { setPageCursor(cefCursorName); }
        };
    }

    /** The pointer shape the page last asked for and whether the pointer is over the page (AWT thread only). */
    private Cursor pageCursor = Cursor.getDefaultCursor();
    private boolean overPage;

    /** The page's cursor (Chromium's type name): shown while the pointer is over the page, never on the game window. Any thread. */
    private void setPageCursor(String cefCursorName) {
        int type = PageCursors.awtType(cefCursorName);
        SwingUtilities.invokeLater(() -> {
            // A "no cursor" request is ignored (see MCEFBrowser.setCursor): Chromium sends it on every key press in the page and the pointer would
            // stay hidden until the mouse moved again; the shape in use stays.
            if (type == PageCursors.NONE) return;
            pageCursor = Cursor.getPredefinedCursor(type);
            if (overPage) chrome.setCursor(pageCursor);
            FrameProbe.cursorShown(cefCursorName);
        });
    }

    public void publish(Snapshot next) {
        if (next.equals(snapshot)) return;
        snapshot = next;
        SwingUtilities.invokeLater(() -> {
            String t = next.title() == null || next.title().isBlank() ? "" : next.title() + " - ";
            frame.setTitle(t + "Integrated NT Wiki");
            if (urlBar.visible() && !addressField.isFocusOwner() && !addressField.getText().equals(next.url())) addressField.setText(next.url());
            if (shownActive != next.active()) { // another tab: the find bar, marker panel and menus belong to the tab they were opened on
                if (shownActive >= 0) tabChanged();
                shownActive = next.active();
            }
            chrome.repaint();
        });
    }

    private void tabChanged() {
        if (findOpen) closeFind(true);
        closeMarkerPanel(false);
        closeMenu(true);
        endZoomEdit();
    }

    public void setSettings(SnapSettings s) { settings = s; }

    /** Keep the window above other windows (including Minecraft) for as long as it is shown. Cheap to call every frame. */
    public void setOnTop(boolean on) {
        if (onTop == on) return;
        onTop = on;
        SwingUtilities.invokeLater(() -> { if (frame.isAlwaysOnTopSupported()) frame.setAlwaysOnTop(on); });
    }
    /**
     * Applies "always on top" to the native window again. AWT only talks to Windows when the property changes, so a window whose topmost
     * flag was lost (the game being clicked, a fullscreen game re-ordering windows) stayed behind although the property still said "on top".
     */
    public void reassertOnTop() {
        if (!onTop) return;
        SwingUtilities.invokeLater(() -> {
            if (!frame.isAlwaysOnTopSupported() || !frame.isVisible()) return;
            frame.setAlwaysOnTop(false);
            frame.setAlwaysOnTop(true);
        });
    }
    public void setToggleKey(int glfwKey) { toggleKey = glfwKey; }
    public void setControlsKey(int glfwKey, int glfwMods) { controlsKey = glfwKey; controlsMods = glfwMods; }
    private volatile String controlsTitle = "Controls";
    private volatile String zoomResetLabel = "Reset";
    public void setZoomResetLabel(String label) { zoomResetLabel = label; }
    public void setControlsTitle(String title) { controlsTitle = title; }
    public void setFindHint(String hint) { SwingUtilities.invokeLater(() -> findField.setHint(hint)); }

    /** Opens the controls key map with these lines (read by the game just now). */
    public void showControls(List<ControlList.Line> lines) {
        SwingUtilities.invokeLater(() -> {
            keysLines = lines;
            rebindId = null; // fresh lines: a controller row that waited has its button now
            zoomOpen = false;
            endZoomEdit();
            closeMarkerPanel(true);
            keysOpen = true;
            keysScroll = 0;
            layoutFields();
            chrome.repaint();
        });
    }

    private void closeKeys() {
        if (!keysOpen) return;
        keysOpen = false;
        endPadWait();
        rebindId = null;
        layoutFields();
        chrome.repaint();
    }

    /** A controller row that is waiting for a button stops waiting. */
    private void endPadWait() {
        if (rebindId != null && rebindId.startsWith(ControlList.Line.PAD_ID)) host.cancelPadCapture();
    }

    private void toggleKeys() {
        if (keysOpen) closeKeys();
        else host.controls();
    }

    public int contentPixelsW() { return contentPixelsW; }
    public int contentPixelsH() { return contentPixelsH; }
    /** Whether the page owns the keyboard (the window is active and the address field is not focused). */
    /** Whether the window is the active window (has the keyboard). Safe to ask from any thread. */
    public boolean isActive() { return frame.isActive(); }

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
        synchronized (imageLock) { // the AWT thread draws this image: without the lock it could draw half of the new frame (tearing)
            for (java.awt.Rectangle r : rects) {
                int x0 = Math.max(0, r.x), x1 = Math.min(w, r.x + r.width), y1 = Math.min(h, r.y + r.height);
                if (x1 <= x0) continue;
                for (int y = Math.max(0, r.y); y < y1; y++) {
                    in.position(y * w + x0);
                    in.get(pixels, y * w + x0, x1 - x0);
                }
            }
        }
        repaintSoon();
    }

    /** Repaints a rectangle given in shell units: {@code repaint(x, y, w, h)} wants component pixels, and the shell is drawn {@code unit} times larger. */
    private void repaintUnits(Rect r) {
        Box b = RepaintRegion.pixels(r.x(), r.y(), r.w(), r.h(), unit, chrome.getWidth(), chrome.getHeight());
        if (!b.isEmpty()) chrome.repaint(b.x(), b.y(), b.w(), b.h());
    }

    private void repaintSoon() {
        if (repaintQueued.getAndSet(true)) return;
        SwingUtilities.invokeLater(() -> {
            repaintQueued.set(false);
            repaintUnits(lastContent);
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
        if (!barTimer.isRunning()) barTimer.start();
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
        barTimer.stop();
        closeMenu(true);
        hidePreview();
        drag.cancel();
        state.cancelDrag();
        frame.setVisible(false);
    }

    public void dispose() {
        snapTimer.stop();
        barTimer.stop();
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
        if (r.zone().maximizes()) {
            // top edge = the same maximize as the button / double click, on the monitor the zone was measured against
            maximizeTo(snapArea != null ? snapArea : r.window(), free);
        } else if (r.zone().snapped()) {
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
            Box normal = bounds();
            maximizeTo(Desktop.monitorFor(monitors, normal).work(), normal);
            return;
        }
        state.freeform();
    }

    /** The one maximize: the window takes {@code work} (a monitor's work area) and {@code normal} is what restoring gives back. */
    private void maximizeTo(Box work, Box normal) {
        restoreBox = normal;
        frame.setBounds(work.x(), work.y(), work.w(), work.h());
        maximized = true;
        state.freeform(); // maximized is not "snapped": picking it up restores through restoreBox like any maximized window
    }

    // ---- geometry

    private int unitW() { return Math.max(1, chrome.getWidth() / unit); }
    private int unitH() { return Math.max(1, chrome.getHeight() / unit); }

    private ShellLayout layout() {
        return new ShellLayout(0, 0, unitW(), unitH(), snapshot.tabs().size()).withActive(snapshot.active()).withResizable(!maximized)
                .withGrab(WindowResize.units(resizeGrab, unit));
    }

    private void geometryChanged() {
        java.awt.geom.AffineTransform t = frame.getGraphicsConfiguration() == null ? null : frame.getGraphicsConfiguration().getDefaultTransform();
        scale = (t == null ? 1.0 : t.getScaleX()) * unit;
        Rect c = layout().content();
        contentPixelsW = Math.max(1, (int) Math.round(c.w() * scale));
        contentPixelsH = Math.max(1, (int) Math.round(c.h() * scale));
        layoutAddressField();
        layoutFields();
        if (frame.isVisible()) host.boundsChanged(bounds());
    }

    private Rect dockRect() {
        Rect t = layout().title();
        return new Rect(t.right() - DOCK_W, t.y() + 1, DOCK_W, t.h() - 2);
    }

    private void layoutAddressField() {
        Rect f = layout().urlField();
        addressField.setBounds(f.x() * unit, f.y() * unit, Math.max(0, f.w() - DOCK_W - 2) * unit, f.h() * unit);
    }

    /** Ctrl+L / F6 / the pane cycle: shows the URL bar (temporarily, unless pinned) with the caret in it. */
    private void showAddressBar() {
        urlBar.reveal();
        focusAddress();
    }

    /** The globe button: pins the bar (or unpins and hides it). */
    private void toggleAddressBar() {
        if (urlBar.toggle()) focusAddress();
        else { applyUrlBar(); if (addressField.isFocusOwner()) chrome.requestFocusInWindow(); }
    }

    private void focusAddress() {
        closeMarkerPanel(true);
        zoomOpen = false;
        endZoomEdit();
        addressField.setText(snapshot.url());
        applyUrlBar();
        addressField.requestFocusInWindow();
        addressField.selectAll();
        chrome.repaint();
    }

    private void hideAddressBar() {
        urlBar.dismissTemporary(); // a temporary reveal ends; a pinned bar stays
        applyUrlBar();
        chrome.requestFocusInWindow();
        chrome.repaint();
    }

    /** Shows or hides the address field to match the URL bar's state. */
    private void applyUrlBar() {
        boolean visible = urlBar.visible();
        if (addressField.isVisible() == visible) return;
        addressField.setVisible(visible);
        layoutAddressField();
        chrome.repaint();
    }

    /** Hover reveal / auto-hide, every 50 ms while the window is up (the rules are {@link UrlBarState}'s, as in the Minecraft-drawn shell). */
    private void barTick() {
        Point p = pointer;
        ShellLayout lay = layout();
        boolean inStrip = p != null && !menuOpen && !windowDragging && !pageDragging && resizeMask == 0 && lay.hoverZone().contains(p.x, p.y);
        boolean overBar = p != null && (lay.title().contains(p.x, p.y) || lay.urlButton().contains(p.x, p.y)
                || lay.zoomButton().contains(p.x, p.y) || lay.markerButton().contains(p.x, p.y));
        urlBar.update(inStrip, overBar, addressField.isFocusOwner(), System.currentTimeMillis());
        if (!urlBar.visible() && addressField.isFocusOwner()) chrome.requestFocusInWindow();
        applyUrlBar();
        if (urlBar.visible() && !addressField.isFocusOwner() && !addressField.getText().equals(snapshot.url())) addressField.setText(snapshot.url());
        if (snapshot.loading()) repaintUnits(lay.toolbar()); // the loading bar moves
    }

    /** Any of the window's own text fields has the keyboard (so the page does not). */
    private boolean fieldFocused() {
        return addressField.isFocusOwner() || findField.isFocusOwner() || zoomField.isFocusOwner() || markerField.isFocusOwner();
    }

    // ---- find in page

    private void openFind(boolean searchNow) {
        if (snapshot.tabs().isEmpty()) return;
        zoomOpen = false;
        endZoomEdit();
        closeMenu(true);
        findOpen = true;
        layoutFields();
        findField.requestFocusInWindow();
        findField.selectAll(); // like Chrome: the previous search text is selected, typing replaces it
        if (searchNow && !findField.getText().isEmpty()) runFind(true, false);
        chrome.repaint();
    }

    private void closeFind() { closeFind(false); }

    /** @param clear drop the highlight too (the tab changed under it); otherwise the current match stays selected, as in Chrome */
    private void closeFind(boolean clear) {
        if (!findOpen) return;
        findOpen = false;
        searchedText = "";
        layoutFields();
        host.stopFind(clear);
        if (findField.isFocusOwner()) chrome.requestFocusInWindow();
        chrome.repaint();
    }

    private void runFind(boolean forward, boolean next) {
        String text = findField.getText();
        if (text.isEmpty()) {
            host.stopFind(true);
            searchedText = "";
            return;
        }
        host.find(text, forward, next && text.equals(searchedText)); // "find next" only continues a search for this very text
        searchedText = text;
    }

    private void liveFind() {
        if (findOpen && !findField.getText().equals(searchedText)) runFind(true, false);
    }

    /** Ctrl+G / Ctrl+Shift+G / Enter in the bar: open it if it is closed, then go to the next / previous match. */
    private void findStep(boolean forward) {
        if (!findOpen) openFind(false);
        runFind(forward, true);
    }

    // ---- zoom value typed into the zoom menu

    private void beginZoomEdit() {
        if (zoomEditing) return;
        zoomEditing = true;
        zoomField.setText(String.valueOf(snapshot.zoomPercent()));
        zoomField.setForeground(TEXT);
        layoutFields();
        zoomField.requestFocusInWindow();
        zoomField.selectAll();
    }

    private void applyZoomText() {
        java.util.OptionalInt percent = Zoom.parsePercent(zoomField.getText());
        if (percent.isEmpty()) { zoomField.setForeground(WARN); return; } // not a zoom: stays open, in the warning colour
        host.zoomPercent(percent.getAsInt());
        endZoomEdit();
    }

    private void endZoomEdit() {
        if (!zoomEditing) return;
        zoomEditing = false;
        layoutFields();
        if (zoomField.isFocusOwner()) chrome.requestFocusInWindow();
        chrome.repaint();
    }

    // ---- marker panel

    /** The game's answer to {@link DesktopHost#markers}, {@link DesktopHost#markerAdd} and every change of the markers. */
    public void showMarkers(MarkerPanel data) {
        SwingUtilities.invokeLater(() -> {
            if (!markerOpen && !data.open()) return; // a change made while the panel is closed
            if (!markerOpen) { zoomOpen = false; endZoomEdit(); keysOpen = false; if (findOpen && findField.isFocusOwner()) chrome.requestFocusInWindow(); }
            markerOpen = true;
            markerRows = data.rows();
            markerTitle = data.title();
            markerEmpty = data.empty();
            markerHighlight = data.highlight();
            clampMarkerScroll();
            if (data.rename() != null) beginMarkerRename(data.rename());
            layoutFields();
            chrome.repaint();
        });
    }

    private void openMarkerPanel() {
        if (markerOpen) return;
        host.markers();
    }

    private void closeMarkerPanel(boolean commit) {
        if (markerRenameId != null) { if (commit) commitMarkerRename(); else cancelMarkerRename(); }
        if (!markerOpen) return;
        markerOpen = false;
        markerHighlight = null;
        layoutFields();
        chrome.repaint();
    }

    private int markerRowCount() { return markerOpen ? layout().markerRows(markerRows.size()) : 0; }

    private void clampMarkerScroll() {
        int size = markerRows.size();
        markerScroll = Math.max(0, Math.min(markerScroll, Math.max(0, size - layout().markerRows(size))));
    }

    private void beginMarkerRename(String id) {
        for (int i = 0; i < markerRows.size(); i++) {
            if (!markerRows.get(i).id().equals(id)) continue;
            int rows = layout().markerRows(markerRows.size());
            if (i < markerScroll) markerScroll = i; else if (i >= markerScroll + rows) markerScroll = i - rows + 1;
            clampMarkerScroll();
            markerRenameId = id;
            markerField.setText(markerRows.get(i).name());
            layoutFields();
            markerField.requestFocusInWindow();
            markerField.selectAll();
            return;
        }
    }

    private void commitMarkerRename() {
        String id = markerRenameId;
        if (id == null) return;
        markerRenameId = null;
        String name = markerField.getText();
        layoutFields();
        if (markerField.isFocusOwner()) chrome.requestFocusInWindow();
        if (!name.isBlank()) host.markerRename(id, name);
        chrome.repaint();
    }

    private void cancelMarkerRename() {
        if (markerRenameId == null) return;
        markerRenameId = null;
        layoutFields();
        if (markerField.isFocusOwner()) chrome.requestFocusInWindow();
        chrome.repaint();
    }

    private MarkerRow markerAt(int visibleIndex) {
        int i = markerScroll + visibleIndex;
        return i >= 0 && i < markerRows.size() ? markerRows.get(i) : null;
    }

    // ---- context menu (page, tab and marker menus; the game builds the rows and runs the chosen one)

    /** Shows a menu at the last right-click (the game builds the rows from what was clicked). */
    public void showMenu(List<ContextMenu.Item> items) {
        SwingUtilities.invokeLater(() -> {
            if (items.isEmpty()) return;
            FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
            int w = 0;
            for (ContextMenu.Item it : items) {
                if (it.isSeparator()) continue;
                w = Math.max(w, fm.stringWidth(it.label()) + (it.shortcut().isEmpty() ? 0 : 14 + fm.stringWidth(it.shortcut())));
            }
            menuItems = items;
            menuRows = ContextMenu.visibleRows(items.size(), unitH());
            menuScroll = 0;
            barDrag = BarDrag.NONE;
            if (menuRows < items.size()) w += ScrollBar.HIT_W; // room for the scroll bar beside the rows
            menuBox = ContextMenu.place(menuRows, w, lastRight.x, lastRight.y, unitW(), unitH());
            menuOpen = true;
            menuHover = -1;
            zoomOpen = false;
            endZoomEdit();
            layoutFields();
            chrome.repaint();
        });
    }

    private ScrollBar menuBar() {
        return new ScrollBar(menuBox.right() - ScrollBar.HIT_W - 1, menuBox.y() + ContextMenu.PAD_TOP, menuRows * ContextMenu.ITEM_H, menuItems.size(), menuRows);
    }

    /** The menu row (index into all rows) at the point, or -1; the scroll bar is not a row. */
    private int menuItemAt(double x, double y) {
        if (menuBar().contains(x, y)) return -1;
        int r = ContextMenu.itemAt(menuBox, menuRows, x, y);
        return r < 0 ? -1 : menuScroll + r;
    }

    private ScrollBar barOf(BarDrag which) {
        return switch (which) {
            case MENU -> menuBar();
            case MARKERS -> layout().markerBar(markerRows.size());
            case KEYS -> {
                FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
                ShellLayout lay = layout();
                int rows = keysVisibleRows(lay, fm);
                yield new ScrollBar(lay.keysPanel().right() - ScrollBar.HIT_W - 1, lay.keysBody().y(), rows * keysRowH(fm), keysLines.size(), rows);
            }
            case NONE -> new ScrollBar(0, 0, 0, 0, 0);
        };
    }

    private int barOffset(BarDrag which) {
        return switch (which) { case MENU -> menuScroll; case MARKERS -> markerScroll; case KEYS -> keysScroll; case NONE -> 0; };
    }

    private void setBarOffset(BarDrag which, int offset) {
        switch (which) {
            case MENU -> menuScroll = Math.max(0, Math.min(offset, Math.max(0, menuItems.size() - menuRows)));
            case MARKERS -> { markerScroll = offset; clampMarkerScroll(); layoutFields(); }
            case KEYS -> {
                FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
                keysScroll = ControlList.clampScroll(offset, keysLines.size(), keysVisibleRows(layout(), fm));
            }
            case NONE -> { }
        }
        chrome.repaint();
    }

    /** A left press on a scroll bar's strip: jumps there (or grabs the thumb) and starts following the pointer. */
    private boolean pressBar(BarDrag which, double y) {
        ScrollBar bar = barOf(which);
        barGrab = bar.grab(y, barOffset(which));
        barDrag = which;
        setBarOffset(which, bar.offsetAt(y, barGrab));
        return true;
    }

    private BarDrag barAt(double x, double y) {
        if (keysOpen && barOf(BarDrag.KEYS).contains(x, y)) return BarDrag.KEYS;
        if (markerOpen && barOf(BarDrag.MARKERS).contains(x, y)) return BarDrag.MARKERS;
        return BarDrag.NONE;
    }

    private void paintBar(Graphics2D g, ScrollBar bar, int offset, BarDrag which) {
        if (!bar.scrollable()) return;
        g.setColor(barDrag == which ? TEXT : TEXT_DIM);
        g.fillRect(bar.x() + (ScrollBar.HIT_W - ScrollBar.DRAW_W) / 2, bar.thumbTop(offset), ScrollBar.DRAW_W, bar.thumbLength());
    }

    /** @param tell the menu was dismissed without a choice (the game drops what it kept for it) */
    private void closeMenu(boolean tell) {
        if (!menuOpen) return;
        menuOpen = false;
        menuItems = List.of();
        layoutFields();
        chrome.repaint();
        if (tell) host.menuClosed();
    }

    // ---- fields' places

    /** Places the find, zoom and rename fields over their cells, and hides the ones whose cell is covered or not in use. */
    private void layoutFields() {
        ShellLayout lay = layout();
        boolean covered = keysOpen || markerOpen || menuOpen;
        place(findField, findOpen && !covered, lay.findField());
        place(zoomField, zoomOpen && zoomEditing && !keysOpen && !markerOpen, lay.zoomValue());
        Rect rename = markerRenameRect(lay);
        place(markerField, markerRenameId != null && markerOpen && rename != null, rename);
    }

    private void place(JTextField f, boolean visible, Rect r) {
        if (visible && r != null) f.setBounds(r.x() * unit, r.y() * unit, r.w() * unit, r.h() * unit);
        if (f.isVisible() != visible) f.setVisible(visible);
    }

    private Rect markerRenameRect(ShellLayout lay) {
        if (markerRenameId == null) return null;
        int rows = lay.markerRows(markerRows.size());
        for (int i = 0; i < rows && markerScroll + i < markerRows.size(); i++) {
            if (!markerRows.get(markerScroll + i).id().equals(markerRenameId)) continue;
            Rect r = lay.markerRow(rows, i);
            return new Rect(r.x() + 2, r.y() + 1, r.w() - 4, r.h() - 2);
        }
        return null;
    }

    /** Pane order for F6 / Shift+F6: the page, the address bar and (while open) the find bar. */
    private void cyclePanes(int direction) {
        int panes = findOpen ? 3 : 2;
        int current = addressField.isFocusOwner() ? 1 : findField.isFocusOwner() ? 2 : 0;
        switch (((current + direction) % panes + panes) % panes) {
            case 0 -> {
                if (addressField.isFocusOwner()) hideAddressBar();
                zoomOpen = false;
                endZoomEdit();
                chrome.requestFocusInWindow();
            }
            case 1 -> showAddressBar();
            default -> { findField.requestFocusInWindow(); findField.selectAll(); }
        }
    }

    // ---- small helpers for the fields

    /** A text field that shows a dim hint while empty. */
    private static final class HintField extends JTextField {
        private String hint = "";
        void setHint(String text) { hint = text == null ? "" : text; repaint(); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && !hint.isEmpty()) {
                g.setColor(TEXT_DIM);
                FontMetrics fm = g.getFontMetrics();
                g.drawString(hint, getInsets().left, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
            }
        }
    }

    private static final class SimpleDocListener implements javax.swing.event.DocumentListener {
        private final Runnable changed;
        SimpleDocListener(Runnable changed) { this.changed = changed; }
        @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { changed.run(); }
        @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { changed.run(); }
        @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { changed.run(); }
    }

    /** Esc and Enter for one of the window's fields, plus the shortcuts that also work while a field has the keyboard (find, panes). */
    private final class FieldKeys extends KeyAdapter {
        private final Runnable escape;
        private final java.util.function.Consumer<Boolean> enter;
        FieldKeys(Runnable escape, java.util.function.Consumer<Boolean> enter) { this.escape = escape; this.enter = enter; }

        @Override public void keyPressed(KeyEvent e) {
            int key = AwtKeys.toGlfw(e.getKeyCode(), e.getKeyLocation());
            if (key < 0) return;
            int mods = AwtKeys.glfwMods(e.getModifiersEx());
            if (key == AwtKeys.GLFW_ESCAPE && mods == 0) { consumedKeys.add(key); escape.run(); e.consume(); return; }
            if (enter != null && (key == AwtKeys.GLFW_ENTER || key == AwtKeys.GLFW_KP_ENTER) && (mods & ~AwtKeys.GLFW_MOD_SHIFT) == 0) {
                consumedKeys.add(key);
                enter.accept((mods & AwtKeys.GLFW_MOD_SHIFT) != 0);
                e.consume();
                return;
            }
            if (key == controlsKey && mods == controlsMods) { consumedKeys.add(key); toggleKeys(); e.consume(); return; }
            Shortcuts.Match match = Shortcuts.match(key, mods, 24);
            if (match == null) return;
            switch (match.action()) { // only the ones that make sense with a field focused; text editing keys stay the field's own
                case FIND, FIND_NEXT, FIND_PREVIOUS, CYCLE_PANES, CYCLE_PANES_REVERSE, FOCUS_ADDRESS_BAR, TOGGLE_MARKERS, ADD_MARKER -> {
                    consumedKeys.add(key);
                    runAction(match);
                    e.consume();
                }
                default -> { }
            }
        }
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
                g.scale(unit, unit);
                scale = g.getTransform().getScaleX(); // device pixels per shell unit (screen scaling x shell size)
                paintShell(g);
            } finally {
                g.dispose();
            }
        }

        /** The open menu is painted after the child fields, so the address bar and the other fields cannot draw over it. */
        @Override
        protected void paintChildren(Graphics g0) {
            super.paintChildren(g0);
            if (!menuOpen) return;
            Graphics2D g = (Graphics2D) g0.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(getFont().deriveFont(Font.PLAIN, 12f));
                g.scale(unit, unit);
                paintMenu(g, g.getFontMetrics());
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
            if (!lay.tabVisible(i)) continue;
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
                drawIcon(g, IconGlyphs.CLOSE, c, hover.part() == Part.TAB_CLOSE && hover.index() == i, false, true);
                right = c.x() - 2;
            }
            drawText(g, fm, info.title(), textX, t.y(), Math.max(0, right - textX), t.h(), TEXT);
        }
        if (lay.tabsOverflow()) drawIcon(g, IconGlyphs.CHEVRON_DOWN, lay.tabListButton(), hover.part() == Part.TAB_LIST, false, true);
        drawIcon(g, IconGlyphs.PLUS, lay.newTabButton(), hover.part() == Part.NEW_TAB, false, true);
        drawIcon(g, IconGlyphs.MINIMIZE, lay.minimizeButton(), hover.part() == Part.MINIMIZE, false, true);
        drawIcon(g, maximized ? IconGlyphs.RESTORE : IconGlyphs.MAXIMIZE, lay.maximizeButton(), hover.part() == Part.MAXIMIZE, false, true);
        drawIcon(g, IconGlyphs.CLOSE, lay.closeButton(), hover.part() == Part.CLOSE, true, true);

        Rect tool = lay.toolbar();
        g.setColor(TOOLBAR_BG);
        g.fillRect(tool.x(), tool.y(), tool.w(), tool.h());
        drawIcon(g, IconGlyphs.BACK, lay.back(), hover.part() == Part.BACK, false, s.canBack());
        drawIcon(g, IconGlyphs.FORWARD, lay.forward(), hover.part() == Part.FORWARD, false, s.canForward());
        drawIcon(g, s.loading() ? IconGlyphs.CLOSE : IconGlyphs.RELOAD, lay.reload(), hover.part() == Part.RELOAD, false, true);
        Rect title = lay.title();
        if (!urlBar.visible()) drawText(g, fm, s.title(), title.x(), title.y(), Math.max(0, title.w() - DOCK_W - 4), title.h(), TEXT);
        drawGlyph(g, dockRect(), "\u21F1", hoverDock, false);
        Rect urlButton = lay.urlButton();
        drawIcon(g, IconGlyphs.GLOBE, urlButton, hover.part() == Part.URL_BUTTON, false, true);
        if (urlBar.pinned()) { g.setColor(ACCENT); g.fillRect(urlButton.x() + 2, urlButton.bottom() - 2, urlButton.w() - 4, 2); } // pinned open
        Rect keysButton = lay.keysButton();
        if (hover.part() == Part.KEYS_BUTTON) { g.setColor(BUTTON_HOVER); g.fillRect(keysButton.x(), keysButton.y(), keysButton.w(), keysButton.h()); }
        drawPixels(g, IconGlyphs.KEYS, keysButton, TEXT);
        if (keysOpen) { g.setColor(ACCENT); g.fillRect(keysButton.x() + 2, keysButton.bottom() - 2, keysButton.w() - 4, 2); }
        Rect zoomButton = lay.zoomButton();
        if (hover.part() == Part.ZOOM_BUTTON) { g.setColor(BUTTON_HOVER); g.fillRect(zoomButton.x(), zoomButton.y(), zoomButton.w(), zoomButton.h()); }
        drawPixels(g, IconGlyphs.ZOOM, zoomButton, TEXT);
        // like the Minecraft-drawn shell: marked while this page is not at 100%, and while the menu is open
        if (zoomOpen || s.zoomPercent() != 100) { g.setColor(ACCENT); g.fillRect(zoomButton.x() + 2, zoomButton.bottom() - 2, zoomButton.w() - 4, 2); }
        Rect markerButton = lay.markerButton();
        drawIcon(g, IconGlyphs.MARKER, markerButton, hover.part() == Part.MARKER_BUTTON, false, true);
        // like Chrome's star: marked while this page has markers (and while the panel is open)
        if (markerOpen || s.pageHasMarkers()) { g.setColor(PIN); g.fillRect(markerButton.x() + 2, markerButton.bottom() - 2, markerButton.w() - 4, 2); }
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
        if (img != null) synchronized (imageLock) { g.drawImage(img, c.x(), c.y(), c.w(), c.h(), null); }
        if (s.error() != null) paintError(g, c, fm, s.error());
        if (s.message() != null && !s.message().isBlank()) {
            int mw = Math.min(c.w() - 8, fm.stringWidth(s.message()) + 12);
            g.setColor(new Color(0, 0, 0, 190));
            g.fillRect(c.x() + 4, c.bottom() - fm.getHeight() - 10, mw, fm.getHeight() + 6);
            drawText(g, fm, s.message(), c.x() + 10, c.bottom() - fm.getHeight() - 10, mw - 12, fm.getHeight() + 6, TEXT);
        }
        if (findOpen) paintFind(g, lay);
        if (zoomOpen) paintZoomMenu(g, lay, s);
        if (markerOpen) paintMarkers(g, lay, fm);
        if (keysOpen) paintKeys(g, lay, fm);
    }

    /** The page could not load: the error replaces the page area (same wording and layout as the Minecraft-drawn shell). */
    private void paintError(Graphics2D g, Rect c, FontMetrics fm, ErrorInfo e) {
        g.setColor(PAGE_BASE);
        g.fillRect(c.x(), c.y(), c.w(), c.h());
        int cx = c.x() + c.w() / 2, y = c.y() + Math.max(10, c.h() / 4), maxW = Math.max(40, c.w() - 24), line = 11;
        drawCentered(g, fm, e.title(), cx, y, ERROR);
        y += 16;
        StringBuilder row = new StringBuilder();
        for (String word : e.why().split(" ")) {
            if (row.length() > 0 && fm.stringWidth(row + " " + word) > maxW) {
                drawCentered(g, fm, row.toString(), cx, y, TEXT);
                y += line;
                row.setLength(0);
            }
            if (row.length() > 0) row.append(' ');
            row.append(word);
        }
        if (row.length() > 0) { drawCentered(g, fm, row.toString(), cx, y, TEXT); y += line; }
        y += 6;
        if (e.url() != null && !e.url().isEmpty()) drawCentered(g, fm, fit(fm, e.url(), maxW), cx, y, TEXT_DIM);
        y += 12;
        drawCentered(g, fm, fit(fm, e.code(), maxW), cx, y, TEXT_DIM); // the technical code, for reports
        y += 16;
        drawCentered(g, fm, e.retry(), cx, y, TEXT_DIM);
    }

    private static String fit(FontMetrics fm, String text, int maxWidth) {
        if (text == null || maxWidth <= 0) return "";
        String shown = text;
        if (fm.stringWidth(shown) > maxWidth) {
            while (!shown.isEmpty() && fm.stringWidth(shown + "...") > maxWidth) shown = shown.substring(0, shown.length() - 1);
            shown = shown.stripTrailing() + "...";
        }
        return shown;
    }

    private static void drawCentered(Graphics2D g, FontMetrics fm, String text, int cx, int y, Color color) {
        g.setColor(color);
        g.drawString(text, cx - fm.stringWidth(text) / 2, y + fm.getAscent());
    }

    private void paintFrame(Graphics2D g, Rect r, boolean focused) {
        g.setColor(focused ? ACCENT : EDGE);
        g.fillRect(r.x(), r.y(), r.w(), r.h());
        g.setColor(FIELD_BG);
        g.fillRect(r.x() + 1, r.y() + 1, r.w() - 2, r.h() - 2);
    }

    private void paintFind(Graphics2D g, ShellLayout lay) {
        Rect f = lay.findBar();
        g.setColor(EDGE);
        g.fillRect(f.x(), f.y(), f.w(), f.h());
        g.setColor(TAB_ACTIVE);
        g.fillRect(f.x() + 1, f.y() + 1, f.w() - 2, f.h() - 2);
        paintFrame(g, lay.findField(), findField.isFocusOwner());
        drawIcon(g, IconGlyphs.CHEVRON_UP, lay.findPrevious(), hover.part() == Part.FIND_PREVIOUS, false, true);
        drawIcon(g, IconGlyphs.CHEVRON_DOWN, lay.findNext(), hover.part() == Part.FIND_NEXT, false, true);
        drawIcon(g, IconGlyphs.CLOSE, lay.findClose(), hover.part() == Part.FIND_CLOSE, false, true);
    }

    /** "Markers (n)  [+]" and one row per marker; a gold tick marks those of the page being viewed. */
    private void paintMarkers(Graphics2D g, ShellLayout lay, FontMetrics fm) {
        clampMarkerScroll();
        int rows = lay.markerRows(markerRows.size());
        Rect p = lay.markerPanel(rows);
        g.setColor(EDGE);
        g.fillRect(p.x(), p.y(), p.w(), p.h());
        g.setColor(TAB_ACTIVE);
        g.fillRect(p.x() + 1, p.y() + 1, p.w() - 2, p.h() - 2);
        drawText(g, fm, markerTitle, p.x() + 6, p.y(), p.w() - ShellLayout.MARKER_CELL - 14, ShellLayout.MARKER_HEADER, TEXT);
        drawIcon(g, IconGlyphs.PLUS, lay.markerAdd(rows), hover.part() == Part.MARKER_ADD, false, true);
        if (markerRows.isEmpty()) {
            Rect r = lay.markerRow(rows, 0);
            drawText(g, fm, markerEmpty, r.x() + 6, r.y(), r.w() - 8, r.h(), TEXT_DIM);
            return;
        }
        for (int i = 0; i < rows && markerScroll + i < markerRows.size(); i++) {
            MarkerRow m = markerRows.get(markerScroll + i);
            Rect r = lay.markerRow(rows, i);
            boolean over = (hover.part() == Part.MARKER_ROW || hover.part() == Part.MARKER_DELETE) && hover.index() == i;
            boolean renaming = m.id().equals(markerRenameId);
            if (m.id().equals(markerHighlight)) { g.setColor(new Color(0x3A6EA5)); g.fillRect(r.x(), r.y(), r.w(), r.h()); }
            else if (over && !renaming) { g.setColor(BUTTON_HOVER); g.fillRect(r.x(), r.y(), r.w(), r.h()); }
            if (m.here()) { g.setColor(PIN); g.fillRect(r.x(), r.y() + 2, 2, r.h() - 4); }
            if (renaming) { paintFrame(g, new Rect(r.x() + 2, r.y() + 1, r.w() - 4, r.h() - 2), true); continue; }
            drawText(g, fm, m.name(), r.x() + 6, r.y(), r.w() - ShellLayout.MARKER_CELL - 10, r.h(), TEXT);
            Rect del = lay.markerDelete(rows, i);
            if (hover.part() == Part.MARKER_DELETE && hover.index() == i) { g.setColor(CLOSE_HOVER); g.fillRect(del.x(), del.y(), del.w(), del.h()); }
            drawPixels(g, IconGlyphs.CLOSE, del, over ? TEXT : TEXT_DIM);
        }
        paintBar(g, lay.markerBar(markerRows.size()), markerScroll, BarDrag.MARKERS);
    }

    private void paintMenu(Graphics2D g, FontMetrics fm) {
        Rect b = menuBox;
        g.setColor(EDGE);
        g.fillRect(b.x(), b.y(), b.w(), b.h());
        g.setColor(TAB_ACTIVE);
        g.fillRect(b.x() + 1, b.y() + 1, b.w() - 2, b.h() - 2);
        for (int r = 0; r < menuRows && menuScroll + r < menuItems.size(); r++) {
            int i = menuScroll + r;
            ContextMenu.Item it = menuItems.get(i);
            Rect row = ContextMenu.row(b, r);
            if (it.isSeparator()) {
                g.setColor(EDGE);
                g.fillRect(b.x() + 4, row.y() + row.h() / 2, b.w() - 8, 1);
                continue;
            }
            if (i == menuHover && it.enabled()) { g.setColor(BUTTON_HOVER); g.fillRect(row.x(), row.y(), row.w(), row.h()); }
            Color color = it.enabled() ? TEXT : TEXT_DIM;
            drawText(g, fm, it.label(), b.x() + ContextMenu.SIDE, row.y(), b.w(), row.h(), color);
            if (!it.shortcut().isEmpty()) drawText(g, fm, it.shortcut(), b.right() - ContextMenu.SIDE - fm.stringWidth(it.shortcut()), row.y(), b.w(), row.h(), TEXT_DIM);
        }
        paintBar(g, menuBar(), menuScroll, BarDrag.MENU);
    }

    private void drawIcon(Graphics2D g, String[] glyph, Rect r, boolean hovered, boolean danger, boolean enabled) {
        if (hovered && enabled) {
            g.setColor(danger ? CLOSE_HOVER : BUTTON_HOVER);
            g.fillRect(r.x(), r.y(), r.w(), r.h());
        }
        drawPixels(g, glyph, r, enabled ? TEXT : new Color(0x555555));
    }

    /** "[-  100%  +  [Reset]]": the same cells as the Minecraft-drawn zoom menu (click the percentage to type one). */
    private void paintZoomMenu(Graphics2D g, ShellLayout lay, Snapshot s) {
        Rect m = lay.zoomMenu();
        g.setColor(EDGE);
        g.fillRect(m.x(), m.y(), m.w(), m.h());
        g.setColor(TAB_ACTIVE);
        g.fillRect(m.x() + 1, m.y() + 1, m.w() - 2, m.h() - 2);
        drawIcon(g, IconGlyphs.MINUS, lay.zoomOut(), hover.part() == Part.ZOOM_OUT, false, true);
        drawIcon(g, IconGlyphs.PLUS, lay.zoomIn(), hover.part() == Part.ZOOM_IN, false, true);
        Rect v = lay.zoomValue();
        if (zoomEditing) paintFrame(g, v, true);
        else drawGlyph(g, v, s.zoomPercent() + "%", hover.part() == Part.ZOOM_VALUE, false); // click: type a percentage
        Rect r = lay.zoomReset();
        g.setColor(hover.part() == Part.ZOOM_RESET ? BUTTON_HOVER : TAB_IDLE);
        g.fillRect(r.x(), r.y(), r.w(), r.h());
        drawGlyph(g, r, zoomResetLabel, false, false);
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
        drawIcon(g, IconGlyphs.CLOSE, close, hover.part() == Part.KEYS_CLOSE, false, true);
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
                    Rect reset = lay.keysRowReset(y, rowH);
                    int limit = line.rebindable() ? reset.x() - 2 : body.right(); // the row's own reset button takes its right end
                    drawText(g, fm, line.left(), nameX, y, keysX - nameX - 4, rowH, TEXT);
                    boolean waiting = line.rebindable() && line.id().equals(rebindId);
                    drawText(g, fm, waiting ? (line.padRow() ? pressPadLabel : pressKeyLabel) : line.right(), keysX, y, (note ? noteX : limit) - keysX - 4, rowH, waiting ? ACCENT : line.warn() ? WARN : TEXT_DIM);
                    if (note) drawText(g, fm, line.note(), noteX, y, limit - noteX - 4, rowH, line.warn() ? WARN : TEXT_DIM);
                    if (line.rebindable()) {
                        boolean over = pointer != null && reset.contains(pointer.x, pointer.y);
                        g.setColor(over ? BUTTON_HOVER : TAB_IDLE);
                        g.fillRect(reset.x(), reset.y(), reset.w(), reset.h());
                        drawText(g, fm, "R", reset.x() + Math.max(0, (reset.w() - fm.stringWidth("R")) / 2), y, reset.w(), rowH, over ? TEXT : TEXT_DIM);
                    }
                }
            }
        }
        paintBar(g, new ScrollBar(p.right() - ScrollBar.HIT_W - 1, body.y(), rows * rowH, lines.size(), rows), keysScroll, BarDrag.KEYS);
        paintFooterButton(g, fm, lay.keysResetPad(), resetPadLabel);
        paintFooterButton(g, fm, lay.keysResetKeys(), resetKeysLabel);
    }

    private void paintFooterButton(Graphics2D g, FontMetrics fm, Rect r, String label) {
        boolean over = pointer != null && r.contains(pointer.x, pointer.y);
        g.setColor(EDGE);
        g.fillRect(r.x(), r.y(), r.w(), r.h());
        g.setColor(over ? BUTTON_HOVER : TAB_IDLE);
        g.fillRect(r.x() + 1, r.y() + 1, r.w() - 2, r.h() - 2);
        drawText(g, fm, label, r.x() + Math.max(3, (r.w() - fm.stringWidth(label)) / 2), r.y(), r.w() - 6, r.h(), TEXT);
    }

    /** The line under a point of the controls panel, or -1 over the footer, a row's reset button or empty space. */
    private int keysRowAt(ShellLayout lay, FontMetrics fm, int x, int y) {
        Rect body = lay.keysBody();
        int rowH = keysRowH(fm);
        if (y < body.y() || y >= body.y() + keysVisibleRows(lay, fm) * rowH) return -1;
        int i = KeyRebind.lineAt(y, body.y(), rowH, keysScroll, keysLines.size());
        if (i < 0) return -1;
        int top = body.y() + (y - body.y()) / rowH * rowH;
        return keysLines.get(i).rebindable() && lay.keysRowReset(top, rowH).contains(x, y) ? -1 : i;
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

    // ---- tooltips (the texts and what they belong to are shell/Tooltips; the Minecraft-drawn window shows the same ones)

    private String tip(String key) {
        if (key == null) return null;
        String text = tipText.apply(key);
        return text == null || text.equals(key) || text.isEmpty() ? null : text;
    }

    /** Sets Swing's own tooltip for what the pointer is over (it shows it after the delay and hides it when the pointer moves on). */
    private void updateTip(MouseEvent e, Hit h, boolean overDock) {
        String text = null;
        if (!menuOpen && rebindId == null && !windowDragging && !pageDragging) {
            Snapshot s = snapshot;
            FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
            if (overDock) {
                text = s.dockLabel();
            } else if (h.part() == Part.TAB) {
                if (h.index() >= 0 && h.index() < s.tabs().size()) text = s.tabs().get(h.index()).title();
            } else if (h.part() == Part.KEYS_PANEL) {
                int i = keysRowAt(layout(), fm, e.getX(), e.getY());
                ControlList.Line line = i < 0 ? null : keysLines.get(i);
                text = tip(Tooltips.rowKey(line));
                if (text != null && line.warn() && !line.note().isEmpty()) text += "\n" + line.note(); // a clash: say with what
                if (text != null && Tooltips.rebindHint(line)) { String hint = tip(Tooltips.REBIND_KEY); if (hint != null) text += "\n" + hint; }
            } else {
                boolean flag = switch (h.part()) {
                    case MAXIMIZE -> maximized;
                    case RELOAD -> s.loading();
                    case URL_BUTTON -> urlBar.pinned();
                    default -> false;
                };
                text = tip(Tooltips.partKey(h.part(), flag));
            }
            if (text != null && !text.isEmpty()) {
                FontMetrics tfm = chrome.getFontMetrics(chrome.getFont());
                StringBuilder html = new StringBuilder("<html>");
                String sep = "";
                for (String l : Tooltips.wrap(text, 260, tfm::stringWidth)) {
                    html.append(sep).append(l.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"));
                    sep = "<br>";
                }
                text = html.toString();
            }
        }
        if (text != null && text.isEmpty()) text = null;
        if (!java.util.Objects.equals(text, chrome.getToolTipText())) chrome.setToolTipText(text);
    }

    // ---- mouse

    /**
     * Which window edges ({@link WindowResize} bits: 1 left, 2 top, 4 right, 8 bottom) the point (window pixels) is on, for resizing;
     * 0 when none or maximized. The grab frame is the shell's own frame ({@code ShellLayout.FRAME} units, so it grows with the shell size)
     * but never thinner than {@link #RESIZE_MARGIN} pixels (the configurable wider strip is the layout's, see {@link ShellLayout#withGrab}), and the corners are grabbed along the frame as well as in the corner square.
     * The Minecraft-drawn shell uses the same rules ({@link ShellLayout#resizeEdges}).
     */
    private int edgeAt(int x, int y) {
        if (maximized) return 0;
        int band = Math.max(RESIZE_MARGIN, ShellLayout.FRAME * unit);
        int arm = Math.max(ShellLayout.CORNER * unit, 2 * band);
        return WindowResize.edges(x, y, 0, 0, chrome.getWidth(), chrome.getHeight(), band, arm);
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
        /** The event in shell units (what the layout and every hit test speak); the raw one is only for the window-edge test, which is in pixels. */
        private MouseEvent units(MouseEvent e) {
            int u = unit;
            if (u == 1) return e;
            int x = e.getX() / u, y = e.getY() / u;
            if (e instanceof MouseWheelEvent w) {
                return new MouseWheelEvent(w.getComponent(), w.getID(), w.getWhen(), w.getModifiersEx(), x, y, w.getXOnScreen(), w.getYOnScreen(),
                        w.getClickCount(), w.isPopupTrigger(), w.getScrollType(), w.getScrollAmount(), w.getWheelRotation(), w.getPreciseWheelRotation());
            }
            return new MouseEvent(e.getComponent(), e.getID(), e.getWhen(), e.getModifiersEx(), x, y, e.getXOnScreen(), e.getYOnScreen(),
                    e.getClickCount(), e.isPopupTrigger(), e.getButton());
        }

        private Hit hitAt(MouseEvent e) {
            if (menuOpen && menuBox.contains(e.getX(), e.getY())) return Hit.NONE; // the menu is over everything; it handles itself
            return layout().hit(e.getX(), e.getY(), snapshot.active(), urlBar.visible(), zoomOpen, findOpen, markerRowCount(), keysOpen);
        }

        private int mods(MouseEvent e) { return AwtKeys.glfwMods(e.getModifiersEx()); }

        @Override public void mouseMoved(MouseEvent raw) {
            MouseEvent e = units(raw);
            pointer = e.getPoint();
            if (menuOpen) {
                int item = menuItemAt(e.getX(), e.getY());
                if (item != menuHover) { menuHover = item; chrome.repaint(); }
            }
            Hit h = hitAt(e);
            boolean dock = dockRect().contains(e.getX(), e.getY());
            if (!h.equals(hover) || dock != hoverDock) {
                hover = h;
                hoverDock = dock;
                chrome.repaint();
            }
            if (keysOpen && h.part() == Part.KEYS_PANEL) chrome.repaint(); // the reset buttons light up under the pointer
            updateTip(e, h, dock);
            int edges = edgeAt(raw.getX(), raw.getY());
            if (edges == 0 && !menuOpen && h.part().isResize()) edges = h.part().resizeEdges(); // the wider strip, where no control is
            overPage = edges == 0 && h.part() == Part.CONTENT && !menuOpen;
            chrome.setCursor(overPage ? pageCursor : Cursor.getPredefinedCursor(cursorFor(edges))); // over the page: the cursor the page asked for
            if (h.part() == Part.CONTENT && !menuOpen) host.mouseMove(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), mods(e));
        }

        @Override public void mouseExited(MouseEvent raw) {
            MouseEvent e = units(raw);
            if (!chrome.contains(raw.getPoint())) pointer = null; // moving onto a field (a child) is not leaving the window
            chrome.setToolTipText(null);
            overPage = false;
            if (hover.part() != Part.NONE || hoverDock) { hover = Hit.NONE; hoverDock = false; chrome.repaint(); }
            if (!pageDragging) host.mouseExit(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()));
        }

        @Override public void mousePressed(MouseEvent raw) {
            MouseEvent e = units(raw);
            pointer = e.getPoint();
            lastClickMods = e.getModifiersEx();
            chrome.requestFocusInWindow();
            if (menuOpen) { // the menu takes the click: a row runs on left click, anything else only closes it
                boolean inside = menuBox.contains(e.getX(), e.getY());
                if (e.getButton() == MouseEvent.BUTTON1 && menuBar().contains(e.getX(), e.getY())) { pressBar(BarDrag.MENU, e.getY()); return; } // its scroll bar scrolls, the menu stays
                int item = menuItemAt(e.getX(), e.getY());
                if (inside && item < 0) return;
                if (inside && menuItems.get(item).isSeparator()) return; // a separator line is not a choice: the menu stays
                boolean choose = e.getButton() == MouseEvent.BUTTON1 && ContextMenu.choosable(menuItems, item);
                menuOpen = false;
                menuItems = List.of();
                layoutFields();
                chrome.repaint();
                if (choose) host.menuChoose(item); else host.menuClosed();
                if (e.getButton() != MouseEvent.BUTTON3 || inside) return; // a right-click elsewhere goes on: it opens the new menu
            }
            if (e.getButton() == MouseEvent.BUTTON1) { // the key map's and the marker list's scroll bars
                BarDrag bar = barAt(e.getX(), e.getY());
                if (bar != BarDrag.NONE) { pressBar(bar, e.getY()); return; }
            }
            if (e.getButton() == MouseEvent.BUTTON1) {
                int edge = edgeAt(raw.getX(), raw.getY());
                if (edge == 0) { // beyond the frame the strip is as wide as the config says, but a tab, button or panel there still gets the click
                    Hit strip = hitAt(e);
                    if (strip.part().isResize()) edge = strip.part().resizeEdges();
                }
                if (edge != 0) {
                    resizeMask = edge;
                    resized = false;
                    resizeStart = bounds();
                    pressScreen = e.getLocationOnScreen();
                    return;
                }
            }
            Hit h = hitAt(e);
            // the controls panel closes on a click anywhere else (its button toggles it itself)
            if (keysOpen && h.part() != Part.KEYS_PANEL && h.part() != Part.KEYS_CLOSE && h.part() != Part.KEYS_BUTTON) closeKeys();
            if (zoomOpen && !isZoomPart(h.part())) { zoomOpen = false; endZoomEdit(); chrome.repaint(); } // the zoom button toggles it itself
            if (markerRenameId != null) commitMarkerRename(); // a click elsewhere ends the edit (the typed name is kept)
            if (markerOpen && !isMarkerPart(h.part()) && h.part() != Part.MARKER_BUTTON) closeMarkerPanel(true);
            if (h.part() == Part.KEYS_PANEL) { // a key mapping's row: the next key pressed becomes its key
                if (e.getButton() == MouseEvent.BUTTON1) {
                    FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
                    ShellLayout lay = layout();
                    int rowH = keysRowH(fm);
                    Rect body = lay.keysBody();
                    endPadWait();
                    rebindId = null;
                    if (lay.keysResetPad().contains(e.getX(), e.getY())) { host.resetController(); chrome.repaint(); return; }
                    if (lay.keysResetKeys().contains(e.getX(), e.getY())) { host.resetKeys(); chrome.repaint(); return; }
                    if (e.getY() < body.y() || e.getY() >= body.y() + keysVisibleRows(lay, fm) * rowH) return;
                    int i = KeyRebind.lineAt(e.getY(), body.y(), rowH, keysScroll, keysLines.size());
                    ControlList.Line line = i < 0 ? null : keysLines.get(i);
                    int top = body.y() + (e.getY() - body.y()) / rowH * rowH;
                    if (line != null && line.rebindable() && lay.keysRowReset(top, rowH).contains(e.getX(), e.getY())) { host.resetRow(line.id()); chrome.repaint(); return; }
                    rebindId = line != null && line.rebindable() ? line.id() : null;
                    if (line != null && line.padRow()) host.capturePad(line.id()); // the next controller press is the new button
                    chrome.repaint();
                }
                return;
            }
            if (h.part() == Part.CONTENT) {
                int button = AwtKeys.mouseButton(e.getButton());
                if (button < 0 || pageButton >= 0) return;
                if (e.getButton() == MouseEvent.BUTTON3) lastRight = e.getPoint(); // the page menu Chromium asks for opens here
                pageButton = button;
                pageClicks = Math.max(1, Math.min(3, e.getClickCount()));
                pageDragging = true;
                host.mousePress(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), button, pageClicks, mods(e));
                return;
            }
            if (e.getButton() == MouseEvent.BUTTON1 && h.part() == Part.TAB_LIST) lastRight = e.getPoint(); // the tab list drops from the pointer
            if (e.getButton() == MouseEvent.BUTTON2 && h.part() == Part.TAB) { host.closeTab(h.index()); return; }
            if (e.getButton() == MouseEvent.BUTTON3) { // the shell's own menus: a tab's, a marker row's
                lastRight = e.getPoint();
                if (h.part() == Part.TAB || h.part() == Part.TAB_CLOSE) host.tabMenu(h.index());
                else if (h.part() == Part.MARKER_ROW || h.part() == Part.MARKER_DELETE) {
                    MarkerRow m = markerAt(h.index());
                    if (m != null) host.markerMenu(m.id());
                }
                return;
            }
            if (e.getButton() != MouseEvent.BUTTON1) return;
            pressedDock = dockRect().contains(e.getX(), e.getY());
            pressedHit = h;
            if (pressedDock) return;
            if (h.part() == Part.TAB) { host.selectTab(h.index()); pressedHit = Hit.NONE; dragTab = h.index(); return; } // like Chrome: selected on press, draggable
            if (h.part() == Part.DRAG || h.part().isResize()) { // a resize region that edgeAt did not take (it only misses at the very edge of a hand-sized window): moves the window
                if (e.getClickCount() == 2 && layout().tabBar().contains(e.getX(), e.getY())) { toggleMaximize(); pressedHit = Hit.NONE; return; }
                beginWindowDrag(e.getLocationOnScreen());
            }
        }

        @Override public void mouseDragged(MouseEvent raw) {
            MouseEvent e = units(raw);
            pointer = e.getPoint();
            if (barDrag != BarDrag.NONE) { setBarOffset(barDrag, barOf(barDrag).offsetAt(e.getY(), barGrab)); return; }
            if (dragTab >= 0) { dragTabTo(e.getX()); return; }
            if (resizeMask != 0) { resize(e.getLocationOnScreen()); return; }
            if (pageDragging) { host.mouseMove(pagePx(e.getX(), lastContent.x()), pagePx(e.getY(), lastContent.y()), mods(e)); return; }
            if (windowDragging) {
                Point p = e.getLocationOnScreen();
                dragWindow(p.x, p.y);
            }
        }

        @Override public void mouseReleased(MouseEvent raw) {
            MouseEvent e = units(raw);
            if (e.getButton() == MouseEvent.BUTTON1 && barDrag != BarDrag.NONE) { barDrag = BarDrag.NONE; chrome.repaint(); return; }
            if (e.getButton() == MouseEvent.BUTTON1 && dragTab >= 0) { dragTab = -1; return; }
            if (resizeMask != 0 && e.getButton() == MouseEvent.BUTTON1) {
                resizeMask = 0;
                if (resized) state.freeform(); // a click on the frame that never moved leaves a snapped window snapped
                resized = false;
                return;
            }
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

        @Override public void mouseWheelMoved(MouseWheelEvent rawWheel) {
            MouseWheelEvent e = (MouseWheelEvent) units(rawWheel);
            if (menuOpen) { // the wheel scrolls a long menu (the tab list) and closes a short one, like the Minecraft-drawn shell
                if (menuRows < menuItems.size()) setBarOffset(BarDrag.MENU, menuScroll + (int) Math.signum(e.getPreciseWheelRotation()) * 3);
                else closeMenu(true);
                return;
            }
            Part over = hitAt(e).part();
            if (isMarkerPart(over)) { // the marker panel scrolls its list
                markerScroll += (int) Math.signum(e.getPreciseWheelRotation());
                clampMarkerScroll();
                layoutFields();
                chrome.repaint();
                return;
            }
            if (over == Part.KEYS_PANEL || over == Part.KEYS_CLOSE) { // the controls panel scrolls its lines
                FontMetrics fm = chrome.getFontMetrics(chrome.getFont().deriveFont(Font.PLAIN, 12f));
                keysScroll = ControlList.clampScroll(keysScroll + (int) Math.signum(e.getPreciseWheelRotation()) * 3,
                        keysLines.size(), keysVisibleRows(layout(), fm));
                chrome.repaint();
                return;
            }
            if (over != Part.CONTENT) {
                // Ctrl+wheel over the shell (not over the page, where it zooms the page, nor the zoom menu / find bar, which swallow the wheel)
                // sizes the shell itself, like the Minecraft-drawn shell
                boolean overlay = (isZoomPart(over) && over != Part.ZOOM_BUTTON) || over == Part.FIND_BAR || over == Part.FIND_FIELD
                        || over == Part.FIND_PREVIOUS || over == Part.FIND_NEXT || over == Part.FIND_CLOSE;
                if (e.isControlDown() && over != Part.NONE && !overlay && e.getPreciseWheelRotation() != 0) {
                    changeShellSize(e.getPreciseWheelRotation() < 0 ? 1 : -1); // AWT: negative = wheel turned up = bigger
                }
                return;
            }
            int px = pagePx(e.getX(), lastContent.x()), py = pagePx(e.getY(), lastContent.y());
            if (e.isControlDown()) { // Ctrl+wheel zooms the page, like the shell
                host.shortcut(new Shortcuts.Match(e.getPreciseWheelRotation() < 0 ? Shortcuts.Action.ZOOM_IN : Shortcuts.Action.ZOOM_OUT, 0));
                return;
            }
            host.wheel(px, py, -e.getPreciseWheelRotation(), mods(e)); // AWT: negative = wheel turned up; the game's wheel: positive = up
        }
    }

    private static boolean isMarkerPart(Part p) {
        return p == Part.MARKER_PANEL || p == Part.MARKER_ADD || p == Part.MARKER_ROW || p == Part.MARKER_DELETE;
    }

    /** The dragged tab follows the pointer: to the slot under it (pinned and unpinned tabs keep to their own group). */
    private void dragTabTo(int x) {
        Snapshot s = snapshot;
        ShellLayout lay = layout();
        int count = s.tabs().size();
        if (dragTab < 0 || dragTab >= count) { dragTab = -1; return; }
        int pinned = 0;
        for (TabInfo t : s.tabs()) if (t.pinned()) pinned++;
        int target = TabOrder.clamp(s.tabs().get(dragTab).pinned(), lay.firstVisibleTab() + TabOrder.slotAt(x, lay.tab(lay.firstVisibleTab()).x(), lay.tabWidth(), lay.visibleTabs()), pinned, count);
        if (target == dragTab) return;
        host.moveTab(dragTab, target);
        dragTab = target; // the game applies the moves in order, so this is where the tab is by the time the next one runs
    }

    private static boolean isZoomPart(Part p) {
        return p == Part.ZOOM_BUTTON || p == Part.ZOOM_MENU || p == Part.ZOOM_OUT || p == Part.ZOOM_VALUE || p == Part.ZOOM_IN || p == Part.ZOOM_RESET;
    }

    /** Sets the shell size from the shared setting (the game calls this when the window is made and whenever the setting changes). */
    public void setResizeGrab(int pixels) {
        resizeGrab = Math.max(WindowResize.MIN_GRAB, Math.min(WindowResize.MAX_GRAB, pixels));
    }

    public void setShellUnit(int value) {
        SwingUtilities.invokeLater(() -> { if (Math.max(1, Math.min(MAX_SHELL_UNIT, value)) != unit) applyUnit(value); });
    }

    private void changeShellSize(int direction) {
        int next = Math.max(1, Math.min(MAX_SHELL_UNIT, unit + direction));
        if (next == unit) return;
        applyUnit(next);
        host.shellSizeChanged(next);
    }

    /** One place that follows the unit: the window's smallest size, the fields' text size, the page area, the picture. */
    private void applyUnit(int value) {
        unit = Math.max(1, Math.min(MAX_SHELL_UNIT, value));
        frame.setMinimumSize(new Dimension(ShellLayout.MIN_W * unit, ShellLayout.MIN_H * unit));
        for (JTextField f : new JTextField[]{addressField, findField, zoomField, markerField}) {
            f.setFont(f.getFont().deriveFont(12f * unit));
            f.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 4 * unit, 0, 4 * unit));
        }
        geometryChanged();
        chrome.repaint();
    }

    private void resize(Point screen) {
        if (resizeStart == null || pressScreen == null) return;
        int dx = screen.x - pressScreen.x, dy = screen.y - pressScreen.y;
        if (!resized && dx == 0 && dy == 0) return;
        Box next = WindowResize.resize(resizeStart, resizeMask, dx, dy, ShellLayout.MIN_W * unit, ShellLayout.MIN_H * unit, null);
        resized = true;
        frame.setBounds(next.x(), next.y(), next.w(), next.h());
        maximized = false;
    }

    private void activate(Hit hit) {
        switch (hit.part()) {
            case TAB_CLOSE -> host.closeTab(hit.index());
            case NEW_TAB -> host.newTab();
            case TAB_LIST -> host.tabList();
            case BACK -> host.back();
            case FORWARD -> host.forward();
            case RELOAD -> host.reloadOrStop();
            case URL_BUTTON -> toggleAddressBar();
            case ZOOM_BUTTON -> {
                zoomOpen = !zoomOpen;
                if (zoomOpen) { closeKeys(); closeMarkerPanel(true); } else endZoomEdit();
                layoutFields();
                chrome.repaint();
            }
            case ZOOM_VALUE -> beginZoomEdit();
            case MARKER_BUTTON -> {
                if (markerOpen) closeMarkerPanel(true);
                else { closeKeys(); openMarkerPanel(); }
            }
            case MARKER_ADD -> host.markerAdd(false);
            case MARKER_ROW -> { MarkerRow m = markerAt(hit.index()); if (m != null) { closeMarkerPanel(true); host.markerOpen(m.id(), (AwtKeys.glfwMods(lastClickMods) & AwtKeys.GLFW_MOD_CONTROL) != 0); } }
            case MARKER_DELETE -> { MarkerRow m = markerAt(hit.index()); if (m != null) host.markerDelete(m.id()); }
            case FIND_PREVIOUS -> runFind(false, true);
            case FIND_NEXT -> runFind(true, true);
            case FIND_CLOSE -> closeFind();
            case ZOOM_OUT -> host.shortcut(new Shortcuts.Match(Shortcuts.Action.ZOOM_OUT, 0));
            case ZOOM_IN -> host.shortcut(new Shortcuts.Match(Shortcuts.Action.ZOOM_IN, 0));
            case ZOOM_RESET -> host.shortcut(new Shortcuts.Match(Shortcuts.Action.ZOOM_RESET, 0));
            case KEYS_BUTTON -> { toggleKeys(); }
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
            if (keysOpen && rebindId != null) { // the next key is the new key: Esc unbinds, it does not close the panel
                consumedKeys.add(key);
                KeyRebind.Outcome o = KeyRebind.onKey(key, mods & (KeyRebind.MOD_SHIFT | KeyRebind.MOD_CONTROL | KeyRebind.MOD_ALT));
                if (o.kind() != KeyRebind.Kind.WAIT) {
                    String id = rebindId;
                    rebindId = null;
                    host.rebindKey(id, o.key(), o.mods());
                    chrome.repaint();
                }
                return;
            }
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
            if (key == AwtKeys.GLFW_ESCAPE && mods == 0 && (menuOpen || keysOpen || markerOpen || zoomOpen || findOpen)) { // Esc closes what is open, the newest first
                consumedKeys.add(key);
                if (menuOpen) closeMenu(true);
                else if (keysOpen) closeKeys();
                else if (markerOpen) closeMarkerPanel(true);
                else if (zoomOpen) { zoomOpen = false; endZoomEdit(); chrome.repaint(); }
                else closeFind();
                return;
            }
            Shortcuts.Match match = Shortcuts.match(key, mods, 24);
            if (match != null) {
                consumedKeys.add(key);
                runAction(match);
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

    /** A browser shortcut: the ones about this window's own find bar, marker panel, address bar and panes are run here, the rest by the game. */
    private void runAction(Shortcuts.Match match) {
        switch (match.action()) {
            case FOCUS_ADDRESS_BAR -> showAddressBar();
            case FIND -> openFind(true);
            case FIND_NEXT -> findStep(true);
            case FIND_PREVIOUS -> findStep(false);
            case ADD_MARKER -> { closeMenu(true); host.markerAdd(false); }
            case TOGGLE_MARKERS -> { if (markerOpen) closeMarkerPanel(true); else { closeKeys(); openMarkerPanel(); } }
            case CYCLE_PANES -> cyclePanes(1);
            case CYCLE_PANES_REVERSE -> cyclePanes(-1);
            default -> host.shortcut(match);
        }
    }

    /** For tests and diagnostics. */
    public ShellState state() { return state; }
}
