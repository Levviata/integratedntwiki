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
    private Favicons.Entry icon;
    private String iconUrl = "";
    private int pixelWidth, pixelHeight;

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

    /** The title to show: the page title, else its address, else "New Tab". */
    public String displayTitle() {
        String t = title;
        if (t != null && !t.isBlank()) return t;
        String u = url;
        return u != null && !u.isBlank() ? u : Component.translatable("integratedntwiki.browser.newTab").getString();
    }

    void setTitle(String title) { this.title = title; }
    void setUrl(String url) { this.url = url; }
    void setLoadingState(boolean loading, boolean canGoBack, boolean canGoForward) {
        this.loading = loading;
        this.canGoBack = canGoBack;
        this.canGoForward = canGoForward;
    }

    /** @return true if the icon URL changed and a new icon was requested */
    boolean setIconUrl(String url) {
        if (url == null) return false;
        boolean changed = !url.equals(iconUrl);
        iconUrl = url;
        // Request again on subsequent loads when the previous fetch failed; successful entries are cached.
        icon = Favicons.request(url);
        return changed;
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
