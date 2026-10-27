package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.WikiLog;

import com.levviata.integratedntwiki.IntegratedNTWiki;
import com.levviata.integratedntwiki.browser.WikiBrowserSecurity;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.mcef.MCEFBrowser;
import com.levviata.integratedntwiki.mcef.MCEFClient;
import com.levviata.integratedntwiki.mcef.PageQuery;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefDisplayHandlerAdapter;
import org.cef.handler.CefLoadHandler;
import org.cef.handler.CefLoadHandlerAdapter;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The browser window's state: its tabs and where it sits. It outlives the screen, which is what makes "minimize"
 * work (the screen closes, the tabs stay) while "close" ends the session and releases every Chromium browser.
 * Render thread only: java-cef runs its callbacks inside {@link MCEF#pump()}, which the screen calls from render.
 */
public final class BrowserSession {

    /**
     * Diagnostic, off unless -Dintegratedntwiki.scrollBench=true: 3 s after a page loads it scrolls itself for 8 s from requestAnimationFrame
     * (no mouse involved) and logs how often Chromium really ran a frame ("[scrollbench]" in the game log, as a CONSOLE line). This
     * separates Chromium's own frame rate from how fast input events arrive.
     */
    private static final boolean SCROLL_BENCH = Boolean.getBoolean("integratedntwiki.scrollBench");
    private static final String SCROLL_BENCH_JS = "(function(){if(window.__sb)return;window.__sb=1;setTimeout(function(){var t0=performance.now(),last=t0,n=0,dir=1,gaps=[];"
            + "function step(t){gaps.push(t-last);last=t;n++;window.scrollBy(0,12*dir);"
            + "if(window.innerHeight+window.scrollY>=document.documentElement.scrollHeight-2)dir=-1;if(window.scrollY<=0)dir=1;"
            + "if(t-t0<8000){requestAnimationFrame(step);}else{gaps.sort(function(a,b){return a-b;});"
            + "console.log('[scrollbench] rAF '+(n*1000/(t-t0)).toFixed(1)+' fps over 8 s; gap p50='+gaps[gaps.length>>1].toFixed(1)+' p95='+gaps[Math.floor(gaps.length*0.95)].toFixed(1)+' ms');window.__sb=0;}}"
            + "requestAnimationFrame(step);},3000);})();";
    private static BrowserSession instance;

    public static BrowserSession get() {
        if (instance == null) instance = new BrowserSession();
        return instance;
    }

    // Concurrent: with the opt-in threaded Chromium loop the page callbacks look tabs up from Chromium's thread while the render thread edits them.
    private final List<BrowserTab> tabs = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** A link Chromium wants in a new tab; {@code activate} for Ctrl+Shift+click (open and switch to it). */
    private record Pending(String url, boolean activate) {}

    private static final int MAX_CLOSED = 10;
    private final Deque<Pending> pending = new java.util.concurrent.ConcurrentLinkedDeque<>();
    /** Addresses of closed tabs, most recent first (Ctrl+Shift+T reopens them). */
    private static final Deque<String> closed = new ArrayDeque<>();
    private int active;
    private int x, y, w, h;
    /** Maximized: the window fills the screen; {@code restore*} is where it goes back to. Same unit as x/y/w/h. */
    private boolean maximized;
    private int restoreX, restoreY, restoreW, restoreH;
    private boolean placed;
    /** Physical pixels per shell unit the rectangle above is expressed in (0 until first used). */
    private int unit;
    private final UrlBarState urlBar = new UrlBarState();
    private MCEFClient handlersOn;
    /** A message about a marker navigation (restored approximately, page failed ...) for the screen to show once. */
    private String notice;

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
            restoreX = ShellScale.convert(restoreX, unit, newUnit);
            restoreY = ShellScale.convert(restoreY, unit, newUnit);
            restoreW = ShellScale.convert(restoreW, unit, newUnit);
            restoreH = ShellScale.convert(restoreH, unit, newUnit);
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
        if (maximized) {
            x = 0;
            y = 0;
            w = screenW;
            h = screenH;
        }
        clamp(screenW, screenH);
    }

    public boolean maximized() { return maximized; }

    // ---- snapping (Phase 10). Same unit as x/y/w/h. A snapped window remembers its free size, like a desktop's.

    private final com.levviata.integratedntwiki.shell.desktop.ShellState shellState = new com.levviata.integratedntwiki.shell.desktop.ShellState();
    private com.levviata.integratedntwiki.shell.desktop.Box snapRestore;
    private com.levviata.integratedntwiki.shell.desktop.Box desktopBounds;

    /** Mode, drag and snap state of the shell (Minecraft-drawn or desktop). Survives the screen, like the tabs. */
    public com.levviata.integratedntwiki.shell.desktop.ShellState shell() { return shellState; }

    /** The window's rectangle on the desktop (desktop space), remembered while it is docked in Minecraft; null before it first left. */
    public com.levviata.integratedntwiki.shell.desktop.Box desktopBounds() { return desktopBounds; }
    public void setDesktopBounds(com.levviata.integratedntwiki.shell.desktop.Box bounds) { desktopBounds = bounds; }

    /** Applies a committed snap: the window takes {@code target} (shell units), remembering its free size for later. */
    public void snapTo(com.levviata.integratedntwiki.shell.desktop.Box target, int screenW, int screenH) {
        if (snapRestore == null) snapRestore = new com.levviata.integratedntwiki.shell.desktop.Box(x, y, w, h);
        maximized = false;
        x = target.x();
        y = target.y();
        w = target.w();
        h = target.h();
        clamp(screenW, screenH);
    }

    /** Whether the window is sitting in a snapped rectangle (picking it up returns it to its free size). */
    public boolean snappedRect() { return snapRestore != null; }

    /** A snapped window is picked up by its tab strip: its free size back, under the pointer (shell units). */
    public void restoreFromSnap(int pointerX, int pointerY, int screenW, int screenH) {
        if (snapRestore == null) return;
        w = snapRestore.w();
        h = snapRestore.h();
        snapRestore = null;
        x = WindowRestore.x(pointerX, screenW, w);
        y = WindowRestore.y(pointerY);
        clamp(screenW, screenH);
    }

    /** Any resize or maximize ends the snapped state and forgets the remembered size. */
    private void forgetSnap() {
        snapRestore = null;
        shellState.freeform();
    }

    /** Double-click on the empty tab strip: fill the screen, or go back to the previous size and place. */
    public void toggleMaximize(int screenW, int screenH) {
        snapRestore = null;
        shellState.freeform();
        if (maximized) {
            maximized = false;
            x = restoreX;
            y = restoreY;
            w = restoreW;
            h = restoreH;
        } else {
            restoreX = x;
            restoreY = y;
            restoreW = w;
            restoreH = h;
            maximized = true;
            x = 0;
            y = 0;
            w = screenW;
            h = screenH;
        }
        clamp(screenW, screenH);
    }

    /** A maximized window is pulled by its tab strip: back to its previous size, under the pointer (shell units). */
    public void restoreUnderPointer(int pointerX, int pointerY, int screenW, int screenH) {
        if (!maximized) return;
        maximized = false;
        w = restoreW;
        h = restoreH;
        x = WindowRestore.x(pointerX, screenW, w);
        y = WindowRestore.y(pointerY);
        clamp(screenW, screenH);
    }

    public void moveTo(int nx, int ny, int screenW, int screenH) {
        maximized = false;
        x = nx;
        y = ny;
        clamp(screenW, screenH);
    }

    /**
     * Resizing from an edge or corner: the pointer moved by ({@code dx}, {@code dy}) since the resize began with the window at
     * {@code start}. The edges in {@code mask} ({@link WindowResize} bits) follow it, the others stay, and the window keeps its
     * minimum size and the screen. Nothing changes (a snapped window stays snapped) while the result is the window as it is.
     */
    public void resizeFrom(com.levviata.integratedntwiki.shell.desktop.Box start, int mask, int dx, int dy, int screenW, int screenH) {
        com.levviata.integratedntwiki.shell.desktop.Box next = WindowResize.resize(start, mask, dx, dy, ShellLayout.MIN_W, ShellLayout.MIN_H,
                new com.levviata.integratedntwiki.shell.desktop.Box(0, 0, screenW, screenH));
        if (next.x() == x && next.y() == y && next.w() == w && next.h() == h) return;
        forgetSnap();
        maximized = false;
        x = next.x();
        y = next.y();
        w = next.w();
        h = next.h();
        clamp(screenW, screenH);
    }

    /** The window's rectangle (shell units). */
    public com.levviata.integratedntwiki.shell.desktop.Box windowBox() {
        return new com.levviata.integratedntwiki.shell.desktop.Box(x, y, w, h);
    }

    public void resizeTo(int nw, int nh, int screenW, int screenH) {
        forgetSnap();
        maximized = false;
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
        return new ShellLayout(x, y, w, h, tabs.size()).withActive(activeIndex()).withResizable(!maximized).withGrab(WindowResize.units(WikiConfig.RESIZE_GRAB.get(), unit));
    }

    public int windowX() { return x; }
    public int windowY() { return y; }
    public int windowW() { return w; }
    public int windowH() { return h; }

    // ---- tabs

    /** The configured tab limit (config {@code maxTabs}, default 8). Tabs already open when it is lowered stay. */
    public static int maxTabs() { return WikiConfig.MAX_TABS.get(); }

    public boolean tabLimitReached() { return tabs.size() >= maxTabs(); }

    public int tabCount() { return tabs.size(); }
    public int activeIndex() { return active; }
    public BrowserTab tab(int i) { return tabs.get(i); }
    public BrowserTab active() { return tabs.isEmpty() ? null : tabs.get(active); }
    public boolean isEmpty() { return tabs.isEmpty(); }

    /** Opens a tab. Needs Chromium to be running. Pixel size is the content area. */
    public BrowserTab openTab(String url, boolean activate, int pixelW, int pixelH) {
        if (tabs.size() >= maxTabs()) return null;
        MCEFBrowser browser = MCEF.createBrowser(url, false, Math.max(1, pixelW), Math.max(1, pixelH));
        BrowserTab tab = new BrowserTab(browser, url, pixelW, pixelH);
        tabs.add(tab);
        if (activate || tabs.size() == 1) select(tabs.size() - 1);
        else browser.setHidden(true);
        return tab;
    }

    /** Chromium wants a link in a new tab; it is created on the next frame (not from inside a CEF callback). */
    private boolean queueTab(String url) {
        if (tabs.size() + pending.size() >= maxTabs()) return false;
        // Ctrl+click and middle-click open a background tab; Ctrl+Shift+click opens it and switches to it. Chromium's
        // callback does not say which, but the keys are still down while it runs inside the click.
        // The window library's key state belongs to the render thread. From Chromium's own thread (threaded loop) the state the render
        // thread last saw is used: it is sampled every frame, and the click that caused this is a few milliseconds old at most.
        if (MCEF.isRenderThread()) sampleModifiers();
        pending.add(new Pending(url, ctrlDown && shiftDown));
        return true;
    }

    /**
     * The H key: show {@code url} in this window as a new active tab (created on the next frame, so it also works
     * before Chromium has started). At the tab limit the active tab is reused instead. Refused addresses are ignored.
     */
    public void showAddress(String url) {
        if (!WikiUrls.isTopLevelAllowed(url)) return;
        if (tabs.size() + pending.size() < maxTabs()) { pending.add(new Pending(url, true)); return; }
        BrowserTab now = active();
        if (now != null) now.browser().loadURL(url);
    }

    public void openPending(int pixelW, int pixelH) {
        Pending next;
        while ((next = pending.poll()) != null) openTab(next.url(), next.activate(), pixelW, pixelH);
    }

    // ---- tab navigation (Ctrl+Tab, Ctrl+1..9, Ctrl+Shift+T ...)

    public void nextTab() {
        if (tabs.size() > 1) select((active + 1) % tabs.size());
    }

    public void previousTab() {
        if (tabs.size() > 1) select((active + tabs.size() - 1) % tabs.size());
    }

    public void lastTab() {
        select(tabs.size() - 1);
    }

    /** Ctrl+1..8: the n-th tab (1-based); a tab that does not exist does nothing, as in Chrome. */
    public void selectNumber(int n) {
        if (n >= 1 && n <= tabs.size()) select(n - 1);
    }

    private static void remember(String url) {
        if (url == null || !WikiUrls.isTopLevelAllowed(url)) return;
        WikiLog.info("Closed tab remembered for reopening: {}", url);
        closed.push(url);
        while (closed.size() > MAX_CLOSED) closed.removeLast();
    }

    /** Moves a tab to a new position (drag to reorder). The active tab stays the same tab. */
    public void moveTab(int from, int to) {
        if (from < 0 || from >= tabs.size()) return;
        to = Math.max(0, Math.min(to, tabs.size() - 1));
        // pinned tabs stay in the group at the left, the others in the group after it
        int pinnedCount = pinnedCount();
        to = tabs.get(from).pinned() ? Math.min(to, pinnedCount - 1) : Math.max(to, pinnedCount);
        if (from == to) return;
        BrowserTab activeTab = tabs.get(active);
        BrowserTab moved = tabs.remove(from);
        tabs.add(to, moved);
        active = tabs.indexOf(activeTab);
    }

    public boolean hasClosedTabs() { return !closed.isEmpty(); }

    // ---- tab context menu support (Phase 8): pin, duplicate and the bulk closes

    public int indexOf(BrowserTab tab) { return tabs.indexOf(tab); }

    public int pinnedCount() {
        int n = 0;
        for (BrowserTab t : tabs) if (t.pinned()) n++;
        return n;
    }

    /** Pins or unpins a tab: it moves to the end of the pinned group (pin) or to just after it (unpin). */
    public void setPinned(BrowserTab tab, boolean pin) {
        int i = tabs.indexOf(tab);
        if (i < 0 || tab.pinned() == pin) return;
        tab.setPinned(pin);
        moveTab(i, pin ? pinnedCount() - 1 : pinnedCount());
    }

    /**
     * Opens a copy of a tab right after it and switches to it (same address and zoom; a fresh history, as for a reopened
     * tab). @return the new tab, or null (tab limit, or an address that cannot be opened)
     */
    public BrowserTab duplicateTab(BrowserTab source, int pixelW, int pixelH) {
        int i = tabs.indexOf(source);
        String url = source.url();
        if (i < 0 || url == null || url.isBlank() || !WikiUrls.isTopLevelAllowed(url)) return null;
        BrowserTab copy = openTab(url, true, pixelW, pixelH);
        if (copy == null) return null;
        copy.setZoomLevel(source.zoomLevel());
        moveTab(tabs.indexOf(copy), i + 1);
        return copy;
    }

    /** Closes every tab the test selects (never all of them) and keeps the shown tab, or else shows {@code fallback}. */
    private int closeMatching(java.util.function.Predicate<BrowserTab> doomed, BrowserTab fallback) {
        BrowserTab wasActive = active();
        List<BrowserTab> gone = new ArrayList<>();
        for (BrowserTab t : tabs) if (doomed.test(t)) gone.add(t);
        if (gone.isEmpty() || gone.size() == tabs.size()) return 0;
        for (int i = gone.size() - 1; i >= 0; i--) { // leftmost is remembered last, so it is reopened first
            BrowserTab t = gone.get(i);
            tabs.remove(t);
            remember(t.url());
            t.close();
        }
        if (tabs.contains(wasActive)) active = tabs.indexOf(wasActive);
        else select(Math.max(0, tabs.indexOf(fallback)));
        return gone.size();
    }

    private boolean isOther(BrowserTab t, BrowserTab keep) { return t != keep && !t.pinned(); }

    private boolean isRightOf(BrowserTab t, BrowserTab from) { return tabs.indexOf(t) > tabs.indexOf(from) && !t.pinned(); }

    public int countOthers(BrowserTab keep) {
        int n = 0;
        for (BrowserTab t : tabs) if (isOther(t, keep)) n++;
        return n;
    }

    public int countToRight(BrowserTab from) {
        int n = 0;
        for (BrowserTab t : tabs) if (isRightOf(t, from)) n++;
        return n;
    }

    /** "Close other tabs": pinned tabs stay. */
    public int closeOtherTabs(BrowserTab keep) { return closeMatching(t -> isOther(t, keep), keep); }

    /** "Close tabs to the right". */
    public int closeTabsToRight(BrowserTab from) { return closeMatching(t -> isRightOf(t, from), from); }

    private static String key(BrowserTab t) {
        String u = t.url();
        return u == null || u.isBlank() ? "\0" + System.identityHashCode(t) : u; // a tab with no address yet is nobody's duplicate
    }

    /** One tab per address survives: a pinned one, else {@code preferred}, else the leftmost. */
    private java.util.function.Predicate<BrowserTab> duplicates(BrowserTab preferred) {
        java.util.Map<String, BrowserTab> keep = new java.util.HashMap<>();
        for (BrowserTab t : tabs) if (t.pinned()) keep.putIfAbsent(key(t), t);
        keep.putIfAbsent(key(preferred), preferred);
        for (BrowserTab t : tabs) keep.putIfAbsent(key(t), t);
        return t -> keep.get(key(t)) != t && !t.pinned();
    }

    public int countDuplicates(BrowserTab preferred) {
        var test = duplicates(preferred);
        int n = 0;
        for (BrowserTab t : tabs) if (test.test(t)) n++;
        return n;
    }

    /** "Close duplicate tabs": tabs showing the same address as another one. */
    public int closeDuplicateTabs(BrowserTab preferred) { return closeMatching(duplicates(preferred), preferred); }

    /** Ctrl+Shift+T: opens the most recently closed tab again and switches to it. @return the new tab, or null */
    public BrowserTab reopenClosedTab(int pixelW, int pixelH) {
        WikiLog.info("Reopen closed tab: {} remembered, {} open (limit {})", closed.size(), tabs.size(), maxTabs());
        if (closed.isEmpty()) return null;
        String url = closed.pop();
        BrowserTab tab = openTab(url, true, pixelW, pixelH);
        if (tab == null) closed.push(url); // tab limit reached: keep it for later
        return tab;
    }

    public void select(int i) {
        if (i < 0 || i >= tabs.size()) return;
        for (int t = 0; t < tabs.size(); t++) {
            BrowserTab tab = tabs.get(t);
            if (t != i && !tab.browser().isHidden()) {
                tab.input().cancelAutoscroll(); // a hidden tab must not keep scrolling
                tab.browser().setFocus(false);
                tab.browser().setHidden(true);
            }
        }
        active = i;
        BrowserTab now = tabs.get(i);
        now.browser().setHidden(false);
        now.reapplyZoom(); // Chromium zooms per site; this tab keeps its own level
        now.input().focusBrowser();
    }

    /** Closes a tab and selects a neighbour. @return true if that was the last tab (the window should close) */
    public boolean closeTab(int i) {
        if (i < 0 || i >= tabs.size()) return tabs.isEmpty();
        BrowserTab gone = tabs.remove(i);
        remember(gone.url());
        gone.close();
        if (tabs.isEmpty()) return true;
        select(i < active ? active - 1 : Math.min(active, tabs.size() - 1));
        return false;
    }

    /** The screen closed but the window is only minimized: nothing may keep keyboard focus or paint. */
    public void onScreenHidden() {
        for (BrowserTab tab : tabs) {
            tab.input().cancelAutoscroll(); // nothing would end an autoscroll while the screen is not receiving input
            tab.browser().setFocus(false);
        }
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
        notice = null;
        // Like Chrome, closing the window keeps its tabs reopenable: remember them (the list is static, so it outlives
        // this session object; it holds only addresses, no browsers). Pushed last-to-first so tab 1 is reopened first.
        for (int i = tabs.size() - 1; i >= 0; i--) remember(tabs.get(i).url());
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

    private volatile boolean ctrlDown, shiftDown;

    /** Render thread: remembers whether Ctrl and Shift are held (for {@link #queueTab} when Chromium calls from another thread). */
    private void sampleModifiers() {
        long window = GLFW.glfwGetCurrentContext();
        if (window == 0L) return;
        ctrlDown = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
        shiftDown = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    /** Registers the load/title/address handlers once per Chromium client. Call each frame after MCEF initialised. */
    public void ensureHandlers() {
        if (MCEF.isRenderThread()) sampleModifiers();
        MCEFClient client = MCEF.getClient();
        if (handlersOn == client) return;
        handlersOn = client;
        client.addLoadHandler(new CefLoadHandlerAdapter() {
            @Override
            public void onLoadingStateChange(CefBrowser browser, boolean isLoading, boolean canGoBack, boolean canGoForward) {
                MCEF.onRenderThread(() -> {
                    BrowserTab tab = tabFor(browser);
                    if (tab != null) tab.setLoadingState(isLoading, canGoBack, canGoForward);
                });
            }

            @Override
            public void onLoadStart(CefBrowser browser, CefFrame frame, org.cef.network.CefRequest.TransitionType transitionType) {
                final boolean main = frame.isMain();
                MCEF.onRenderThread(() -> {
                    BrowserTab tab = tabFor(browser);
                    if (tab == null || !main) return;
                    tab.clearLoadError();
                    markerLoadStarted(tab);
                });
            }

            /**
             * The wiki could not be loaded (offline, DNS, timeout, certificate ...). Chromium's own error page would be
             * a navigation we do not control, so the shell draws the error over the page instead. Cancelled loads
             * (a new navigation, Stop) and loads our own URL policy blocked are not errors the user needs told about.
             */
            @Override
            public void onLoadError(CefBrowser browser, CefFrame frame, CefLoadHandler.ErrorCode errorCode, String errorText, String failedUrl) {
                final boolean main = frame.isMain();
                MCEF.onRenderThread(() -> {
                    BrowserTab tab = tabFor(browser);
                    if (tab == null || !main) return;
                    markerLoadFailed(tab, errorCode, failedUrl);
                    if (errorCode == CefLoadHandler.ErrorCode.ERR_ABORTED || errorCode == CefLoadHandler.ErrorCode.ERR_BLOCKED_BY_CLIENT) return;
                    WikiLog.info("Page failed to load: {} ({} {})", failedUrl, errorCode, errorText);
                    tab.setLoadError(String.valueOf(errorCode), failedUrl); // the code name; the shell explains it (LoadErrors)
                });
            }

            @Override
            public void onLoadEnd(CefBrowser browser, CefFrame frame, int httpStatusCode) {
                final boolean main = frame.isMain();
                final String frameUrl = frame.getURL();
                MCEF.onRenderThread(() -> {
                    BrowserTab tab = tabFor(browser);
                    if (tab == null || !main) return;
                    tab.reapplyZoom(); // a new page may have brought another tab's zoom for the same site
                    // Phase 8.5: remember what is right-clicked (for "Add marker here"), and go to the saved place if a marker sent us here
                    frame.executeJavaScript(MarkerScripts.CONTEXT_HOOK, frameUrl, 0);
                    if (SCROLL_BENCH) frame.executeJavaScript(SCROLL_BENCH_JS, frameUrl, 0);
                    markerLoadFinished(tab, httpStatusCode);
                    // No icon lookup here: the tab icon is the wiki's bundled one (see Favicons), so the page's HTML is not read per load.
                });
            }
        });
        client.addDisplayHandler(new CefDisplayHandlerAdapter() {
            @Override
            public void onTitleChange(CefBrowser browser, String title) {
                MCEF.onRenderThread(() -> {
                    BrowserTab tab = tabFor(browser);
                    if (tab != null) tab.setTitle(title);
                });
            }

            @Override
            public void onAddressChange(CefBrowser browser, CefFrame frame, String url) {
                final boolean main = frame.isMain();
                MCEF.onRenderThread(() -> {
                    BrowserTab tab = tabFor(browser);
                    if (tab != null && main) tab.setUrl(url);
                });
            }
        });
        WikiBrowserSecurity.setNewTabHandler((source, url) -> {
            boolean queued = queueTab(url);
            if (!queued) WikiLog.info("Tab limit reached; opening {} in the current tab", url);
            return queued;
        });
    }

    // ---- markers (Phase 8.5): go to a saved place, here or in a new tab

    /** What {@link #openMarker} did. */
    public enum MarkerOpen { NAVIGATING, RESTORING, NEW_TAB, BLOCKED, TAB_LIMIT, NO_TAB }

    /** A message the screen should show once (about the outcome of a marker navigation), or null. */
    public String takeNotice() {
        String n = notice;
        notice = null;
        return n;
    }

    private void notifyMarker(String key, Object... args) {
        notice = Component.translatable("integratedntwiki.marker." + key, args).getString();
    }

    /**
     * Takes the browser to a marker: loads its page and, once the page has loaded, scrolls to the saved place. In the
     * current tab this is an ordinary navigation (the tab's history gets an entry, Back returns to where it was); when
     * the tab already shows that page nothing is loaded again and only the position is restored. The marker is never
     * linked to the tab: only this one tab's transient "restore when loaded" note refers to it.
     *
     * @param inNewTab open it in a new tab (which is switched to) instead of the current one
     */
    public MarkerOpen openMarker(Marker marker, boolean inNewTab, int pixelW, int pixelH) {
        if (!WikiUrls.isTopLevelAllowed(marker.url())) { // a hand-edited entry can never make the browser load anything else
            IntegratedNTWiki.LOGGER.warn("Marker {} points to an address the browser may not open: {}", marker.id(), marker.url());
            return MarkerOpen.BLOCKED;
        }
        long now = System.currentTimeMillis();
        if (inNewTab) {
            BrowserTab opened = openTab(marker.url(), true, pixelW, pixelH);
            if (opened == null) return MarkerOpen.TAB_LIMIT;
            opened.setPendingMarker(new MarkerNavigation.Pending(marker, now, false));
            WikiLog.info("Marker {} opened in a new tab", marker.id());
            return MarkerOpen.NEW_TAB;
        }
        BrowserTab tab = active();
        if (tab == null) return MarkerOpen.NO_TAB;
        boolean samePage = marker.url().equals(MarkerCodec.canonicalUrl(tab.url()));
        if (samePage && tab.errorText() == null) {
            if (tab.loading()) { // its load is under way: restore when that load ends
                tab.setPendingMarker(new MarkerNavigation.Pending(marker, now, true));
            } else {
                tab.setPendingMarker(null);
                restorePosition(tab, marker);
            }
            return MarkerOpen.RESTORING;
        }
        tab.setPendingMarker(new MarkerNavigation.Pending(marker, now, false));
        tab.browser().loadURL(marker.url());
        WikiLog.info("Marker {} navigating", marker.id());
        return MarkerOpen.NAVIGATING;
    }

    /** Asks the page to scroll to the marker's place and tells the user when it could only be approximated or not found. */
    private void restorePosition(BrowserTab tab, Marker marker) {
        MCEFBrowser browser = tab.browser();
        PageQuery.ask(browser, browser.getMainFrame(), MarkerScripts.restoreBody(marker.position()), answer -> {
            if (!tabs.contains(tab)) return;
            switch (answer) {
                case "exact" -> { }
                case "text", "section", "approx" -> notifyMarker("approximate");
                default -> notifyMarker("notFound");
            }
        }, () -> {
            if (tabs.contains(tab)) notifyMarker("notFound");
        }, PageQuery.SLOW_TIMEOUT_MILLIS);
    }

    /** A main-frame load began: a marker navigation waiting for one is now the load being watched (or it expired). */
    private void markerLoadStarted(BrowserTab tab) {
        tab.setPendingMarker(MarkerNavigation.loadStarted(tab.pendingMarker(), System.currentTimeMillis()));
    }

    /** The main frame failed to load: if it was the marker's page, say so; if the watched load was cancelled, forget it. */
    private void markerLoadFailed(BrowserTab tab, CefLoadHandler.ErrorCode code, String failedUrl) {
        MarkerNavigation.Pending p = tab.pendingMarker();
        if (p == null) return;
        boolean aborted = code == CefLoadHandler.ErrorCode.ERR_ABORTED;
        boolean markerUrl = p.marker().url().equals(MarkerCodec.canonicalUrl(failedUrl));
        switch (MarkerNavigation.loadFailed(p, aborted, markerUrl)) {
            case DROP_SILENTLY -> tab.setPendingMarker(null);
            case DROP_AND_REPORT -> {
                tab.setPendingMarker(null);
                notifyMarker("pageFailed");
            }
            case KEEP -> { }
        }
    }

    /** The main frame finished loading: restore the position the tab was waiting to restore. */
    private void markerLoadFinished(BrowserTab tab, int httpStatus) {
        MarkerNavigation.Pending p = tab.pendingMarker();
        if (p == null) return;
        switch (MarkerNavigation.loadFinished(p, System.currentTimeMillis(), tab.errorText() != null, httpStatus)) {
            case IGNORE -> { }
            case DROP_EXPIRED -> tab.setPendingMarker(null);
            case REPORT_PAGE_FAILED -> {
                tab.setPendingMarker(null);
                notifyMarker("pageFailed");
            }
            case REPORT_HTTP_ERROR -> {
                tab.setPendingMarker(null);
                notifyMarker("pageStatus", String.valueOf(httpStatus));
            }
            case RESTORE -> {
                tab.setPendingMarker(null);
                restorePosition(tab, p.marker());
            }
        }
    }

    /** Opens the first tab if the session has none. */
    public void ensureFirstTab(int pixelW, int pixelH) {
        if (tabs.isEmpty() && pending.isEmpty()) {
            String first = startUrl != null && WikiUrls.isTopLevelAllowed(startUrl) ? startUrl : WikiUrls.HOME_URL;
            startUrl = null;
            openTab(first, true, pixelW, pixelH);
        }
    }

    private String startUrl;

    /** The page the first tab opens on instead of the home page (the desktop window's remembered page); used once. */
    public void setStartUrl(String url) { startUrl = url == null || url.isEmpty() ? null : url; }
}
