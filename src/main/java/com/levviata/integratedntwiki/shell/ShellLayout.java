package com.levviata.integratedntwiki.shell;

/**
 * Geometry and hit-testing of the Minecraft-native browser shell, in GUI units. Pure: no Minecraft or CEF types.
 * <pre>
 * +-----------------------------------------------------------+  window
 * | [tab][tab][tab] [+]                          [ _ ] [ X ]  |  tab bar     (drag to move the window)
 * | [<] [>] [R]  page title ...                               |  toolbar     (title, or the URL field when the URL bar is shown; [globe] toggles it)
 * | +-------------------------------------------------------+ |
 * | |                  Chromium view                        | |  content
 * | +-------------------------------------------------------+ |
 * +-----------------------------------------------------------+  3px frame: grab the right/bottom/corner to resize
 * </pre>
 */
public final class ShellLayout {
    public static final int FRAME = 3, FRAME_TOP = 1;
    public static final int TAB_BAR = 20, TOOLBAR = 20;
    public static final int WIN_BUTTON_W = 22, TOOL_BUTTON = 18, NEW_TAB_SIZE = 16;
    public static final int TAB_MIN_W = 24, TAB_MAX_W = 150, TAB_FULL_CONTROLS_W = 56, ZOOM_BUTTON_W = 36;
    public static final int MAX_TABS = 8;
    public static final int MIN_W = 300, MIN_H = 180;
    /** Height of the top-edge strip whose hover reveals the URL bar (the frame above the tabs; flush with the screen edge when the window is). */
    public static final int HOVER_ZONE = 3;
    /** Length of the resize corner along the frame. */
    public static final int CORNER = 9;

    public record Rect(int x, int y, int w, int h) {
        public int right() { return x + w; }
        public int bottom() { return y + h; }
        public boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
    }

    public enum Part {
        NONE, TAB, TAB_CLOSE, NEW_TAB, MINIMIZE, CLOSE, BACK, FORWARD, RELOAD, ZOOM, URL_BUTTON,
        /** The editable URL field (only while the URL bar is visible; otherwise that area shows the title and drags the window). */
        URL_FIELD,
        /** Empty tab-bar / toolbar / frame area: dragging it moves the window. */
        DRAG,
        CONTENT, EDGE_RIGHT, EDGE_BOTTOM, CORNER
    }

    public record Hit(Part part, int index) {
        public static final Hit NONE = new Hit(Part.NONE, -1);
    }

    private final int x, y, w, h, tabCount;

    public ShellLayout(int x, int y, int w, int h, int tabCount) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.tabCount = Math.max(0, tabCount);
    }

    public Rect window() { return new Rect(x, y, w, h); }
    public Rect tabBar() { return new Rect(x + FRAME, y + FRAME_TOP, w - 2 * FRAME, TAB_BAR); }
    public Rect closeButton() { Rect b = tabBar(); return new Rect(b.right() - WIN_BUTTON_W, b.y(), WIN_BUTTON_W, TAB_BAR); }
    public Rect minimizeButton() { Rect c = closeButton(); return new Rect(c.x() - WIN_BUTTON_W, c.y(), WIN_BUTTON_W, TAB_BAR); }
    public Rect toolbar() { Rect b = tabBar(); return new Rect(b.x(), b.bottom(), b.w(), TOOLBAR); }
    public Rect back() { Rect t = toolbar(); return new Rect(t.x() + 2, t.y() + 1, TOOL_BUTTON, TOOLBAR - 2); }
    public Rect forward() { Rect b = back(); return new Rect(b.right() + 2, b.y(), TOOL_BUTTON, TOOLBAR - 2); }
    public Rect reload() { Rect f = forward(); return new Rect(f.right() + 2, f.y(), TOOL_BUTTON, TOOLBAR - 2); }

    public Rect urlButton() { Rect t = toolbar(); return new Rect(t.right() - 2 - TOOL_BUTTON, t.y() + 1, TOOL_BUTTON, TOOLBAR - 2); }
    public Rect zoomButton() { Rect u = urlButton(); return new Rect(u.x() - 2 - ZOOM_BUTTON_W, u.y(), ZOOM_BUTTON_W, u.h()); }

    /** Space for the page title, or the URL field while the URL bar is visible, between the navigation buttons and the URL button. */
    public Rect title() {
        Rect t = toolbar();
        int left = reload().right() + 8;
        return new Rect(left, t.y(), Math.max(0, zoomButton().x() - 4 - left), TOOLBAR);
    }

    public Rect urlField() { Rect t = title(); return new Rect(t.x(), t.y() + 2, t.w(), TOOLBAR - 4); }

    /** The narrow strip along the very top of the window that reveals the URL bar on hover. */
    public Rect hoverZone() { return new Rect(x, y, w, HOVER_ZONE); }

    public Rect content() {
        int top = y + FRAME_TOP + TAB_BAR + TOOLBAR;
        return new Rect(x + FRAME, top, w - 2 * FRAME, h - (top - y) - FRAME);
    }

    private int tabsLeft() { return tabBar().x() + 2; }

    public int tabWidth() {
        int avail = minimizeButton().x() - 2 - NEW_TAB_SIZE - 2 - tabsLeft();
        return Math.max(TAB_MIN_W, Math.min(TAB_MAX_W, avail / Math.max(1, tabCount)));
    }

    public Rect tab(int i) {
        int tw = tabWidth();
        return new Rect(tabsLeft() + i * tw, tabBar().y() + 2, tw - 1, TAB_BAR - 2);
    }

    /** Whether tab {@code i} shows its own close button: wide tabs always, narrow ones only when active. */
    public boolean tabCloseVisible(int i, int active) {
        return tabWidth() >= TAB_FULL_CONTROLS_W || i == active;
    }

    public Rect tabClose(int i) {
        Rect t = tab(i);
        return new Rect(t.right() - 15, t.y() + 3, 12, 12);
    }

    public Rect newTabButton() {
        return new Rect(tabsLeft() + tabCount * tabWidth() + 2, tabBar().y() + 3, NEW_TAB_SIZE, NEW_TAB_SIZE);
    }

    public Hit hit(double px, double py, int activeTab) {
        return hit(px, py, activeTab, false);
    }

    public Hit hit(double px, double py, int activeTab, boolean urlBarVisible) {
        if (!window().contains(px, py)) return Hit.NONE;
        if (closeButton().contains(px, py)) return new Hit(Part.CLOSE, -1);
        if (minimizeButton().contains(px, py)) return new Hit(Part.MINIMIZE, -1);
        for (int i = 0; i < tabCount; i++) {
            if (tabCloseVisible(i, activeTab) && tabClose(i).contains(px, py)) return new Hit(Part.TAB_CLOSE, i);
            if (tab(i).contains(px, py)) return new Hit(Part.TAB, i);
        }
        if (newTabButton().contains(px, py)) return new Hit(Part.NEW_TAB, -1);
        if (back().contains(px, py)) return new Hit(Part.BACK, -1);
        if (forward().contains(px, py)) return new Hit(Part.FORWARD, -1);
        if (reload().contains(px, py)) return new Hit(Part.RELOAD, -1);
        if (zoomButton().contains(px, py)) return new Hit(Part.ZOOM, -1);
        if (urlButton().contains(px, py)) return new Hit(Part.URL_BUTTON, -1);
        if (urlBarVisible && urlField().contains(px, py)) return new Hit(Part.URL_FIELD, -1);
        if (content().contains(px, py)) return new Hit(Part.CONTENT, -1);
        // What is left of the window is frame, tab bar and toolbar. The right/bottom frame resizes the window.
        int right = x + w, bottom = y + h;
        if (px >= right - FRAME) return new Hit(py >= bottom - CORNER ? Part.CORNER : Part.EDGE_RIGHT, -1);
        if (py >= bottom - FRAME) return new Hit(px >= right - CORNER ? Part.CORNER : Part.EDGE_BOTTOM, -1);
        return new Hit(Part.DRAG, -1);
    }
}
