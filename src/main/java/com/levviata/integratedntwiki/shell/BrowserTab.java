package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.mcef.BrowserInput;
import com.levviata.integratedntwiki.mcef.MCEFBrowser;
import net.minecraft.network.chat.Component;

/** One Chromium browser plus what the shell shows about it. Updated by Chromium callbacks, read by the screen. */
public final class BrowserTab {
    private final MCEFBrowser browser;
    private final BrowserInput input;
    private volatile String title = "";
    private volatile String url;
    private volatile boolean loading = true, canGoBack, canGoForward;
    /** Set when the main frame failed to load (Chromium's error text + the address); cleared when the next load starts. */
    private volatile String errorText, errorUrl;
    private Favicons.Entry icon;
    private String iconUrl = "";
    private int pixelWidth, pixelHeight;
    private double zoomLevel;
    /** Pinned tabs sit at the left, show no close button and are kept by "Close other tabs". */
    private boolean pinned;
    /** A marker this tab was sent to; its saved position is restored when the page has loaded (Phase 8.5). */
    private volatile MarkerNavigation.Pending pendingMarker;

    BrowserTab(MCEFBrowser browser, String url, int pixelWidth, int pixelHeight) {
        this.browser = browser;
        this.input = new BrowserInput(browser);
        this.url = url;
        this.pixelWidth = pixelWidth;
        this.pixelHeight = pixelHeight;
    }

    public MCEFBrowser browser() { return browser; }
    public BrowserInput input() { return input; }
    public String url() { return url; }
    public boolean loading() { return loading; }
    public boolean canGoBack() { return canGoBack; }
    public boolean canGoForward() { return canGoForward; }
    public Favicons.Entry icon() { return icon; }
    public String errorText() { return errorText; }
    public String errorUrl() { return errorUrl; }
    public boolean pinned() { return pinned; }
    public MarkerNavigation.Pending pendingMarker() { return pendingMarker; }

    /** The title to show: the page title, else its address, else "New Tab". */
    public String displayTitle() {
        String t = title;
        if (t != null && !t.isBlank()) return t;
        String u = url;
        return u != null && !u.isBlank() ? u : Component.translatable("integratedntwiki.browser.newTab").getString();
    }

    void setLoadError(String text, String url) { this.errorText = text; this.errorUrl = url; }
    void clearLoadError() { this.errorText = null; this.errorUrl = null; }
    void setTitle(String title) { this.title = title; }
    void setPinned(boolean pinned) { this.pinned = pinned; }
    void setPendingMarker(MarkerNavigation.Pending pending) { this.pendingMarker = pending; }
    void setUrl(String url) { this.url = url; }
    void setLoadingState(boolean loading, boolean canGoBack, boolean canGoForward) {
        this.loading = loading;
        this.canGoBack = canGoBack;
        this.canGoForward = canGoForward;
    }

    /**
     * @param declared whether the page names this icon itself (false: {@code url} is only the {@code /favicon.ico} guess)
     * @return true if the icon URL changed and a new icon was requested
     */
    boolean setIconUrl(String url, boolean declared) {
        if (url == null || url.equals(iconUrl)) return false;
        iconUrl = url;
        icon = Favicons.request(url, declared);
        return true;
    }

    // ---- zoom: Chromium's own page zoom (CEF zoom level, 0.0 = 100%), remembered per tab

    /** The zoom level this tab is meant to have; reapplied when the tab is shown and after each page load. */
    public double zoomLevel() { return zoomLevel; }

    /** What Chromium reports right now (shown in the zoom menu, so it is never a guess). */
    public double actualZoomLevel() { return browser.getZoomLevel(); }

    public void setZoomLevel(double level) {
        zoomLevel = level;
        browser.setZoomLevel(level);
    }

    /**
     * Chromium keeps zoom per site, so two tabs on the same site would otherwise share one zoom. Putting this tab's own
     * level back whenever it is shown or has finished loading is what makes zoom per tab.
     */
    void reapplyZoom() {
        if (Math.abs(browser.getZoomLevel() - zoomLevel) > 1e-3) browser.setZoomLevel(zoomLevel);
    }

    /** Resizes Chromium's view when the content area changed (pixels). */
    public void resizeIfNeeded(int width, int height) {
        if (width == pixelWidth && height == pixelHeight) return;
        pixelWidth = width;
        pixelHeight = height;
        browser.resize(width, height);
    }

    void close() {
        browser.setFocus(false);
        browser.close();
    }
}
