package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.browser.ExternalBrowser;
import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.mcef.ClipboardBridge;
import com.levviata.integratedntwiki.mcef.DesktopPump;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.mcef.MCEFBrowser;
import com.levviata.integratedntwiki.mcef.MCEFDownloadListener;
import com.levviata.integratedntwiki.shell.BrowserSession;
import com.levviata.integratedntwiki.shell.BrowserTab;
import com.levviata.integratedntwiki.shell.ControlSource;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.Shortcuts;
import com.levviata.integratedntwiki.shell.Zoom;
import com.levviata.integratedntwiki.shell.desktop.AwtMonitors;
import com.levviata.integratedntwiki.shell.desktop.Box;
import com.levviata.integratedntwiki.shell.desktop.Desktop;
import com.levviata.integratedntwiki.shell.desktop.DesktopHost;
import com.levviata.integratedntwiki.shell.desktop.DesktopSessionState;
import com.levviata.integratedntwiki.shell.desktop.DesktopShellWindow;
import com.levviata.integratedntwiki.shell.desktop.GlobalHotkey;
import com.levviata.integratedntwiki.shell.desktop.HotkeyKeys;
import com.levviata.integratedntwiki.shell.desktop.Monitor;
import com.levviata.integratedntwiki.shell.desktop.SnapSettings;
import java.awt.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.swing.SwingUtilities;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Render-thread side of the desktop shell: owns the {@link DesktopShellWindow} (which lives on the AWT thread), moves the shell
 * between Minecraft and the desktop, pumps Chromium while the window is up, forwards its input, and runs the F9 hotkey.
 * Threads: the window calls {@link DesktopHost} methods from AWT; every one of them is queued here and run by {@link #tick} on
 * Minecraft's render thread, the only thread allowed to touch Chromium and the config.
 */
public final class DesktopShell {
    private static final Queue<Runnable> inbox = new ConcurrentLinkedQueue<>();
    private static DesktopShellWindow window;
    private static volatile boolean shown;
    private static boolean handoff;
    private static String status = "";
    private static long statusUntil;
    private static MCEFBrowser sinkOn;

    private DesktopShell() {}

    public static boolean available() {
        return WikiConfig.DESKTOP_WINDOW.get() && AwtMonitors.available() && MCEF.state() != MCEF.State.FAILED;
    }

    public static boolean visible() { return shown; }

    private static volatile String failure = "";

    /** Why the desktop window last could not open (short, for the status line; the log has the same text). */
    public static String failureReason() { return failure; }

    private static boolean fail(String why) {
        failure = why;
        WikiLog.warn("Desktop window unavailable: {}", why);
        return false;
    }

    /** Names the first condition that rules the desktop window out, or null when it can be tried. */
    private static String blocker() {
        if (!WikiConfig.DESKTOP_WINDOW.get()) return "the desktopWindow config option is off";
        if (!AwtMonitors.available()) return "AWT is headless or missing (" + AwtMonitors.describe() + ") " + AwtMonitors.lastProblem();
        if (MCEF.state() == MCEF.State.FAILED) return "Chromium failed to start";
        return null;
    }

    // ---- entering the desktop

    /** The window opens at its remembered place, or centred on the monitor the pointer is on (F9 outside Minecraft, "move to desktop"). */
    public static boolean openCentered() {
        return openCentered(true);
    }

    /** @param focus false: show without taking the keyboard (a lookup from the game: the player keeps playing) */
    public static boolean openCentered(boolean focus) {
        String why = blocker();
        if (why != null) return fail(why);
        restoreSession();
        MCEF.prepare();
        List<Monitor> monitors = AwtMonitors.read();
        if (monitors.isEmpty()) return fail("AWT reported no monitors " + AwtMonitors.lastProblem());
        if (!ensureWindow()) return false; // nothing changes when there is no window to show (the reason is set)
        SnapSettings s = WikiConfig.snapSettings();
        Point p = AwtMonitors.pointer();
        Monitor here = p == null ? monitors.get(0) : Desktop.monitorAt(monitors, p.x, p.y);
        BrowserSession session = BrowserSession.get();
        Box saved = session.desktopBounds();
        Box bounds = saved != null && Desktop.monitorFor(monitors, saved) == here
                ? Desktop.ensureReachable(saved, monitors, ShellLayout.TAB_BAR + ShellLayout.FRAME_TOP, 100)
                : Desktop.centered(here.work(), s.desktopWidth(), s.desktopHeight(), ShellLayout.MIN_W, ShellLayout.MIN_H);
        session.shell().toDesktop();
        shown = true;
        DesktopShellWindow w = window;
        SwingUtilities.invokeLater(() -> {
            try { w.setSettings(s); w.show(bounds, focus, focus); } catch (Throwable t) { showFailed(t); }
        });
        return true;
    }

    private static boolean sessionRestored;

    /**
     * The first time the desktop window opens in a run, the place and page of the last run's window are loaded (only where this run
     * has none yet: a window already moved, or tabs already open, win). Cookies and logins are Chromium's, not part of this.
     */
    private static void restoreSession() {
        if (sessionRestored) return;
        sessionRestored = true;
        BrowserSession session = BrowserSession.get();
        DesktopSessionState.decode(WikiConfig.DESKTOP_SESSION.get(), WikiUrls::isTopLevelAllowed).ifPresent(state -> {
            if (session.desktopBounds() == null) session.setDesktopBounds(state.bounds());
            if (session.tabCount() == 0) session.setStartUrl(state.url());
        });
    }

    /** Writes where the window is and which page it shows, so the next run (or the next opening) continues there. Only when it changed. */
    private static void saveSession() {
        BrowserSession session = BrowserSession.get();
        BrowserTab tab = session.active();
        DesktopSessionState.of(session.desktopBounds(), tab == null ? null : tab.url()).ifPresent(state -> {
            String text = state.encode();
            if (text.equals(WikiConfig.DESKTOP_SESSION.get())) return;
            WikiConfig.DESKTOP_SESSION.set(text);
            WikiConfig.DESKTOP_SESSION.save();
        });
    }

    /**
     * The "open desktop browser window" key: starts the desktop window through the normal path ({@link #openCentered}: same checks,
     * same session, same remembered place), or brings it to the front when it is already up. If the desktop window cannot be used
     * the Minecraft-drawn shell opens instead, and the reason is in the log and {@link #failureReason()}.
     */
    public static void launch() {
        Minecraft mc = Minecraft.getInstance();
        if (shown) {
            raise(true);
            return;
        }
        if (mc.gui.screen() instanceof ChromiumProofScreen s) s.onClose(); // the shell is open in Minecraft: it moves, no second window
        if (!openCentered()) ChromiumProofScreen.open(mc);
    }

    /** The pointer pulled the shell out of the Minecraft window; the window appears under the pointer and follows it until release. */
    public static boolean tearOff(int grabShellX, int grabShellY, int shellW, int shellH, int unit) {
        String why = blocker();
        if (why != null) return fail(why);
        Point p = AwtMonitors.pointer();
        List<Monitor> monitors = AwtMonitors.read();
        if (p == null || monitors.isEmpty()) return fail("AWT gave no pointer position or monitors " + AwtMonitors.lastProblem());
        MCEF.prepare();
        if (!ensureWindow()) return false;
        Monitor m = Desktop.monitorAt(monitors, p.x, p.y);
        Box at = Desktop.tearOff(p.x, p.y, grabShellX, grabShellY, shellW, shellH, unit, m.scale());
        int gx = Desktop.shellToDesktop(grabShellX, unit, m.scale()), gy = Desktop.shellToDesktop(grabShellY, unit, m.scale());
        BrowserSession.get().shell().toDesktop();
        shown = true;
        handoff = true;
        DesktopShellWindow w = window;
        SnapSettings s = WikiConfig.snapSettings();
        SwingUtilities.invokeLater(() -> {
            try { w.setSettings(s); w.beginHandoff(at, gx, gy); } catch (Throwable t) { showFailed(t); }
        });
        return true;
    }

    public static void handoffMove() {
        Point p = AwtMonitors.pointer();
        DesktopShellWindow w = window;
        if (!handoff || p == null || w == null) return;
        SwingUtilities.invokeLater(() -> w.handoffTo(p.x, p.y));
    }

    public static void handoffRelease() {
        DesktopShellWindow w = window;
        if (!handoff || w == null) return;
        handoff = false;
        SwingUtilities.invokeLater(w::handoffRelease);
    }

    /**
     * Called when something wants to open the wiki in Minecraft while the shell lives on the desktop: it is shown there instead.
     * @param url an address to show, or null for the F9 toggle (shows the window, or puts it away when it is up)
     * @return true when handled here (the caller must not open a Minecraft screen)
     */
    public static boolean interceptOpen(String url) {
        BrowserSession session = BrowserSession.get();
        if (window == null || !session.shell().onDesktop()) return false;
        if (url != null) {
            session.showAddress(url);
            if (!shown) openCentered(false); // H / JEI lookups: the page appears over the game, the game keeps the keyboard
            else raise(false);
        } else if (shown) hide();
        else openCentered();
        return true;
    }

    private static void raise(boolean focus) {
        DesktopShellWindow w = window;
        if (w != null) SwingUtilities.invokeLater(() -> w.show(w.bounds(), focus, focus));
    }

    /**
     * The window could not be shown (AWT failed on the AWT thread). The shell must not stay in desktop mode with nothing on the
     * desktop, or the browser would be neither in Minecraft nor on screen: it goes back to Minecraft and F9 opens it there again.
     */
    private static void showFailed(Throwable t) {
        WikiLog.error("The desktop window could not be shown; the browser stays in Minecraft", t);
        inbox.add(() -> {
            hide();
            BrowserSession.get().shell().dock(false);
        });
    }

    private static boolean ensureWindow() {
        if (window != null) return true;
        DesktopShellWindow[] made = new DesktopShellWindow[1];
        Runnable create = () -> made[0] = new DesktopShellWindow(new Host(), Component.translatable("integratedntwiki.desktop.title").getString());
        try {
            if (SwingUtilities.isEventDispatchThread()) create.run();
            else SwingUtilities.invokeAndWait(create);
        } catch (Exception e) {
            WikiLog.error("Could not create the desktop window", e);
            Throwable root = e.getCause() != null ? e.getCause() : e;
            failure = "could not create the window: " + root;
            return false;
        }
        window = made[0];
        return window != null;
    }

    // ---- leaving the desktop

    /** Puts the window away; the session and its tabs stay, and so does the window's place. */
    public static void hide() {
        if (!shown) return;
        saveSession();
        shown = false;
        handoff = false;
        detachSink();
        DesktopShellWindow w = window;
        if (w != null) SwingUtilities.invokeLater(w::hide);
        BrowserSession session = BrowserSession.get();
        BrowserTab tab = session.active();
        if (tab != null) tab.browser().setFocus(false);
    }

    private static void detachSink() {
        if (sinkOn != null && !sinkOn.isClosed()) sinkOn.setFrameSink(null);
        sinkOn = null;
    }

    /** Back into Minecraft: the window closes, the game window is brought forward and the Minecraft-drawn shell opens. */
    private static void dockNow() {
        hide(); // also remembers where the desktop window was, for the next time it is opened
        BrowserSession.get().shell().dock(false);
        bringGameForward();
        ChromiumProofScreen.open(Minecraft.getInstance()); // the same session: its tabs and pages are what is shown, no new browser
    }

    /**
     * Brings the game window to the front (an explicit user action: the dock button) without changing its size or state.
     * {@code glfwRestoreWindow} is only for a minimized (iconified) window: called on a maximized one it UN-maximizes it, which is
     * what resized Minecraft's window every time the shell was docked.
     */
    private static void bringGameForward() {
        long handle = GLFW.glfwGetCurrentContext();
        if (GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE) GLFW.glfwRestoreWindow(handle);
        GLFW.glfwFocusWindow(handle);
    }

    /** The browser session ended (close button, last tab closed). */
    private static void closeSessionNow() {
        hide();
        BrowserSession.get().dispose();
    }

    public static void shutdown() {
        GlobalHotkey.shutdown();
        if (shown) saveSession();
        DesktopShellWindow w = window;
        window = null;
        shown = false;
        if (w != null) SwingUtilities.invokeLater(w::dispose);
    }

    // ---- per tick / frame (render thread)

    /** F9 outside Minecraft: claim the key only while the game is in the background, and act on a press. */
    private static void hotkey(Minecraft mc) {
        if (!GlobalHotkey.supported()) return;
        boolean focused = GLFW.glfwGetWindowAttrib(GLFW.glfwGetCurrentContext(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
        boolean wanted = WikiConfig.GLOBAL_HOTKEY.get() && available() && !focused;
        int spec = 0;
        if (wanted) {
            var key = WikiKeys.OPEN_CHROMIUM_TEST;
            if (!key.isUnbound()) spec = HotkeyKeys.spec(keyCode(key), 0);
        }
        GlobalHotkey.setDesired(spec);
        if (!GlobalHotkey.consumePress()) return;
        if (shown) { hide(); return; }
        if (mc.gui.screen() instanceof ChromiumProofScreen s) s.onClose(); // the shell was open inside the background game: it moves to the desktop
        openCentered();
    }

    private static int keyCode(net.minecraft.client.KeyMapping key) {
        return com.mojang.blaze3d.platform.InputConstants.getKey(key.saveString()).getValue();
    }

    /** Called from the client tick and every frame. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        GlobalHotkey.setLogger(m -> WikiLog.warn(m));
        hotkey(mc);
        Runnable task;
        while ((task = inbox.poll()) != null) {
            try { task.run(); } catch (RuntimeException e) { WikiLog.error("Desktop shell task failed", e); }
        }
        DesktopShellWindow w = window;
        if (!shown || w == null) return;
        if (mc.gui.screen() instanceof ChromiumProofScreen) return; // that screen pumps and draws for itself
        BrowserSession session = BrowserSession.get();
        String message = "";
        if (MCEF.state() == MCEF.State.FAILED) message = Component.translatable("integratedntwiki.chromium.failed").getString();
        else if (MCEF.state() == MCEF.State.DOWNLOADING) {
            MCEFDownloadListener d = MCEFDownloadListener.INSTANCE;
            message = Component.translatable("integratedntwiki.chromium.downloading", String.valueOf(d.getTask()), Math.round(d.getProgress() * 100)).getString();
        } else if (MCEF.initialize()) {
            session.ensureHandlers();
            int pw = w.contentPixelsW(), ph = w.contentPixelsH();
            session.ensureFirstTab(pw, ph);
            session.openPending(pw, ph);
            BrowserTab tab = session.active();
            if (tab != null) {
                tab.resizeIfNeeded(pw, ph);
                MCEFBrowser b = tab.browser();
                if (sinkOn != b) {
                    detachSink();
                    b.setFrameSink(w.sink()); // invalidates: the new page is painted in full
                    sinkOn = b;
                }
                b.setFocus(w.pageKeyboard());
            }
            DesktopPump.frame();
        }
        String failure = ExternalBrowser.takeFailure();
        if (failure != null) say(Component.translatable("integratedntwiki.external." + failure + "Failed").getString());
        if (System.currentTimeMillis() < statusUntil) message = status;
        w.setOnTop(WikiConfig.DESKTOP_ON_TOP.get());
        w.setToggleKey(toggleKeyCode());
        var controls = WikiKeys.OPEN_CONTROL_LIST;
        if (controls.isUnbound()) w.setControlsKey(-1, 0);
        else w.setControlsKey(keyCode(controls), WikiKeys.modifierMask(controls));
        w.publish(snapshot(session, message));
    }

    private static int toggleKeyCode() {
        var key = WikiKeys.OPEN_CHROMIUM_TEST;
        return key.isUnbound() ? -1 : keyCode(key);
    }

    private static java.awt.image.BufferedImage tabIconImage;

    /** The wiki icon as the Minecraft-drawn tabs show it (the bundled favicon), built once from the same pixels. */
    private static java.awt.image.BufferedImage tabIcon() {
        if (tabIconImage == null) {
            int[] pixels = com.levviata.integratedntwiki.shell.Favicons.pixels();
            int size = com.levviata.integratedntwiki.shell.FaviconSupport.SIZE;
            if (pixels == null || pixels.length != size * size) return null;
            java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, size, size, pixels, 0, size);
            tabIconImage = image;
        }
        return tabIconImage;
    }

    private static DesktopShellWindow.Snapshot snapshot(BrowserSession s, String message) {
        List<DesktopShellWindow.TabInfo> tabs = new ArrayList<>();
        java.awt.image.BufferedImage icon = tabIcon();
        for (int i = 0; i < s.tabCount(); i++) tabs.add(new DesktopShellWindow.TabInfo(s.tab(i).displayTitle(), s.tab(i).pinned(), s.tab(i).loading(), icon));
        BrowserTab a = s.active();
        return new DesktopShellWindow.Snapshot(tabs, s.activeIndex(), a != null && a.canGoBack(), a != null && a.canGoForward(), a != null && a.loading(),
                a == null || a.url() == null ? "" : a.url(), a == null ? "" : a.displayTitle(), message,
                Component.translatable("integratedntwiki.desktop.dock").getString(), a == null ? Zoom.DEFAULT_PERCENT : Zoom.percent(a.zoomLevel()));
    }

    private static void say(String message) {
        status = message;
        statusUntil = System.currentTimeMillis() + 4000;
    }

    // ---- input from the window (queued; runs on the render thread)

    private static void run(java.util.function.Consumer<MCEFBrowser> action) {
        inbox.add(() -> {
            BrowserTab tab = BrowserSession.get().active();
            if (tab != null && !tab.browser().isClosed()) action.accept(tab.browser());
        });
    }

    private static final class Host implements DesktopHost {
        @Override public void mouseMove(int px, int py, int mods) { run(b -> b.sendMouseMove(px, py, mods)); }
        @Override public void mouseExit(int px, int py) { run(b -> b.sendMouseExit(px, py)); }
        @Override public void mousePress(int px, int py, int button, int clicks, int mods) { run(b -> b.sendMousePress(px, py, button, clicks, mods)); }
        @Override public void mouseRelease(int px, int py, int button, int clicks, int mods) { run(b -> b.sendMouseRelease(px, py, button, clicks, mods)); }
        @Override public void wheel(int px, int py, double amount, int mods) { run(b -> b.sendMouseWheel(px, py, amount, mods)); }

        @Override public void keyPress(int key, int mods) {
            run(b -> {
                b.sendKeyPress(key, GLFW.glfwGetKeyScancode(key), mods);
                // like the Minecraft-drawn shell: Chromium submits forms on the text event, which GLFW does not send for Enter
                if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && (mods & GLFW.GLFW_MOD_ALT) == 0)
                    b.sendKeyTyped('\r', mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT));
            });
        }

        @Override public void keyRelease(int key, int mods) { run(b -> b.sendKeyRelease(key, GLFW.glfwGetKeyScancode(key), mods)); }
        @Override public void keyTyped(char c, int mods) { run(b -> b.sendKeyTyped(c, mods)); }
        @Override public void clip(boolean cut) { run(b -> ClipboardBridge.copy(b, cut)); }

        @Override public void pageFocus(boolean focused) { run(b -> b.setFocus(focused)); }

        @Override public void shortcut(Shortcuts.Match m) { inbox.add(() -> runShortcut(m)); }

        @Override public void selectTab(int i) { inbox.add(() -> { if (i >= 0 && i < BrowserSession.get().tabCount()) BrowserSession.get().select(i); }); }
        @Override public void closeTab(int i) { inbox.add(() -> { BrowserSession s = BrowserSession.get(); if (i >= 0 && i < s.tabCount() && s.closeTab(i)) closeSessionNow(); }); }
        @Override public void newTab() { inbox.add(DesktopShell::newTabNow); }
        @Override public void back() { run(b -> { if (b.canGoBack()) b.goBack(); }); }
        @Override public void forward() { run(b -> { if (b.canGoForward()) b.goForward(); }); }

        @Override public void reloadOrStop() {
            inbox.add(() -> {
                BrowserTab t = BrowserSession.get().active();
                if (t == null) return;
                if (t.loading()) t.browser().stopLoad(); else t.browser().reload();
            });
        }

        @Override public void navigate(String typed) {
            inbox.add(() -> {
                var url = UrlInput.toUrl(typed);
                BrowserTab t = BrowserSession.get().active();
                if (url.isEmpty() || t == null) return;
                if (WikiUrls.isExternalProtocol(url.get())) { // mailto: / xmpp: go to the user's own programs, never to a tab
                    if (!ExternalBrowser.open(url.get())) say(Component.translatable("integratedntwiki.urlbar.blocked").getString());
                    return;
                }
                if (!WikiUrls.isTopLevelAllowed(url.get())) { say(Component.translatable("integratedntwiki.urlbar.blocked").getString()); return; }
                t.browser().loadURL(url.get());
            });
        }

        @Override public void controls() { inbox.add(DesktopShell::showControlsNow); }
        @Override public void closeSession() { inbox.add(DesktopShell::closeSessionNow); }
        @Override public void dock() { inbox.add(DesktopShell::dockNow); }
        @Override public void hide() { inbox.add(DesktopShell::hide); }
        @Override public void boundsChanged(Box b) { inbox.add(() -> BrowserSession.get().setDesktopBounds(b)); }
    }

    /** Reads the controls from the game now and shows them in the window (the lines are built on the render thread, where the options live). */
    public static void showControlsNow() {
        DesktopShellWindow w = window;
        if (w == null) return;
        w.setControlsTitle(ControlSource.labels().title());
        w.showControls(ControlSource.lines(Minecraft.getInstance()));
    }

    /**
     * The openControlList key while the shell lives on the desktop: the key map opens in that window (shown first if it was put away).
     * @return true when handled here
     */
    public static boolean interceptControls() {
        BrowserSession session = BrowserSession.get();
        if (window == null || !session.shell().onDesktop()) return false;
        if (!shown) openCentered();
        else raise(true);
        showControlsNow();
        return true;
    }

    private static void newTabNow() {
        DesktopShellWindow w = window;
        if (w == null) return;
        if (BrowserSession.get().openTab(WikiUrls.HOME_URL, true, w.contentPixelsW(), w.contentPixelsH()) == null)
            say(Component.translatable("integratedntwiki.tabs.limit", String.valueOf(BrowserSession.maxTabs())).getString());
    }

    private static void runShortcut(Shortcuts.Match m) {
        BrowserSession s = BrowserSession.get();
        DesktopShellWindow w = window;
        BrowserTab tab = s.active();
        if (tab == null || w == null) return;
        switch (m.action()) {
            case NEW_TAB -> newTabNow();
            case REOPEN_TAB -> s.reopenClosedTab(w.contentPixelsW(), w.contentPixelsH());
            case CLOSE_TAB -> { if (s.closeTab(s.activeIndex())) closeSessionNow(); }
            case CLOSE_WINDOW -> closeSessionNow();
            case NEXT_TAB -> s.nextTab();
            case PREVIOUS_TAB -> s.previousTab();
            case SELECT_TAB -> s.selectNumber(m.tab());
            case LAST_TAB -> s.lastTab();
            case BACK -> { if (tab.canGoBack()) tab.browser().goBack(); }
            case FORWARD -> { if (tab.canGoForward()) tab.browser().goForward(); }
            case HOME -> tab.browser().loadURL(WikiUrls.HOME_URL);
            case RELOAD -> tab.browser().reload();
            case HARD_RELOAD -> tab.browser().reloadIgnoreCache();
            case ZOOM_IN -> tab.setZoomLevel(Zoom.step(tab.zoomLevel(), 1));
            case ZOOM_OUT -> tab.setZoomLevel(Zoom.step(tab.zoomLevel(), -1));
            case ZOOM_RESET -> tab.setZoomLevel(0);
            default -> { } // find, markers, pane cycling: Minecraft-drawn shell only (dock the window to use them)
        }
    }
}
