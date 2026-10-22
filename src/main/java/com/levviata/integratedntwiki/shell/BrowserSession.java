package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.levviata.integratedntwiki.browser.WikiBrowserSecurity;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.mcef.MCEFBrowser;
import com.levviata.integratedntwiki.mcef.MCEFClient;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefLoadHandlerAdapter;

/**
 * The browser window's state: its tabs and where it sits. It outlives the screen, which is what makes "minimize"
 * work (the screen closes, the tabs stay) while "close" ends the session and releases every Chromium browser.
 * Render thread only: java-cef runs its callbacks inside {@link MCEF#pump()}, which the screen calls from render.
 */
public final class BrowserSession {
    private static BrowserSession instance;

    public static BrowserSession get() {
        if (instance == null) instance = new BrowserSession();
        return instance;
    }

    private final List<BrowserTab> tabs = new ArrayList<>();
    private final Deque<String> pending = new ArrayDeque<>();
    private final Deque<String> closedTabs = new ArrayDeque<>();
    private int active;
    private int x, y, w, h;
    private boolean placed;
    /** Physical pixels per shell unit the rectangle above is expressed in (0 until first used). */
    private int unit;
    private final UrlBarState urlBar = new UrlBarState();
    private MCEFClient handlersOn;

    private BrowserSession() {}

    // ---- window rectangle

    public UrlBarState urlBar() { return urlBar; }

    public int unit() { return unit; }

    /**
     * The shell size setting changed (or the GUI scale did, with the setting on auto): re-express the window rectangle
     * in the new unit so the window keeps its physical size and position.
     */
    public void useUnit(int newUnit) {
        if (unit != 0 && unit != newUnit) {
            x = ShellScale.convert(x, unit, newUnit);
            y = ShellScale.convert(y, unit, newUnit);
            w = ShellScale.convert(w, unit, newUnit);
            h = ShellScale.convert(h, unit, newUnit);
        }
        unit = newUnit;
    }

    /** Gives the window its first position, and keeps it on screen when the screen size changed. */
    public void place(int screenW, int screenH) {
        if (!placed) {
            x = 10;
            y = 10;
            w = screenW - 20;
            h = screenH - 20;
            placed = true;
        }
        clamp(screenW, screenH);
    }

    public void moveTo(int nx, int ny, int screenW, int screenH) {
        x = nx;
        y = ny;
        clamp(screenW, screenH);
    }

    public void resizeTo(int nw, int nh, int screenW, int screenH) {
        w = nw;
        h = nh;
        clamp(screenW, screenH);
    }

    private void clamp(int screenW, int screenH) {
        w = Math.max(ShellLayout.MIN_W, Math.min(w, screenW));
        h = Math.max(ShellLayout.MIN_H, Math.min(h, screenH));
        x = Math.max(0, Math.min(x, screenW - w));
        y = Math.max(0, Math.min(y, screenH - h));
    }

    public ShellLayout layout() {
        return new ShellLayout(x, y, w, h, tabs.size());
    }

    public int windowX() { return x; }
    public int windowY() { return y; }
    public int windowW() { return w; }
    public int windowH() { return h; }

    // ---- tabs

    public int tabCount() { return tabs.size(); }
    public int activeIndex() { return active; }
    public BrowserTab tab(int i) { return tabs.get(i); }
    public BrowserTab active() { return tabs.isEmpty() ? null : tabs.get(active); }
    public boolean isEmpty() { return tabs.isEmpty(); }

    /** Opens a tab. Needs Chromium to be running. Pixel size is the content area. */
    public BrowserTab openTab(String url, boolean activate, int pixelW, int pixelH) {
        if (tabs.size() >= ShellLayout.MAX_TABS) return null;
        MCEFBrowser browser = MCEF.createBrowser(url, false, Math.max(1, pixelW), Math.max(1, pixelH));
        BrowserTab tab = new BrowserTab(browser, url, pixelW, pixelH);
        tabs.add(tab);
        if (activate || tabs.size() == 1) select(tabs.size() - 1);
        else browser.setHidden(true);
        return tab;
    }

    /** Chromium wants a link in a new tab; it is created on the next frame (not from inside a CEF callback). */
    private boolean queueTab(String url) {
        if (tabs.size() + pending.size() >= ShellLayout.MAX_TABS) return false;
        pending.add(url);
        return true;
    }

    public void openPending(int pixelW, int pixelH) {
        String url;
        while ((url = pending.poll()) != null) openTab(url, false, pixelW, pixelH);
    }

    /** Reopens the most recently closed tab, matching Chromium's Ctrl+Shift+T behavior. */
    public boolean reopenClosedTab(int pixelW, int pixelH) {
        if (tabs.size() >= ShellLayout.MAX_TABS || closedTabs.isEmpty()) return false;
        String url = closedTabs.removeFirst();
        return openTab(url, true, pixelW, pixelH) != null;
    }

    public void select(int i) {
        if (i < 0 || i >= tabs.size()) return;
        for (int t = 0; t < tabs.size(); t++) {
            BrowserTab tab = tabs.get(t);
            if (t != i && !tab.browser().isHidden()) {
                tab.browser().setFocus(false);
                tab.browser().setHidden(true);
            }
        }
        active = i;
        BrowserTab now = tabs.get(i);
        now.browser().setHidden(false);
        now.input().focusBrowser();
    }

    /** Closes a tab and selects a neighbour. @return true if that was the last tab (the window should close) */
    public boolean closeTab(int i) {
        if (i < 0 || i >= tabs.size()) return tabs.isEmpty();
        String url = tabs.get(i).url();
        if (url != null && !url.isBlank()) {
            closedTabs.remove(url);
            closedTabs.addFirst(url);
            while (closedTabs.size() > ShellLayout.MAX_TABS) closedTabs.removeLast();
        }
        tabs.remove(i).close();
        if (tabs.isEmpty()) return true;
        select(i < active ? active - 1 : Math.min(active, tabs.size() - 1));
        return false;
    }

    /** The screen closed but the window is only minimized: nothing may keep keyboard focus or paint. */
    public void onScreenHidden() {
        for (BrowserTab tab : tabs) tab.browser().setFocus(false);
    }

    /** The screen opened again: the active tab shows and takes the keyboard. */
    public void onScreenShown() {
        BrowserTab now = active();
        if (now == null) return;
        now.browser().setHidden(false);
        now.input().focusBrowser();
    }

    /** Ends the session: every Chromium browser and icon texture is released. */
    public void dispose() {
        pending.clear();
        closedTabs.clear();
        for (BrowserTab tab : tabs) tab.close();
        tabs.clear();
        active = 0;
        Favicons.releaseAll();
        WikiBrowserSecurity.setNewTabHandler(null);
        handlersOn = null;
        instance = null;
    }

    // ---- Chromium callbacks

    private BrowserTab tabFor(CefBrowser browser) {
        for (BrowserTab tab : tabs) if (tab.browser() == browser) return tab;
        return null;
    }

    /** Registers the load/title/address handlers once per Chromium client. Call each frame after MCEF initialised. */
    public void ensureHandlers() {
        MCEFClient client = MCEF.getClient();
        if (handlersOn == client) return;
        handlersOn = client;
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadingStateChange(CefBrowser browser, boolean isLoading, boolean canGoBack, boolean canGoForward) {
                BrowserTab tab = tabFor(browser);
                if (tab != null) tab.setLoadingState(isLoading, canGoBack, canGoForward);
            }

            @Override
            public void onLoadEnd(CefBrowser browser, CefFrame frame, int httpStatusCode) {
                BrowserTab tab = tabFor(browser);
                if (tab == null || !frame.isMain()) return;
                // The page names its own icon; find it in the HTML (this java-cef has no favicon callback).
                browser.getSource(html -> {
                    String icon = FaviconSupport.findIconUrl(html, browser.getURL());
                    if (icon != null && tabs.contains(tab)) tab.setIconUrl(icon);
                });
            }
        });
        client.addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override
            public void onTitleChange(CefBrowser browser, String title) {
                BrowserTab tab = tabFor(browser);
                if (tab != null) tab.setTitle(title);
            }

            @Override
            public void onAddressChange(CefBrowser browser, CefFrame frame, String url) {
                BrowserTab tab = tabFor(browser);
                if (tab != null && frame.isMain()) tab.setUrl(url);
            }
        });
        WikiBrowserSecurity.setNewTabHandler((source, url) -> {
            boolean queued = queueTab(url);
            if (!queued) IntegratedNTWiki.LOGGER.info("Tab limit reached; opening {} in the current tab", url);
            return queued;
        });
    }

    /** Opens the first tab if the session has none. */
    public void ensureFirstTab(int pixelW, int pixelH) {
        if (tabs.isEmpty()) openTab(WikiUrls.HOME_URL, true, pixelW, pixelH);
    }
}
