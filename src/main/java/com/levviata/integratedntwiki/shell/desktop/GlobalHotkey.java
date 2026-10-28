package com.levviata.integratedntwiki.shell.desktop;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A system-wide hotkey (Windows only), so F9 can open the wiki while another program is in front. No dependency: it calls
 * {@code RegisterHotKey} through the JDK's foreign function API ({@code java.lang.foreign}, final since Java 22; the project builds for Java 25).
 * <p>
 * Design, to stay out of the way:
 * <ul>
 *   <li>The key is claimed only while the caller says so ({@link #setDesired}); the game asks for it only while Minecraft is
 *       <i>not</i> the active window and releases it the moment Minecraft is active again, so the in-game binding is untouched
 *       (a registered hotkey would otherwise swallow the key before the game sees it).</li>
 *   <li>One daemon thread owns the registration (a hotkey belongs to the thread that registered it and its messages arrive in
 *       that thread's queue). It blocks in {@code GetMessageW}: no polling, no timers, and it never touches focus.</li>
 *   <li>If another program already owns the key the registration just fails and is logged once; nothing else happens.</li>
 *   <li>A press only sets a flag; the game reads it with {@link #consumePress} on its own thread.</li>
 * </ul>
 * Not available (and a no-op) on other platforms.
 */
public final class GlobalHotkey {
    private static final int ID = 0x4E54, WM_HOTKEY = 0x0312, WM_APP = 0x8000, WM_QUIT = 0x0012, MOD_NOREPEAT = 0x4000;

    /** Two independent hotkeys: slot 0 (F9, open the browser window) and slot 1 (the search key, a wiki lookup from the background). */
    public static final int SLOTS = 2;
    private static final AtomicBoolean[] pressed = {new AtomicBoolean(), new AtomicBoolean()};
    private static Thread thread;
    private static volatile int threadId;
    private static volatile boolean broken;
    private static final int[] desired = new int[SLOTS];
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
        setDesired(0, spec);
    }

    /** The same for hotkey {@code slot} (0 or 1). */
    public static synchronized void setDesired(int slot, int spec) {
        if (!supported() || slot < 0 || slot >= SLOTS) return;
        if (spec == desired[slot]) return;
        if (spec != 0 && thread == null && !start()) return;
        desired[slot] = spec;
        if (thread != null) post(WM_APP, spec, slot);
    }

    /** Whether the hotkey was pressed since the last call. */
    public static boolean consumePress() {
        return consumePress(0);
    }

    public static boolean consumePress(int slot) {
        return slot >= 0 && slot < SLOTS && pressed[slot].getAndSet(false);
    }

    /** Releases the hotkey and ends the thread (game exit). */
    public static synchronized void shutdown() {
        if (thread == null) return;
        post(WM_QUIT, 0, 0);
        thread = null;
        java.util.Arrays.fill(desired, 0);
    }

    private static MethodHandle postThreadMessage;

    private static boolean post(int message, long wParam, long lParam) {
        try {
            return postThreadMessage != null && threadId != 0 && (int) postThreadMessage.invokeExact(threadId, message, wParam, lParam) != 0;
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
            Linker linker = Linker.nativeLinker();
            SymbolLookup user32 = SymbolLookup.libraryLookup("user32", Arena.global());
            SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
            MethodHandle register = linker.downcallHandle(user32.find("RegisterHotKey").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            MethodHandle unregister = linker.downcallHandle(user32.find("UnregisterHotKey").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            MethodHandle getMessage = linker.downcallHandle(user32.find("GetMessageW").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            MethodHandle peekMessage = linker.downcallHandle(user32.find("PeekMessageW").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            MethodHandle currentThread = linker.downcallHandle(kernel32.find("GetCurrentThreadId").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT));
            postThreadMessage = linker.downcallHandle(user32.find("PostThreadMessageW").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG));

            try (Arena arena = Arena.ofConfined()) {
                MemorySegment msg = arena.allocate(48, 8); // MSG on 64-bit Windows: hwnd 0, message 8, wParam 16, lParam 24, time 32, pt 36
                int ignored = (int) peekMessage.invokeExact(msg, MemorySegment.NULL, 0, 0, 0); // creates this thread's message queue
                threadId = (int) currentThread.invokeExact();
                ready.countDown();
                boolean[] registered = new boolean[SLOTS];
                boolean warned = false;
                while ((int) getMessage.invokeExact(msg, MemorySegment.NULL, 0, 0) > 0) {
                    int message = msg.get(ValueLayout.JAVA_INT, 8);
                    if (message == WM_HOTKEY) {
                        int hit = (int) msg.get(ValueLayout.JAVA_LONG, 16) - ID;
                        if (hit >= 0 && hit < SLOTS) pressed[hit].set(true);
                    } else if (message == WM_APP) {
                        int slot = (int) msg.get(ValueLayout.JAVA_LONG, 24);
                        if (slot < 0 || slot >= SLOTS) continue;
                        if (registered[slot]) {
                            int r = (int) unregister.invokeExact(MemorySegment.NULL, ID + slot);
                            registered[slot] = false;
                        }
                        int spec = (int) msg.get(ValueLayout.JAVA_LONG, 16);
                        if (spec != 0) {
                            int vk = spec & 0xFFFF, mods = (spec >>> 16) & 0xFF;
                            registered[slot] = (int) register.invokeExact(MemorySegment.NULL, ID + slot, mods | MOD_NOREPEAT, vk) != 0;
                            if (!registered[slot] && !warned) {
                                warned = true;
                                log.accept("Could not register the global hotkey (another program probably owns that key); it stays an in-game key only.");
                            }
                        }
                    } else if (message == WM_QUIT) {
                        break;
                    }
                }
                for (int i = 0; i < SLOTS; i++) {
                    if (registered[i]) {
                        int r = (int) unregister.invokeExact(MemorySegment.NULL, ID + i);
                    }
                }
            }
        } catch (Throwable t) {
            broken = true;
            log.accept("The global hotkey is not available: " + t);
            ready.countDown();
        }
    }
}
