package com.levviata.integratedntwiki.shell.desktop;

import com.sun.jna.Library;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A system-wide hotkey (Windows only), so F9 can open the wiki while another program is in front. This is the Minecraft
 * 1.20.1 version of the shared class (same public API, same design): the NeoForge 26.2 one calls {@code RegisterHotKey}
 * through {@code java.lang.foreign}, which does not exist as a stable API on Java 17. Here the same Win32 calls go
 * through JNA, which Minecraft 1.20.1 already ships (no extra dependency).
 * <p>
 * Design, to stay out of the way (unchanged from 26.2):
 * <ul>
 *   <li>The key is claimed only while the caller says so ({@link #setDesired}); the game asks for it only while Minecraft is
 *       <i>not</i> the active window and releases it the moment Minecraft is active again.</li>
 *   <li>One daemon thread owns the registration (a hotkey belongs to the thread that registered it and its messages arrive in
 *       that thread's queue). It blocks in {@code GetMessageW}: no polling, no timers, and it never touches focus.</li>
 *   <li>If another program already owns the key the registration just fails and is logged once; nothing else happens.</li>
 *   <li>A press only sets a flag; the game reads it with {@link #consumePress} on its own thread.</li>
 * </ul>
 * Not available (and a no-op) on other platforms. The {@code MSG} layout used below is the 64-bit Windows one.
 */
public final class GlobalHotkey {
    private static final int ID = 0x4E54, WM_HOTKEY = 0x0312, WM_APP = 0x8000, WM_QUIT = 0x0012, MOD_NOREPEAT = 0x4000;

    /** The few user32 functions used; raw pointers keep the declaration free of JNA platform structures. */
    public interface User32 extends Library {
        int RegisterHotKey(Pointer hWnd, int id, int fsModifiers, int vk);

        int UnregisterHotKey(Pointer hWnd, int id);

        int GetMessageW(Pointer lpMsg, Pointer hWnd, int wMsgFilterMin, int wMsgFilterMax);

        int PeekMessageW(Pointer lpMsg, Pointer hWnd, int wMsgFilterMin, int wMsgFilterMax, int wRemoveMsg);

        int PostThreadMessageW(int idThread, int msg, long wParam, long lParam);
    }

    public interface Kernel32 extends Library {
        int GetCurrentThreadId();
    }

    private static final AtomicBoolean pressed = new AtomicBoolean();
    private static Thread thread;
    private static volatile int threadId;
    private static volatile boolean broken;
    private static volatile User32 user32;
    private static int desired;
    private static java.util.function.Consumer<String> log = s -> { };

    private GlobalHotkey() {}

    /** Where problems are reported (once each). */
    public static void setLogger(java.util.function.Consumer<String> logger) {
        log = logger == null ? s -> { } : logger;
    }

    public static boolean supported() {
        return !broken && System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");
    }

    /** Claim (spec from {@link HotkeyKeys#spec}) or release (0) the hotkey. Idempotent; cheap to call every tick. */
    public static synchronized void setDesired(int spec) {
        if (!supported()) return;
        if (spec == desired) return;
        if (spec != 0 && thread == null && !start()) return;
        desired = spec;
        if (thread != null) post(WM_APP, spec);
    }

    /** Whether the hotkey was pressed since the last call. */
    public static boolean consumePress() {
        return pressed.getAndSet(false);
    }

    /** Releases the hotkey and ends the thread (game exit). */
    public static synchronized void shutdown() {
        if (thread == null) return;
        post(WM_QUIT, 0);
        thread = null;
        desired = 0;
    }

    private static boolean post(int message, long wParam) {
        try {
            User32 api = user32;
            return api != null && threadId != 0 && api.PostThreadMessageW(threadId, message, wParam, 0L) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean start() {
        CountDownLatch ready = new CountDownLatch(1);
        Thread t = new Thread(() -> run(ready), "IntegratedNTWiki-hotkey");
        t.setDaemon(true);
        t.start();
        try {
            if (!ready.await(2, TimeUnit.SECONDS) || threadId == 0 || broken) {
                broken = true;
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        thread = t;
        return true;
    }

    private static void run(CountDownLatch ready) {
        try {
            User32 api = Native.load("user32", User32.class);
            Kernel32 kernel = Native.load("kernel32", Kernel32.class);
            user32 = api;
            Memory msg = new Memory(48); // MSG on 64-bit Windows: hwnd 0, message 8, wParam 16, lParam 24, time 32, pt 36
            api.PeekMessageW(msg, null, 0, 0, 0); // creates this thread's message queue
            threadId = kernel.GetCurrentThreadId();
            ready.countDown();
            boolean registered = false, warned = false;
            while (api.GetMessageW(msg, null, 0, 0) > 0) {
                int message = msg.getInt(8);
                if (message == WM_HOTKEY) {
                    pressed.set(true);
                } else if (message == WM_APP) {
                    if (registered) {
                        api.UnregisterHotKey(null, ID);
                        registered = false;
                    }
                    int spec = (int) msg.getLong(16);
                    if (spec != 0) {
                        int vk = spec & 0xFFFF, mods = (spec >>> 16) & 0xFF;
                        registered = api.RegisterHotKey(null, ID, mods | MOD_NOREPEAT, vk) != 0;
                        if (!registered && !warned) {
                            warned = true;
                            log.accept("Could not register the global hotkey (another program probably owns that key); it stays an in-game key only.");
                        }
                    }
                } else if (message == WM_QUIT) {
                    break;
                }
            }
            if (registered) api.UnregisterHotKey(null, ID);
        } catch (Throwable t) {
            broken = true;
            log.accept("The global hotkey is not available: " + t);
            ready.countDown();
        }
    }
}
