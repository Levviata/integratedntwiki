package com.levviata.integratedntwiki.shell;

/**
 * Geometry and hit-testing of the Minecraft-native browser shell, in GUI units. Pure: no Minecraft or CEF types.
 * <pre>
 * +-----------------------------------------------------------+  window
 * | [tab][tab][tab] [+]                          [ _ ] [ X ]  |  tab bar     (drag to move the window)
 * | [<] [>] [R]  page title ...         [keys][mark][zoom][globe]|  toolbar     (title, or the URL field when the URL bar is shown; [zoom] opens the zoom menu, [globe] toggles the URL bar)
 * | +-------------------------------------------------------+ |
 * | |                  Chromium view                        | |  content
 * | +-------------------------------------------------------+ |
 * +-----------------------------------------------------------+  3px frame: grab any edge or corner to resize (see {@link WindowResize})
 * </pre>
 */
public final class ShellLayout {
    public static final int FRAME = 3, FRAME_TOP = 1;
    public static final int TAB_BAR = 20, TOOLBAR = 20;
    public static final int WIN_BUTTON_W = 22, TOOL_BUTTON = 18, NEW_TAB_SIZE = 16;
    public static final int TAB_MIN_W = 28, TAB_MAX_W = 120, TAB_FULL_CONTROLS_W = 56, TAB_LIST_W = 16;
    public static final int MIN_W = 300, MIN_H = 180;
    /** Length of the resize corner along the frame (a corner is grabbed from the frame within this distance of it). */
    public static final int CORNER = 9;
    public static final int ZOOM_MENU_W = 150, ZOOM_MENU_H = 24, ZOOM_CELL = 18;
    public static final int FIND_W = 210, FIND_H = 22, FIND_CELL = 16;
    /** The marker panel (Phase 8.5): header with the add button, then one row per marker (a delete cell at its right end). */
    public static final int MARKER_W = 230, MARKER_HEADER = 20, MARKER_ROW = 16, MARKER_MAX_ROWS = 8, MARKER_CELL = 16;

    /** The controls key map (the [Keys] button's panel): a header with a close cell, then one row per control line. */
    public static final int KEYS_HEADER = 20, KEYS_ROW = 12, KEYS_CELL = 16, KEYS_MARGIN = 8, KEYS_MAX_W = 460, KEYS_FOOTER = 24;

    public record Rect(int x, int y, int w, int h) {
        public int right() { return x + w; }
        public int bottom() { return y + h; }
        public boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
    }

    public enum Part {
        NONE, TAB, TAB_CLOSE, NEW_TAB, TAB_LIST, MINIMIZE, MAXIMIZE, CLOSE, BACK, FORWARD, RELOAD, URL_BUTTON,
        /** The editable URL field (only while the URL bar is visible; otherwise that area shows the title and drags the window). */
        URL_FIELD,
        /** The zoom button in the toolbar, and the parts of the zoom menu it opens ("- 100% + Reset"). */
        ZOOM_BUTTON, ZOOM_MENU, ZOOM_OUT, ZOOM_VALUE, ZOOM_IN, ZOOM_RESET,
        /** The marker button in the toolbar and the parts of the marker panel it opens (row and delete carry the visible row index). */
        MARKER_BUTTON, MARKER_PANEL, MARKER_ADD, MARKER_ROW, MARKER_DELETE,
        /** The [Keys] button in the toolbar, the controls key map it opens, and that panel's close cell. */
        KEYS_BUTTON, KEYS_PANEL, KEYS_CLOSE,
        /** The find-in-page bar over the top-right of the page. */
        FIND_BAR, FIND_FIELD, FIND_PREVIOUS, FIND_NEXT, FIND_CLOSE,
        /** Empty tab-bar / toolbar / frame area: dragging it moves the window. */
        DRAG,
        CONTENT, EDGE_RIGHT, EDGE_BOTTOM,
        /** The bottom-right resize corner (the original one). */
        CORNER,
        /** The other three edges and corners; with {@link #EDGE_RIGHT}, {@link #EDGE_BOTTOM} and {@link #CORNER} they are the window's eight resize regions. */
        EDGE_LEFT, EDGE_TOP, CORNER_TOP_LEFT, CORNER_TOP_RIGHT, CORNER_BOTTOM_LEFT;

        /** The {@link WindowResize} edge set this part resizes (0 for a part that is not a resize region). */
        public int resizeEdges() {
            return switch (this) {
                case EDGE_LEFT -> WindowResize.LEFT;
                case EDGE_TOP -> WindowResize.TOP;
                case EDGE_RIGHT -> WindowResize.RIGHT;
                case EDGE_BOTTOM -> WindowResize.BOTTOM;
                case CORNER_TOP_LEFT -> WindowResize.LEFT | WindowResize.TOP;
                case CORNER_TOP_RIGHT -> WindowResize.RIGHT | WindowResize.TOP;
                case CORNER_BOTTOM_LEFT -> WindowResize.LEFT | WindowResize.BOTTOM;
                case CORNER -> WindowResize.RIGHT | WindowResize.BOTTOM;
                default -> WindowResize.NONE;
            };
        }

        public boolean isResize() { return resizeEdges() != WindowResize.NONE; }

        /** The part for an edge set (0 or an impossible combination: {@link #DRAG}). */
        public static Part ofEdges(int mask) {
            return switch (mask) {
                case WindowResize.LEFT -> EDGE_LEFT;
                case WindowResize.TOP -> EDGE_TOP;
                case WindowResize.RIGHT -> EDGE_RIGHT;
                case WindowResize.BOTTOM -> EDGE_BOTTOM;
                case WindowResize.LEFT | WindowResize.TOP -> CORNER_TOP_LEFT;
                case WindowResize.RIGHT | WindowResize.TOP -> CORNER_TOP_RIGHT;
                case WindowResize.LEFT | WindowResize.BOTTOM -> CORNER_BOTTOM_LEFT;
                case WindowResize.RIGHT | WindowResize.BOTTOM -> CORNER;
                default -> DRAG;
            };
        }
    }

    public record Hit(Part part, int index) {
        public static final Hit NONE = new Hit(Part.NONE, -1);
    }

    private final int x, y, w, h, tabCount;
    /** Whether the frame resizes the window (not while it is maximized: the frame is then the screen's edge). */
    private boolean resizable = true;
    /** Width of the resize strip in shell units (at least {@link #FRAME}); the part beyond the frame only takes what no control covers. */
    private int grab = FRAME;
    /** The active tab: with more tabs than fit, the tab strip scrolls just far enough to keep it in view. */
    private int active;

    public ShellLayout(int x, int y, int w, int h, int tabCount) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.tabCount = Math.max(0, tabCount);
    }

    /** This layout with the frame resizing the window ({@code true}, the default) or not (a maximized window; its frame drags like the rest of the empty bar). */
    public ShellLayout withResizable(boolean value) {
        ShellLayout l = new ShellLayout(x, y, w, h, tabCount);
        l.resizable = value;
        l.grab = grab;
        l.active = active;
        return l;
    }

    /**
     * This layout with a resize strip {@code units} shell units wide along every edge (never thinner than the {@link #FRAME}). The first
     * {@link #FRAME} units are the frame and always resize; the rest lies over the page and the empty tab strip, but never over a tab,
     * button, field or open panel, so a wide strip does not make the controls harder to click.
     */
    public ShellLayout withGrab(int units) {
        ShellLayout l = new ShellLayout(x, y, w, h, tabCount);
        l.resizable = resizable;
        l.grab = Math.max(FRAME, units);
        l.active = active;
        return l;
    }

    /** This layout with {@code index} as the active tab (kept in view when the tabs do not all fit). */
    public ShellLayout withActive(int index) {
        ShellLayout l = new ShellLayout(x, y, w, h, tabCount);
        l.resizable = resizable;
        l.grab = grab;
        l.active = Math.max(0, index);
        return l;
    }

    /** Which edges the point is in the (possibly wider) resize strip, ignoring what lies over it; {@link #hit} lets the controls win. */
    public int grabEdges(double px, double py) {
        return resizable ? WindowResize.edges(px, py, x, y, w, h, grab, Math.max(CORNER, 2 * grab)) : WindowResize.NONE;
    }

    /** Which edges of the window the point is on ({@link WindowResize} bits; 0 for none, or when the window is not resizable). */
    public int resizeEdges(double px, double py) {
        return resizable ? WindowResize.edges(px, py, x, y, w, h, FRAME, CORNER) : WindowResize.NONE;
    }

    public Rect window() { return new Rect(x, y, w, h); }
    public Rect tabBar() { return new Rect(x + FRAME, y + FRAME_TOP, w - 2 * FRAME, TAB_BAR); }
    public Rect closeButton() { Rect b = tabBar(); return new Rect(b.right() - WIN_BUTTON_W, b.y(), WIN_BUTTON_W, TAB_BAR); }
    public Rect maximizeButton() { Rect c = closeButton(); return new Rect(c.x() - WIN_BUTTON_W, c.y(), WIN_BUTTON_W, TAB_BAR); }
    public Rect minimizeButton() { Rect m = maximizeButton(); return new Rect(m.x() - WIN_BUTTON_W, m.y(), WIN_BUTTON_W, TAB_BAR); }
    public Rect toolbar() { Rect b = tabBar(); return new Rect(b.x(), b.bottom(), b.w(), TOOLBAR); }
    public Rect back() { Rect t = toolbar(); return new Rect(t.x() + 2, t.y() + 1, TOOL_BUTTON, TOOLBAR - 2); }
    public Rect forward() { Rect b = back(); return new Rect(b.right() + 2, b.y(), TOOL_BUTTON, TOOLBAR - 2); }
    public Rect reload() { Rect f = forward(); return new Rect(f.right() + 2, f.y(), TOOL_BUTTON, TOOLBAR - 2); }

    public Rect urlButton() { Rect t = toolbar(); return new Rect(t.right() - 2 - TOOL_BUTTON, t.y() + 1, TOOL_BUTTON, TOOLBAR - 2); }
    public Rect zoomButton() { Rect u = urlButton(); return new Rect(u.x() - 2 - TOOL_BUTTON, u.y(), TOOL_BUTTON, TOOLBAR - 2); }

    public Rect markerButton() { Rect z = zoomButton(); return new Rect(z.x() - 2 - TOOL_BUTTON, z.y(), TOOL_BUTTON, TOOLBAR - 2); }

    public Rect keysButton() { Rect m = markerButton(); return new Rect(m.x() - 2 - TOOL_BUTTON, m.y(), TOOL_BUTTON, TOOLBAR - 2); }

    /** Space for the page title, or the URL field while the URL bar is visible, between the navigation buttons and the keys button. */
    public Rect title() {
        Rect t = toolbar();
        int left = reload().right() + 8;
        return new Rect(left, t.y(), Math.max(0, keysButton().x() - 4 - left), TOOLBAR);
    }

    // ---- controls key map: a panel over the page, centred, as wide as fits

    public Rect keysPanel() {
        Rect c = content();
        int w = Math.min(KEYS_MAX_W, Math.max(0, c.w() - 2 * KEYS_MARGIN));
        int h = Math.max(0, c.h() - 2 * KEYS_MARGIN);
        return new Rect(c.x() + (c.w() - w) / 2, c.y() + KEYS_MARGIN, w, h);
    }

    public Rect keysClose() { Rect p = keysPanel(); return new Rect(p.right() - 3 - KEYS_CELL, p.y() + 2, KEYS_CELL, KEYS_CELL); }

    /** Where the rows are (below the header, above the footer buttons). */
    public Rect keysBody() { Rect p = keysPanel(); return new Rect(p.x() + 4, p.y() + KEYS_HEADER, Math.max(0, p.w() - 8), Math.max(0, p.h() - KEYS_HEADER - KEYS_FOOTER - 4)); }

    /** The strip under the rows holding the two reset buttons. */
    public Rect keysFooter() { Rect p = keysPanel(); return new Rect(p.x() + 4, p.bottom() - KEYS_FOOTER - 2, Math.max(0, p.w() - 8), KEYS_FOOTER); }

    /** [Reset Controller]: left half of the footer. */
    public Rect keysResetPad() { Rect f = keysFooter(); int w = Math.max(0, (f.w() - 6) / 2); return new Rect(f.x(), f.y() + 2, w, f.h() - 4); }

    /** [Reset Mod Keybinds]: right half of the footer. */
    public Rect keysResetKeys() { Rect f = keysFooter(); Rect l = keysResetPad(); return new Rect(l.right() + 6, l.y(), l.w(), l.h()); }

    /** The small reset button at the right end of a row ({@code y}, {@code rowH}: the row), clear of the scroll bar. */
    public Rect keysRowReset(int y, int rowH) { Rect b = keysBody(); return new Rect(b.right() - ScrollBar.HIT_W - 2 - rowH, y, rowH, rowH); }

    /** How many control lines the panel shows at once. */
    public int keysRows() { return Math.max(1, keysBody().h() / KEYS_ROW); }

    public Rect urlField() { Rect t = title(); return new Rect(t.x(), t.y() + 2, t.w(), TOOLBAR - 4); }

    /**
     * Where hovering reveals the URL bar: exactly the area the bar itself occupies (the same rectangle as {@link #title()} and
     * {@link #urlField()}'s row), so the bar opens under the pointer instead of from a thin strip elsewhere. The marker, zoom and
     * globe buttons next to it are not part of it (they have their own meaning).
     */
    public Rect hoverZone() { return title(); }

    // ---- zoom menu: "[-  100%  +  [Reset]]", dropping down from the toolbar's right end over the page

    public Rect zoomMenu() {
        Rect t = toolbar();
        return new Rect(Math.max(t.x(), t.right() - ZOOM_MENU_W - 2), t.bottom() + 1, Math.min(ZOOM_MENU_W, t.w()), ZOOM_MENU_H);
    }

    private Rect zoomCell(int offset, int width) {
        Rect m = zoomMenu();
        return new Rect(m.x() + offset, m.y() + 3, width, ZOOM_CELL);
    }

    public Rect zoomOut() { return zoomCell(3, ZOOM_CELL); }
    public Rect zoomValue() { return zoomCell(3 + ZOOM_CELL + 2, 44); }
    public Rect zoomIn() { return zoomCell(3 + ZOOM_CELL + 2 + 44 + 2, ZOOM_CELL); }
    public Rect zoomReset() { Rect i = zoomIn(); Rect m = zoomMenu(); return new Rect(i.right() + 4, i.y(), Math.max(0, m.right() - 3 - (i.right() + 4)), ZOOM_CELL); }

    // ---- marker panel: header "[Markers (n)        [+]]" and rows, dropping from the toolbar's right end over the page

    /** How many rows the panel shows for {@code count} markers: at least one (the "no markers" line), at most what fits. */
    public int markerRows(int count) {
        int fit = Math.max(1, (content().h() - MARKER_HEADER - 8) / MARKER_ROW);
        return Math.max(1, Math.min(Math.min(count, MARKER_MAX_ROWS), fit));
    }

    public Rect markerPanel(int rows) {
        Rect t = toolbar();
        int w = Math.min(MARKER_W, t.w());
        return new Rect(Math.max(t.x(), t.right() - w - 2), t.bottom() + 1, w, MARKER_HEADER + rows * MARKER_ROW + 4);
    }

    /** The scroll bar of the marker list (hit area at the panel's right edge, over the rows). */
    public ScrollBar markerBar(int total) {
        int rows = markerRows(total);
        Rect p = markerPanel(rows);
        return new ScrollBar(p.right() - ScrollBar.HIT_W - 1, p.y() + MARKER_HEADER, rows * MARKER_ROW, total, rows);
    }

    /** The scroll bar of the controls key map. */
    public ScrollBar keysBar(int total) {
        Rect p = keysPanel();
        return new ScrollBar(p.right() - ScrollBar.HIT_W - 1, keysBody().y(), keysRows() * KEYS_ROW, total, keysRows());
    }

    public Rect markerAdd(int rows) { Rect p = markerPanel(rows); return new Rect(p.right() - 3 - MARKER_CELL, p.y() + 2, MARKER_CELL, MARKER_CELL); }
    public Rect markerRow(int rows, int i) { Rect p = markerPanel(rows); return new Rect(p.x() + 2, p.y() + MARKER_HEADER + i * MARKER_ROW, p.w() - 4, MARKER_ROW); }
    public Rect markerDelete(int rows, int i) { Rect r = markerRow(rows, i); return new Rect(r.right() - MARKER_CELL, r.y(), MARKER_CELL, MARKER_ROW); }

    // ---- find bar: "[ text  ][^][v][x]" at the top right of the page

    public Rect findBar() {
        Rect c = content();
        int w = Math.min(FIND_W, c.w() - 8);
        return new Rect(Math.max(c.x(), c.right() - w - 6), c.y() + 2, w, FIND_H);
    }

    public Rect findClose() { Rect f = findBar(); return new Rect(f.right() - 3 - FIND_CELL, f.y() + 3, FIND_CELL, FIND_CELL); }
    public Rect findNext() { Rect c = findClose(); return new Rect(c.x() - 2 - FIND_CELL, c.y(), FIND_CELL, FIND_CELL); }
    public Rect findPrevious() { Rect n = findNext(); return new Rect(n.x() - 2 - FIND_CELL, n.y(), FIND_CELL, FIND_CELL); }
    public Rect findField() { Rect f = findBar(); Rect p = findPrevious(); return new Rect(f.x() + 3, f.y() + 3, Math.max(0, p.x() - 2 - (f.x() + 3)), FIND_CELL); }

    public Rect content() {
        int top = y + FRAME_TOP + TAB_BAR + TOOLBAR;
        return new Rect(x + FRAME, top, w - 2 * FRAME, h - (top - y) - FRAME);
    }

    private int tabsLeft() { return tabBar().x() + 2; }

    private static final Rect NOWHERE = new Rect(-10000, -10000, 0, 0);

    /** Width the tab strip can use: from the first tab to the new-tab button, which ends before the window buttons. */
    private int tabArea() {
        return Math.max(0, minimizeButton().x() - 2 - NEW_TAB_SIZE - 2 - tabsLeft());
    }

    /** Whether the tabs, at their narrowest, would not fit: the strip then ends in the tab list button and shows only some of them. */
    public boolean tabsOverflow() {
        return (long) tabCount * TAB_MIN_W > tabArea();
    }

    public int visibleTabs() {
        if (!tabsOverflow()) return tabCount;
        return Math.max(1, Math.min(tabCount, (tabArea() - TAB_LIST_W - 2) / TAB_MIN_W));
    }

    /** The first tab shown: 0 until the active tab is beyond the visible ones, then the strip slides so that it is the last one shown. */
    public int firstVisibleTab() {
        int v = visibleTabs();
        if (v >= tabCount) return 0;
        return Math.max(0, Math.min(active - v + 1, tabCount - v));
    }

    public boolean tabVisible(int i) {
        int f = firstVisibleTab();
        return i >= f && i < f + visibleTabs();
    }

    public int tabWidth() {
        int avail = tabArea() - (tabsOverflow() ? TAB_LIST_W + 2 : 0);
        return Math.max(TAB_MIN_W, Math.min(TAB_MAX_W, avail / Math.max(1, visibleTabs())));
    }

    /** The tab's box; a tab scrolled out of the strip has an empty box far outside the window, so nothing hits or draws it. */
    public Rect tab(int i) {
        if (!tabVisible(i)) return NOWHERE;
        int tw = tabWidth();
        return new Rect(tabsLeft() + (i - firstVisibleTab()) * tw, tabBar().y() + 2, tw - 1, TAB_BAR - 2);
    }

    /** Whether tab {@code i} shows its own close button: wide tabs always, narrow ones only when active. */
    public boolean tabCloseVisible(int i, int active) {
        return tabVisible(i) && (tabWidth() >= TAB_FULL_CONTROLS_W || i == active);
    }

    public Rect tabClose(int i) {
        Rect t = tab(i);
        return new Rect(t.right() - 15, t.y() + 3, 12, 12);
    }

    /** The "all tabs" button after the last visible tab (only while the tabs overflow). */
    public Rect tabListButton() {
        if (!tabsOverflow()) return NOWHERE;
        return new Rect(tabsLeft() + visibleTabs() * tabWidth() + 2, tabBar().y() + 3, TAB_LIST_W, NEW_TAB_SIZE);
    }

    public Rect newTabButton() {
        int after = tabsLeft() + visibleTabs() * tabWidth() + 2 + (tabsOverflow() ? TAB_LIST_W + 2 : 0);
        return new Rect(after, tabBar().y() + 3, NEW_TAB_SIZE, NEW_TAB_SIZE);
    }

    public Hit hit(double px, double py, int activeTab) {
        return hit(px, py, activeTab, false);
    }

    public Hit hit(double px, double py, int activeTab, boolean urlBarVisible) {
        return hit(px, py, activeTab, urlBarVisible, false, false);
    }

    /** @param zoomMenuOpen / findOpen the two overlays drawn over the page; when open they take the clicks over their area */
    public Hit hit(double px, double py, int activeTab, boolean urlBarVisible, boolean zoomMenuOpen, boolean findOpen) {
        return hit(px, py, activeTab, urlBarVisible, zoomMenuOpen, findOpen, 0);
    }

    /** @param markerRows rows of the open marker panel (see {@link #markerRows}); 0 = the panel is closed. It is drawn over the zoom menu and find bar and takes the clicks over its area. */
    public Hit hit(double px, double py, int activeTab, boolean urlBarVisible, boolean zoomMenuOpen, boolean findOpen, int markerRows) {
        return hit(px, py, activeTab, urlBarVisible, zoomMenuOpen, findOpen, markerRows, false);
    }

    /** @param keysOpen the controls key map is drawn over the page: it takes the clicks over its area (the toolbar and tab bar stay live) */
    public Hit hit(double px, double py, int activeTab, boolean urlBarVisible, boolean zoomMenuOpen, boolean findOpen, int markerRows, boolean keysOpen) {
        if (!window().contains(px, py)) return Hit.NONE;
        // The frame comes first so the corners and the top edge work even where the tab bar's buttons reach into it.
        int edges = resizeEdges(px, py);
        if (edges != WindowResize.NONE) return new Hit(Part.ofEdges(grabEdges(px, py)), -1); // the strip is at least the frame, so this is never none
        if (closeButton().contains(px, py)) return new Hit(Part.CLOSE, -1);
        if (maximizeButton().contains(px, py)) return new Hit(Part.MAXIMIZE, -1);
        if (minimizeButton().contains(px, py)) return new Hit(Part.MINIMIZE, -1);
        for (int i = 0; i < tabCount; i++) {
            if (tabCloseVisible(i, activeTab) && tabClose(i).contains(px, py)) return new Hit(Part.TAB_CLOSE, i);
            if (tab(i).contains(px, py)) return new Hit(Part.TAB, i);
        }
        if (tabListButton().contains(px, py)) return new Hit(Part.TAB_LIST, -1);
        if (newTabButton().contains(px, py)) return new Hit(Part.NEW_TAB, -1);
        if (back().contains(px, py)) return new Hit(Part.BACK, -1);
        if (forward().contains(px, py)) return new Hit(Part.FORWARD, -1);
        if (reload().contains(px, py)) return new Hit(Part.RELOAD, -1);
        if (urlButton().contains(px, py)) return new Hit(Part.URL_BUTTON, -1);
        if (zoomButton().contains(px, py)) return new Hit(Part.ZOOM_BUTTON, -1);
        if (markerButton().contains(px, py)) return new Hit(Part.MARKER_BUTTON, -1);
        if (keysButton().contains(px, py)) return new Hit(Part.KEYS_BUTTON, -1);
        if (urlBarVisible && urlField().contains(px, py)) return new Hit(Part.URL_FIELD, -1);
        if (keysOpen && keysPanel().contains(px, py)) {
            return new Hit(keysClose().contains(px, py) ? Part.KEYS_CLOSE : Part.KEYS_PANEL, -1);
        }
        if (markerRows > 0 && markerPanel(markerRows).contains(px, py)) {
            if (markerAdd(markerRows).contains(px, py)) return new Hit(Part.MARKER_ADD, -1);
            for (int i = 0; i < markerRows; i++) {
                if (markerDelete(markerRows, i).contains(px, py)) return new Hit(Part.MARKER_DELETE, i);
                if (markerRow(markerRows, i).contains(px, py)) return new Hit(Part.MARKER_ROW, i);
            }
            return new Hit(Part.MARKER_PANEL, -1);
        }
        if (zoomMenuOpen && zoomMenu().contains(px, py)) {
            if (zoomOut().contains(px, py)) return new Hit(Part.ZOOM_OUT, -1);
            if (zoomValue().contains(px, py)) return new Hit(Part.ZOOM_VALUE, -1);
            if (zoomIn().contains(px, py)) return new Hit(Part.ZOOM_IN, -1);
            if (zoomReset().contains(px, py)) return new Hit(Part.ZOOM_RESET, -1);
            return new Hit(Part.ZOOM_MENU, -1);
        }
        if (findOpen && findBar().contains(px, py)) {
            if (findClose().contains(px, py)) return new Hit(Part.FIND_CLOSE, -1);
            if (findNext().contains(px, py)) return new Hit(Part.FIND_NEXT, -1);
            if (findPrevious().contains(px, py)) return new Hit(Part.FIND_PREVIOUS, -1);
            if (findField().contains(px, py)) return new Hit(Part.FIND_FIELD, -1);
            return new Hit(Part.FIND_BAR, -1);
        }
        int wide = grabEdges(px, py);
        if (wide != WindowResize.NONE) return new Hit(Part.ofEdges(wide), -1);
        if (content().contains(px, py)) return new Hit(Part.CONTENT, -1);
        // What is left of the window is tab bar, toolbar and (while maximized) frame: dragging it moves the window.
        return new Hit(Part.DRAG, -1);
    }
}
