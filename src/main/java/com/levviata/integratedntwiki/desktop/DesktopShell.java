package com.levviata.integratedntwiki.desktop;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.browser.ExternalBrowser;
import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.client.WikiKeys;
import com.levviata.integratedntwiki.config.MarkerStorage;
import com.levviata.integratedntwiki.config.WikiConfig;
import com.levviata.integratedntwiki.mcef.ChromiumProofScreen;
import com.levviata.integratedntwiki.mcef.ClipboardBridge;
import com.levviata.integratedntwiki.mcef.DesktopPump;
import com.levviata.integratedntwiki.mcef.MCEF;
import com.levviata.integratedntwiki.mcef.MCEFBrowser;
import com.levviata.integratedntwiki.mcef.MCEFDownloadListener;
import com.levviata.integratedntwiki.mcef.PageQuery;
import com.levviata.integratedntwiki.shell.BrowserSession;
import com.levviata.integratedntwiki.shell.BrowserTab;
import com.levviata.integratedntwiki.shell.ContextMenu;
import com.levviata.integratedntwiki.shell.ControlSource;
import com.levviata.integratedntwiki.shell.LoadErrors;
import com.levviata.integratedntwiki.shell.Marker;
import com.levviata.integratedntwiki.shell.MarkerCodec;
import com.levviata.integratedntwiki.shell.MarkerScripts;
import com.levviata.integratedntwiki.shell.MarkerStore;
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
    /** The open context menu's rows (parallel to what the window shows) and whose it is; a tab or marker menu is not replaced by a page-menu request. */
    private enum MenuKind { NONE, PAGE, TAB, MARKER }
    private static List<Runnable> menuActions = List.of();
    private static MenuKind menuKind = MenuKind.NONE;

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
    public static void restoreSession() {
        if (sessionRestored) return;
        sessionRestored = true;
        BrowserSession session = BrowserSession.get();
        DesktopSessionState.decode(WikiConfig.DESKTOP_SESSION.get(), WikiUrls::isTopLevelAllowed).ifPresent(state -> {
            if (session.desktopBounds() == null && state.bounds() != null) session.setDesktopBounds(state.bounds());
            if (session.tabCount() == 0) session.setStartUrl(state.url());
        });
    }

    /**
     * Writes where the desktop window is and which page the active tab shows, so the next run continues there. The Minecraft-drawn shell
     * shares the page (and keeps the window's place that was stored, if it never opened the desktop window this run). Only when it changed.
     */
    public static void rememberSession() {
        BrowserSession session = BrowserSession.get();
        BrowserTab tab = session.active();
        com.levviata.integratedntwiki.shell.desktop.Box bounds = session.desktopBounds();
        if (bounds == null) bounds = DesktopSessionState.decode(WikiConfig.DESKTOP_SESSION.get(), u -> true).map(DesktopSessionState::bounds).orElse(null);
        String url = tab == null || tab.url() == null || !WikiUrls.isTopLevelAllowed(tab.url()) ? "" : tab.url();
        DesktopSessionState.withPage(bounds, url).ifPresent(state -> {
            String text = state.encode();
            if (text.equals(WikiConfig.DESKTOP_SESSION.get())) return;
            WikiConfig.DESKTOP_SESSION.set(text);
            WikiConfig.DESKTOP_SESSION.save();
        });
    }

    private static void saveSession() {
        rememberSession();
    }

    /**
     * The "open desktop browser window" key: starts the desktop window through the normal path ({@link #openCentered}: same checks,
     * same session, same remembered place), or brings it to the front when it is already up. If the desktop window cannot be used
     * the Minecraft-drawn shell opens instead, and the reason is in the log and {@link #failureReason()}.
     */
    public static void launch() {
        launch(true);
    }

    /** @param focus false: the window appears in front but the game keeps the keyboard and the OS focus (opened from the controller, which only the focused game reads) */
    public static void launch(boolean focus) {
        Minecraft mc = Minecraft.getInstance();
        if (shown) {
            raise(focus);
            return;
        }
        if (mc.gui.screen() instanceof ChromiumProofScreen s) s.onClose(); // the shell is open in Minecraft: it moves, no second window
        if (!openCentered(focus)) ChromiumProofScreen.open(mc);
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
        boolean background = url != null && backgroundLookupUntil != 0 && System.nanoTime() - backgroundLookupUntil < 0 && available(); // the global search key was pressed
        if (background) backgroundLookupUntil = 0;
        if (!background && (window == null || !session.shell().onDesktop())) return false;
        if (url != null) {
            session.showAddress(url);
            if (!shown) openCentered(false); // H / JEI lookups: the page appears over the game, the game keeps the keyboard
            else raise(false);
        } else if (shown) hide();
        else openCentered();
        return true;
    }

    /** Until when (System.nanoTime) the next address opened by a lookup belongs to the desktop window: set by the global search key. */
    private static volatile long backgroundLookupUntil;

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
        Runnable create = () -> {
            made[0] = new DesktopShellWindow(new Host(), Component.translatable("integratedntwiki.desktop.title").getString());
            made[0].setTooltipText(k -> Component.translatable(k).getString()); // the tooltips' language keys, translated by the game
        };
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
        if (window != null) {
            seenShellUnit = sharedShellUnit();
            window.setShellUnit(seenShellUnit);
            window.setResizeGrab(WikiConfig.RESIZE_GRAB.get());
            window.setFindHint(Component.translatable("integratedntwiki.find.hint").getString());
            window.setZoomResetLabel(Component.translatable("integratedntwiki.zoom.reset").getString());
        }
        return window != null;
    }

    // ---- leaving the desktop

    /** Puts the window away; the session and its tabs stay, and so does the window's place. */
    public static void hide() {
        if (!shown) return;
        saveSession();
        shown = false;
        handoff = false;
        menuActions = List.of();
        menuKind = MenuKind.NONE;
        DesktopPump.takePageMenu(); // a request still waiting must not pop up the next time the window opens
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

    /**
     * The controller's wiki lookup shows the page inside Minecraft: a native window can take the OS focus from the game, and the controller is only
     * read (and the game only unpaused) while the game has it. A shell living on the desktop goes back into Minecraft first (the desktop window is put away).
     */
    public static void dockForLookup() {
        if (window != null && BrowserSession.get().shell().onDesktop()) dockNow();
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
        try { if (BrowserSession.get().tabCount() > 0) rememberSession(); } catch (RuntimeException e) { WikiLog.warn("Could not save the last page: {}", e.toString()); }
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
        // The search key: only with a world open and the pointer over the (unfocused) Minecraft window with nothing in front of it
        // (GLFW's hovered attribute), so the letter types normally in every other place, the desktop browser included
        int searchSpec = 0;
        boolean hovered = GLFW.glfwGetWindowAttrib(GLFW.glfwGetCurrentContext(), GLFW.GLFW_HOVERED) == GLFW.GLFW_TRUE;
        if (wanted && hovered && WikiConfig.GLOBAL_SEARCH_HOTKEY.get() && mc.player != null) {
            var search = WikiKeys.OPEN_WIKI;
            if (!search.isUnbound()) searchSpec = HotkeyKeys.spec(keyCode(search), WikiKeys.modifierMask(search));
        }
        GlobalHotkey.setDesired(1, searchSpec);
        if (GlobalHotkey.consumePress(1) && searchSpec != 0) {
            backgroundLookupUntil = System.nanoTime() + 5_000_000_000L; // the page opens in the desktop window, whatever shell the session was in
            com.levviata.integratedntwiki.client.WikiEvents.lookupFromBackground();
        }
        if (!GlobalHotkey.consumePress()) return;
        if (shown) { hide(); return; }
        if (mc.gui.screen() instanceof ChromiumProofScreen s) s.onClose(); // the shell was open inside the background game: it moves to the desktop
        openCentered();
    }

    private static int keyCode(net.minecraft.client.KeyMapping key) {
        return com.mojang.blaze3d.platform.InputConstants.getKey(key.saveString()).getValue();
    }

    /** The last shell size (physical pixels per unit) this window was given or reported; only a change of the shared setting moves it. */
    private static int seenShellUnit;

    /** The one shell size both shells use: setting {@code shellScale} (0 = follow Minecraft's GUI scale), resolved like the Minecraft-drawn shell does. */
    private static int sharedShellUnit() {
        Minecraft mc = Minecraft.getInstance();
        return com.levviata.integratedntwiki.shell.ShellScale.unit(WikiConfig.SHELL_SCALE.get(), mc.getWindow().getGuiScale());
    }

    /** Gives the window the shared size when the setting (or the GUI scale it follows) changed since it was last looked at. */
    private static void followSharedShellUnit(DesktopShellWindow w) {
        w.setResizeGrab(WikiConfig.RESIZE_GRAB.get()); // the config can change while the window is up
        int unit = sharedShellUnit();
        if (unit == seenShellUnit) return;
        seenShellUnit = unit;
        w.setShellUnit(unit);
    }

    /** The Chromium settings from the config into the mcef layer (which does not read the config itself); cheap, and before Chromium starts. */
    private static void pushChromiumSettings() {
        MCEF.setFrameRates(WikiConfig.BROWSER_FPS_MINECRAFT.get(), WikiConfig.BROWSER_FPS_DESKTOP.get());
        MCEF.setSmoothScrolling(WikiConfig.SMOOTH_SCROLLING.get());
        MCEF.setThreadedLoopRequested(WikiConfig.THREADED_CHROMIUM_LOOP.get());
        MCEF.setNativesSource(WikiConfig.NATIVES_SOURCE.get());
    }

    private static void drainInbox() {
        MCEF.drainRenderTasks(); // what Chromium's threads queued for the render thread (title, address, loading state), without waiting for the game's next frame
        Runnable task;
        while ((task = inbox.poll()) != null) {
            try { task.run(); } catch (RuntimeException e) { WikiLog.error("Desktop shell task failed", e); }
        }
    }

    private static final com.levviata.integratedntwiki.shell.PumpBoost boost = new com.levviata.integratedntwiki.shell.PumpBoost();

    /**
     * While the game window is unfocused or minimized Minecraft slows its loop down (a few frames a second), and Chromium only advances
     * when that loop pumps it, so the desktop window turned choppy. This keeps pumping (and answering the window's input) for a few
     * milliseconds each frame instead of letting the frame limiter sleep. Still the render thread, so Chromium's threading is untouched.
     * Config {@code desktopPumpBoostMs}; 0 turns it off.
     */
    private static void boostPump() {
        int ms = WikiConfig.DESKTOP_PUMP_BOOST_MS.get();
        if (ms <= 0) return;
        // Is the game loop really throttled? The focus attribute cannot answer that everywhere (Cleanroom's SDL window reports "not focused"
        // while it is plainly in use, and the 1.7.10 / 1.12.2 shims only know about input their own screens saw), and a wrong "unfocused"
        // made this boost sleep up to the whole budget in every frame: the game dropped to ~10 fps whenever the desktop window was open.
        // So measure it: the time the game spent between two calls, not counting this boost's own sleeping. A loop that comes back within
        // THROTTLED_GAP_NANOS is running fine and needs no help.
        long entered = System.nanoTime();
        if (boostLastExit != 0L && entered - boostLastExit > THROTTLED_GAP_NANOS) boostThrottledUntil = entered + THROTTLE_MEMORY_NANOS;
        try {
            if (entered > boostThrottledUntil) return;
            boostNow(ms);
        } finally {
            boostLastExit = System.nanoTime();
        }
    }

    /** A game loop slower than this between two calls (about 12 frames a second) counts as throttled. */
    private static final long THROTTLED_GAP_NANOS = 80_000_000L;
    /** How long a slow gap keeps the boost on: the loop stays throttled for as long as the window stays unfocused. */
    private static final long THROTTLE_MEMORY_NANOS = 1_500_000_000L;
    private static long boostLastExit, boostThrottledUntil;

    private static void boostNow(int ms) {
        long handle = org.lwjgl.glfw.GLFW.glfwGetCurrentContext();
        if (handle == 0L) return;
        boolean focused = org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(handle, org.lwjgl.glfw.GLFW.GLFW_FOCUSED) != 0;
        boolean minimized = org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(handle, org.lwjgl.glfw.GLFW.GLFW_ICONIFIED) != 0;
        if (!com.levviata.integratedntwiki.shell.PumpBoost.wanted(ms, shown, focused, minimized)) return;
        boost.run(ms, System.nanoTime(), System::nanoTime, () -> {
            drainInbox();
            MCEF.drainRenderTasks(); // what Chromium's callbacks queued for the game's thread (title, address, loading state) ...
            DesktopShellWindow bw = window;
            if (!shown || bw == null || !MCEF.isInitialized()) return false;
            BrowserSession bs = BrowserSession.get();
            syncBrowser(bw, bs); // ... and the window's size and focus, which otherwise wait for the game's next (slow, in the background) frame
            DesktopPump.frame();
            republish(bw, bs);
            return true;
        }, ns -> {
            try {
                Thread.sleep(ns / 1_000_000L, (int) (ns % 1_000_000L));
                return true;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        });
    }

    private static boolean gameWasFocused;

    private static boolean gameFocusedNow() {
        long handle = GLFW.glfwGetCurrentContext();
        return handle != 0L && GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) != 0;
    }

    private static Thread exitWatch;

    /**
     * Closes the desktop window and Chromium when the game's own thread is gone. The loaders' "client stopping" events are not reliable
     * (Fabric 26.2 had none wired, and an open AWT window keeps the JVM alive so a shutdown hook never runs); the game thread that ticks
     * this class ending is the same signal on every loader and Minecraft version.
     */
    private static void watchGameExit() {
        if (exitWatch != null) return;
        Thread game = Thread.currentThread();
        exitWatch = new Thread(() -> {
            while (game.isAlive()) {
                try { Thread.sleep(500L); } catch (InterruptedException e) { return; }
            }
            try {
                WikiLog.info("The game thread ended: closing the desktop browser and Chromium");
                MCEF.shutdown();
            } catch (RuntimeException | Error t) {
                WikiLog.warn("Closing Chromium at game exit failed: {}", t.toString());
            }
        }, "IntegratedNTWiki-ExitWatch");
        exitWatch.setDaemon(true);
        exitWatch.start();
    }

    /** Called from the client tick and every frame. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        watchGameExit();
        GlobalHotkey.setLogger(m -> WikiLog.warn(m));
        pushChromiumSettings();
        GameWindowLayering.update(shown && WikiConfig.DESKTOP_ON_TOP.get()); // above a fullscreen game too (Windows)
        hotkey(mc);
        com.levviata.integratedntwiki.mcef.MCEF.warmTick(); // Chromium starts now (after the prewarm), not at the first key press
        if (com.levviata.integratedntwiki.shell.FrameProbe.ON) {
            com.levviata.integratedntwiki.shell.FrameProbe.tick(System.nanoTime()); // reports idle windows too
            if (shown) com.levviata.integratedntwiki.shell.FrameProbe.queue(inbox.size());
        }
        drainInbox();
        DesktopShellWindow w = window;
        if (w != null) followSharedShellUnit(w); // the size may have changed in the game's shell (Ctrl+scroll, config) or with the GUI scale
        if (!shown || w == null) return;
        if (mc.gui.screen() instanceof ChromiumProofScreen) return; // that screen pumps and draws for itself
        BrowserSession session = BrowserSession.get();
        String message = "";
        if (MCEF.state() == MCEF.State.FAILED) message = Component.translatable("integratedntwiki.chromium.failed").getString();
        else if (MCEF.state() == MCEF.State.DOWNLOADING) {
            MCEFDownloadListener d = MCEFDownloadListener.INSTANCE;
            message = Component.translatable("integratedntwiki.chromium.downloading", String.valueOf(d.getTask()), Math.round(d.getProgress() * 100)).getString();
        } else if (MCEF.initialize()) {
            syncBrowser(w, session);
            DesktopPump.frame();
            boostPump();
            pollPageMenu(session, w);
        }
        String notice = BrowserSession.get().takeNotice(); // the outcome of a marker navigation (restored approximately, page failed ...)
        if (notice != null) say(notice);
        String failure = ExternalBrowser.takeFailure();
        if (failure != null) say(Component.translatable("integratedntwiki.external." + failure + "Failed").getString());
        if (System.currentTimeMillis() < statusUntil) message = status;
        w.setOnTop(WikiConfig.DESKTOP_ON_TOP.get());
        if (gameFocusedNow() && !gameWasFocused) w.reassertOnTop(); // the game was clicked: the browser window must come back above it
        gameWasFocused = gameFocusedNow();
        w.setToggleKey(toggleKeyCode());
        var controls = WikiKeys.OPEN_CONTROL_LIST;
        if (controls.isUnbound()) w.setControlsKey(-1, 0);
        else w.setControlsKey(keyCode(controls), WikiKeys.modifierMask(controls));
        w.publish(snapshot(session, message));
    }

    /** Keeps the browser in step with the window: first tab, size, which browser feeds the window, keyboard focus. Render thread, Chromium running. */
    private static void syncBrowser(DesktopShellWindow w, BrowserSession session) {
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
    }

    /** Pushes the tabs, title, address and loading state to the window now (it ignores a snapshot equal to the last one). */
    private static void republish(DesktopShellWindow w, BrowserSession session) {
        w.publish(snapshot(session, System.currentTimeMillis() < statusUntil ? status : ""));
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
                Component.translatable("integratedntwiki.desktop.dock").getString(), a == null ? Zoom.DEFAULT_PERCENT : Zoom.percent(a.actualZoomLevel()),
                a == null || a.errorText() == null ? null : errorInfo(a),
                a != null && store().isLoaded() && store().countFor(a.url()) > 0);
    }

    private static DesktopShellWindow.ErrorInfo errorInfo(BrowserTab tab) {
        return new DesktopShellWindow.ErrorInfo(tr("error.title"), tr("error.why." + LoadErrors.reason(tab.errorText())),
                tab.errorUrl() == null ? "" : tab.errorUrl(), tab.errorText(), tr("error.retry"));
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("integratedntwiki." + key, args).getString();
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
        @Override public void mouseMove(int px, int py, int mods) { long seen = com.levviata.integratedntwiki.shell.FrameProbe.moveSeen(); run(b -> { b.sendMouseMove(px, py, mods); com.levviata.integratedntwiki.shell.FrameProbe.moveSent(seen); }); }
        @Override public void mouseExit(int px, int py) { run(b -> b.sendMouseExit(px, py)); }
        @Override public void mousePress(int px, int py, int button, int clicks, int mods) { com.levviata.integratedntwiki.shell.FrameProbe.input(); run(b -> b.sendMousePress(px, py, button, clicks, mods)); }
        @Override public void mouseRelease(int px, int py, int button, int clicks, int mods) { run(b -> b.sendMouseRelease(px, py, button, clicks, mods)); }
        @Override public void wheel(int px, int py, double amount, int mods) { com.levviata.integratedntwiki.shell.FrameProbe.input(); run(b -> b.sendMouseWheel(px, py, amount, mods)); }

        @Override public void keyPress(int key, int mods) {
            com.levviata.integratedntwiki.shell.FrameProbe.input();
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

        @Override public void find(String text, boolean forward, boolean next) { run(b -> b.find(text, forward, false, next)); }
        @Override public void stopFind(boolean clear) { run(b -> b.stopFinding(clear)); }
        @Override public void markers() { inbox.add(() -> { store().refresh(); pushMarkers(null, null, true); }); }
        @Override public void markerAdd(boolean atRightClick) { inbox.add(() -> addMarker(atRightClick)); }
        @Override public void markerOpen(String id, boolean newTab) { inbox.add(() -> openMarker(id, newTab)); }
        @Override public void markerDelete(String id) { inbox.add(() -> deleteMarker(id)); }
        @Override public void markerRename(String id, String name) { inbox.add(() -> renameMarker(id, name)); }
        @Override public void tabMenu(int index) { inbox.add(() -> openTabMenu(index)); }
        @Override public void tabList() { inbox.add(DesktopShell::openTabList); }
        @Override public void markerMenu(String id) { inbox.add(() -> openMarkerMenu(id)); }

        @Override public void menuChoose(int item) {
            inbox.add(() -> {
                Runnable action = item >= 0 && item < menuActions.size() ? menuActions.get(item) : null;
                menuActions = List.of();
                menuKind = MenuKind.NONE;
                if (action != null) action.run();
            });
        }

        @Override public void menuClosed() { inbox.add(() -> { menuActions = List.of(); menuKind = MenuKind.NONE; }); }

        @Override public void moveTab(int from, int to) { inbox.add(() -> BrowserSession.get().moveTab(from, to)); }

        @Override public void zoomPercent(int percent) {
            inbox.add(() -> {
                BrowserTab t = BrowserSession.get().active();
                if (t != null) t.setZoomLevel(Zoom.levelForPercent(percent));
            });
        }

        @Override public void controls() { inbox.add(DesktopShell::showControlsNow); }
        @Override public void rebindKey(String id, int key, int mods) {
            inbox.add(() -> {
                ControlSource.rebind(Minecraft.getInstance(), id, key, mods);
                showControlsNow();
            });
        }
        @Override public void capturePad(String rowId) { inbox.add(() -> ControlSource.capturePad(rowId, DesktopShell::showControlsNow)); }
        @Override public void cancelPadCapture() { inbox.add(ControlSource::cancelPadCapture); }
        @Override public void resetRow(String rowId) { inbox.add(() -> { ControlSource.resetRow(Minecraft.getInstance(), rowId); showControlsNow(); }); }
        @Override public void resetKeys() { inbox.add(() -> { ControlSource.resetKeys(Minecraft.getInstance()); showControlsNow(); }); }
        @Override public void resetController() { inbox.add(() -> { ControlSource.resetController(); showControlsNow(); }); }
        @Override public void closeSession() { inbox.add(DesktopShell::closeSessionNow); }
        @Override public void dock() { inbox.add(DesktopShell::dockNow); }
        @Override public void hide() { inbox.add(DesktopShell::hide); }
        @Override public void shellSizeChanged(int unit) {
            inbox.add(() -> {
                WikiConfig.SHELL_SCALE.set(unit); // one size for both shells: the Minecraft-drawn one reads the same setting
                WikiConfig.SHELL_SCALE.save();
                seenShellUnit = sharedShellUnit(); // the window already shows this size; do not push it back
            });
        }
        @Override public void boundsChanged(Box b) { inbox.add(() -> BrowserSession.get().setDesktopBounds(b)); }
    }

    /** Reads the controls from the game now and shows them in the window (the lines are built on the render thread, where the options live). */
    public static void showControlsNow() {
        DesktopShellWindow w = window;
        if (w == null) return;
        w.setControlsTitle(ControlSource.labels().title());
        w.setPressKeyLabel(Component.translatable("integratedntwiki.keys.press").getString());
        w.setPressPadLabel(Component.translatable("integratedntwiki.keys.pressPad").getString());
        w.setResetLabels(Component.translatable("integratedntwiki.keys.resetController").getString(), Component.translatable("integratedntwiki.keys.resetKeys").getString());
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

    // ---- context menus (the game builds the rows, the window draws them, the chosen row's action runs here)

    private static final class MenuBuilder {
        final List<ContextMenu.Item> items = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        void add(String key, String shortcut, boolean enabled, Runnable action) {
            addRaw(tr("menu." + key), shortcut, enabled, action);
        }

        void addRaw(String label, String shortcut, boolean enabled, Runnable action) {
            items.add(new ContextMenu.Item(label, shortcut, enabled));
            actions.add(action);
        }

        void separator() {
            items.add(ContextMenu.Item.separator());
            actions.add(null);
        }
    }

    private static void present(MenuBuilder menu, MenuKind kind) {
        DesktopShellWindow w = window;
        if (w == null || menu.items.isEmpty()) return;
        menuActions = menu.actions;
        menuKind = kind;
        w.showMenu(menu.items);
    }

    private static void openInNewTab(String url) {
        DesktopShellWindow w = window;
        if (w != null && BrowserSession.get().openTab(url, false, w.contentPixelsW(), w.contentPixelsH()) == null) tabLimit();
    }

    private static void tabLimit() {
        say(tr("tabs.limit", String.valueOf(BrowserSession.maxTabs())));
    }

    /** Builds the menu Chromium asked for (about a link, an image, a selection, an editable field or the page): same rows as the Minecraft-drawn shell. */
    private static void pollPageMenu(BrowserSession session, DesktopShellWindow w) {
        DesktopPump.PageMenu r = DesktopPump.takePageMenu();
        BrowserTab tab = session.active();
        if (r == null || tab == null || r.browser() != tab.browser()) return;
        if (menuKind == MenuKind.TAB || menuKind == MenuKind.MARKER) return; // a shell menu is open: a page-menu request must not replace it
        org.cef.browser.CefFrame frame = r.frame() != null ? r.frame() : tab.browser().getFocusedFrame();
        MenuBuilder m = new MenuBuilder();
        boolean hasSelection = !r.selection().isBlank();
        int flags = r.editFlags();
        if (r.linkUrl() != null) {
            String link = r.linkUrl();
            m.add("openLinkTab", "", WikiUrls.isTopLevelAllowed(link), () -> openInNewTab(link));
            m.add("copyLink", "", true, () -> ClipboardBridge.write(link));
        }
        if (r.imageUrl() != null) {
            String image = r.imageUrl();
            m.add("openImageTab", "", WikiUrls.isTopLevelAllowed(image), () -> openInNewTab(image));
            m.add("copyImageUrl", "", true, () -> ClipboardBridge.write(image));
        }
        if (r.editable()) {
            m.add("cut", "Ctrl+X", (flags & org.cef.callback.CefContextMenuParams.EditStateFlags.CM_EDITFLAG_CAN_CUT) != 0, () -> ClipboardBridge.copy(tab.browser(), true));
        }
        if (r.editable() || hasSelection) {
            boolean canCopy = !r.editable() || (flags & org.cef.callback.CefContextMenuParams.EditStateFlags.CM_EDITFLAG_CAN_COPY) != 0;
            String selected = r.selection();
            m.add("copy", "Ctrl+C", canCopy, () -> {
                if (!selected.isBlank()) ClipboardBridge.write(selected); // Chromium told us the selection when the menu opened
                else ClipboardBridge.copy(tab.browser(), false);
            });
        }
        if (r.editable()) {
            m.add("paste", "Ctrl+V", (flags & org.cef.callback.CefContextMenuParams.EditStateFlags.CM_EDITFLAG_CAN_PASTE) != 0, frame::paste);
        }
        boolean plainPage = r.linkUrl() == null && r.imageUrl() == null && !r.editable() && !hasSelection;
        if (plainPage) { // Back, Forward, Reload, Dock (where the Minecraft-drawn shell has full screen and "move to desktop"), Copy address
            m.add("back", "Alt+Left", tab.canGoBack(), () -> tab.browser().goBack());
            m.add("forward", "Shift+Backspace", tab.canGoForward(), () -> tab.browser().goForward());
            m.add("reload", "F5", true, () -> tab.browser().reload());
            m.separator();
            m.addRaw(tr("desktop.dock"), "", true, DesktopShell::dockNow);
            m.add("copyAddress", "", tab.url() != null && !tab.url().isBlank(), () -> ClipboardBridge.write(tab.url()));
            m.separator();
        }
        if (!r.editable()) { // a marker at the block that was right-clicked (the page recorded it; see MarkerScripts.CONTEXT_HOOK)
            m.add("addMarker", "", WikiUrls.isTopLevelAllowed(tab.url()) && tab.errorText() == null, () -> addMarker(true));
        }
        if (r.editable() || r.linkUrl() == null && r.imageUrl() == null) {
            m.add("selectAll", "Ctrl+A", true, () -> frame.executeJavaScript("document.execCommand('selectAll')", frame.getURL(), 0));
        }
        present(m, MenuKind.PAGE);
    }

    /** The list of every open tab (the button a crowded tab strip ends in): choosing a row selects that tab; the active one has a dot. */
    private static void openTabList() {
        BrowserSession s = BrowserSession.get();
        if (window == null || s.tabCount() == 0) return;
        DesktopPump.takePageMenu();
        MenuBuilder m = new MenuBuilder();
        for (int i = 0; i < s.tabCount(); i++) {
            final int index = i;
            String title = s.tab(i).displayTitle();
            if (title == null || title.isBlank()) title = tr("browser.newTab");
            if (title.length() > 44) title = title.substring(0, 43) + "\u2026";
            m.addRaw((i == s.activeIndex() ? "\u2022 " : "   ") + title, "", true, () -> s.select(index));
        }
        present(m, MenuKind.TAB);
    }

    /** The menu of a tab (right-click on it): the shell's own, never Chromium's. Acts on the right-clicked tab. */
    private static void openTabMenu(int index) {
        BrowserSession s = BrowserSession.get();
        DesktopShellWindow w = window;
        if (w == null || index < 0 || index >= s.tabCount()) return;
        BrowserTab target = s.tab(index);
        DesktopPump.takePageMenu(); // a page-menu request still waiting must not pop up over this menu
        int pw = w.contentPixelsW(), ph = w.contentPixelsH();
        boolean limit = s.tabLimitReached();
        String url = target.url();
        boolean hasUrl = url != null && !url.isBlank();
        MenuBuilder m = new MenuBuilder();
        m.add("tabNew", "Ctrl+T", !limit, DesktopShell::newTabNow);
        m.addRaw(tr("desktop.dock"), "", true, DesktopShell::dockNow);
        m.add("reload", "Ctrl+R", true, () -> target.browser().reload());
        m.add("reloadAll", "", true, () -> { for (int i = 0; i < s.tabCount(); i++) s.tab(i).browser().reload(); });
        m.add("copyPageUrl", "", hasUrl, () -> ClipboardBridge.write(target.url()));
        m.separator();
        m.add("duplicateTab", "", !limit && hasUrl && WikiUrls.isTopLevelAllowed(url), () -> { if (s.duplicateTab(target, pw, ph) == null) tabLimit(); });
        m.add(target.pinned() ? "unpinTab" : "pinTab", "", true, () -> s.setPinned(target, !target.pinned()));
        m.separator();
        m.add("closeTab", "Ctrl+W", true, () -> { if (s.closeTab(s.indexOf(target))) closeSessionNow(); });
        m.add("closeOtherTabs", "", s.countOthers(target) > 0, () -> s.closeOtherTabs(target));
        m.add("closeTabsRight", "", s.countToRight(target) > 0, () -> s.closeTabsToRight(target));
        m.add("closeDuplicateTabs", "", s.countDuplicates(target) > 0, () -> s.closeDuplicateTabs(target));
        m.separator();
        m.add("reopenClosedTab", "Ctrl+Shift+T", s.hasClosedTabs(), () -> {
            if (s.reopenClosedTab(pw, ph) == null) {
                if (s.tabLimitReached()) tabLimit(); else say(tr("tabs.noneClosed"));
            }
        });
        present(m, MenuKind.TAB);
    }

    private static void openMarkerMenu(String id) {
        Marker marker = store().find(id);
        if (marker == null) return;
        DesktopPump.takePageMenu();
        MenuBuilder m = new MenuBuilder();
        m.add("markerOpen", "", true, () -> openMarker(id, false));
        m.add("markerOpenTab", "", !BrowserSession.get().tabLimitReached(), () -> openMarker(id, true));
        m.add("markerRename", "", true, () -> pushMarkers(null, id, true));
        m.separator();
        m.add("markerDelete", "", true, () -> deleteMarker(id));
        present(m, MenuKind.MARKER);
    }

    // ---- markers (the store is the config; the window only shows what is pushed to it)

    private static MarkerStore store() {
        return MarkerStorage.get();
    }

    private static String marker(String key, Object... args) {
        return tr("marker." + key, args);
    }

    /** Hands the window the markers to show: those of the page being viewed first, then the rest in the order they were made. */
    private static void pushMarkers(String highlight, String rename, boolean open) {
        DesktopShellWindow w = window;
        if (w == null) return;
        BrowserTab tab = BrowserSession.get().active();
        List<Marker> list = store().ordered(tab == null ? null : tab.url());
        String here = tab == null ? "" : MarkerCodec.canonicalUrl(tab.url());
        List<DesktopShellWindow.MarkerRow> rows = new ArrayList<>();
        for (Marker mk : list) rows.add(new DesktopShellWindow.MarkerRow(mk.id(), mk.name(), mk.url().equals(here)));
        w.showMarkers(new DesktopShellWindow.MarkerPanel(rows, tr("markers.title", list.size()), tr("markers.empty"), highlight, rename, open));
    }

    /** Adds a marker at the top of the view (Ctrl+D, the panel's + button) or at the block that was right-clicked. */
    private static void addMarker(boolean atRightClick) {
        BrowserTab tab = BrowserSession.get().active();
        if (tab == null) return;
        if (tab.errorText() != null || !WikiUrls.isTopLevelAllowed(tab.url())) {
            say(marker("noPosition"));
            return;
        }
        var browser = tab.browser();
        PageQuery.ask(browser, browser.getMainFrame(), MarkerScripts.captureBody(atRightClick),
                answer -> finishAddMarker(tab, answer), () -> say(marker("noPosition")), PageQuery.SLOW_TIMEOUT_MILLIS);
    }

    private static void finishAddMarker(BrowserTab tab, String answer) {
        BrowserSession session = BrowserSession.get();
        if (session.indexOf(tab) < 0) return; // the tab was closed while the page was answering
        java.util.Map<String, String> fields = MarkerCodec.parseFields(answer);
        MarkerStore.AddResult result = store().add(fields.get("u"), MarkerCodec.position(fields), fields.getOrDefault("ti", ""), System.currentTimeMillis());
        boolean here = session.active() == tab; // the panel is for the tab being looked at
        switch (result.status()) {
            case ADDED -> {
                say(result.saved() ? marker("added", result.marker().name()) : marker("saveFailed"));
                if (here) pushMarkers(null, result.marker().id(), true); // like Chrome's "bookmark added": the name can be changed right away
            }
            case DUPLICATE -> {
                say(marker("duplicate", result.marker().name()));
                if (here) pushMarkers(result.marker().id(), null, true);
            }
            case FULL -> say(marker("full", MarkerStore.MAX_MARKERS));
            case UNAVAILABLE -> say(marker("unavailable"));
            case NO_ADDRESS -> say(marker("noPosition"));
        }
    }

    private static void openMarker(String id, boolean inNewTab) {
        Marker mk = store().find(id);
        DesktopShellWindow w = window;
        if (mk == null || w == null) return;
        switch (BrowserSession.get().openMarker(mk, inNewTab, w.contentPixelsW(), w.contentPixelsH())) {
            case BLOCKED -> say(marker("blocked"));
            case TAB_LIMIT -> tabLimit();
            default -> { }
        }
    }

    private static void deleteMarker(String id) {
        Marker mk = store().find(id);
        if (mk == null) return;
        store().delete(id);
        say(store().lastSaveFailed() ? marker("saveFailed") : marker("deleted", mk.name()));
        pushMarkers(null, null, false);
    }

    private static void renameMarker(String id, String name) {
        Marker mk = store().find(id);
        if (mk != null && !name.isBlank() && !name.strip().equals(mk.name())) {
            store().rename(id, name);
            if (store().lastSaveFailed()) say(marker("saveFailed"));
        }
        pushMarkers(null, null, false);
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
            default -> { } // find, markers, pane cycling and the address bar are the window's own (DesktopShellWindow.runAction)
        }
    }
}
