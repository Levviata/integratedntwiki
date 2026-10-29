package com.levviata.integratedntwiki.shell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Frame-timing probe for measuring how smooth the browser really is. Off unless the JVM is started with
 * {@code -Dintegratedntwiki.probe=true} (or the environment variable {@code INTEGRATEDNTWIKI_PROBE=true}); when off, every method
 * returns at once and {@link #begin()} returns 0, so the hooks cost one static-final boolean test.
 * <p>
 * Every 5 seconds it logs one line per measurement (see PROBE.md). Pure: no Minecraft, CEF or AWT types.
 * <ul>
 *   <li><b>paint, tag mc / desktop</b>: how often Chromium delivered a frame ({@code onPaint}), the gap between frames, and how long
 *       the copy into the Minecraft texture / the desktop image took on the render thread.</li>
 *   <li><b>pump</b>: how often {@code MCEF.pump()} runs and how long it takes. Frame callbacks run inside the pump, so the pump time
 *       includes the paint copies.</li>
 *   <li><b>queue</b>: the desktop window's input queue length at the start of each tick.</li>
 *   <li><b>latency</b>: from a wheel turn, key press or mouse press until the next frame was delivered to its target. It stops at the
 *       copy: the Swing repaint or the GPU presentation after it is not included.</li>
 * </ul>
 * Paint and pump calls come from the render thread; {@link #input()} may come from any thread.
 */
public final class FrameProbe {
    public static final String PROPERTY = "integratedntwiki.probe";
    public static final boolean ON = Boolean.getBoolean(PROPERTY) || "true".equalsIgnoreCase(System.getenv("INTEGRATEDNTWIKI_PROBE"));

    private static final long REPORT_NANOS = 5_000_000_000L;
    /** A channel whose last frame is older than this stops being reported as idle. */
    private static final long IDLE_REPORT_NANOS = 120_000_000_000L;
    /** An input with no frame after it for this long is dropped (the page did not repaint, so there is nothing to measure). */
    private static final long STALE_INPUT_NANOS = 2_000_000_000L;

    private static Consumer<String> out = System.out::println;
    private static final Object LOCK = new Object();
    private static final Map<String, Channel> PAINT = new LinkedHashMap<>();
    private static final Series PUMP_GAP = new Series(), PUMP_COST = new Series(), QUEUE = new Series(), LATENCY = new Series();
    private static long lastPump, windowStart;
    private static final AtomicLong inputAt = new AtomicLong();

    private FrameProbe() {}

    /** Where the report lines go (the game's logger); the default is standard output. */
    public static void setOutput(Consumer<String> sink) {
        synchronized (LOCK) { out = sink == null ? System.out::println : sink; }
    }

    /** Start time for a measurement, or 0 when the probe is off. Pass it back to {@link #paint} / {@link #pump}. */
    public static long begin() {
        return ON ? System.nanoTime() : 0L;
    }

    public static void paint(String tag, long start, int width, int height) {
        if (!ON || start == 0L) return;
        paintAt(tag, start, System.nanoTime(), width, height);
    }

    public static void pump(long start) {
        if (!ON || start == 0L) return;
        pumpAt(start, System.nanoTime());
    }

    /** A wheel turn, key press or mouse press happened (any thread). Only the oldest unanswered one is kept. */
    public static void input() {
        if (ON) inputAt(System.nanoTime());
    }

    // ---- cursor latency: pointer move in the window -> move handed to Chromium -> Chromium's cursor change -> cursor shown

    private static volatile long moveAwtAt, moveSentAt, cursorChromiumAt;

    /** The window saw a pointer move (any thread). Returns the time to hand back to {@link #moveSent}; 0 when the probe is off. */
    public static long moveSeen() {
        return ON ? System.nanoTime() : 0L;
    }

    /**
     * That move ({@code seenAt} from {@link #moveSeen}) was handed to Chromium. The two stamps are stored together, so a cursor change is
     * always timed against the move that reached Chromium, not against a newer move the window has seen since (which made "window ->
     * handed to Chromium" come out negative).
     */
    public static void moveSent(long seenAt) {
        if (!ON || seenAt == 0L) return;
        moveSentAt = System.nanoTime();
        moveAwtAt = seenAt;
    }

    /** Chromium reported a cursor change. */
    public static void cursorFromChromium() {
        if (ON) cursorChromiumAt = System.nanoTime();
    }

    /** The window applied the cursor: one line with where the time went (only for changes that follow a pointer move within 5 s). */
    public static void cursorShown(String name) {
        if (!ON) return;
        long now = System.nanoTime(), a = moveAwtAt, s = moveSentAt, c = cursorChromiumAt;
        if (a == 0L || c == 0L || now - a > 5_000_000_000L) return;
        String line = String.format(java.util.Locale.ROOT, "[probe] cursor -> %s: window->handed to Chromium %.0f ms, Chromium->its cursor change %.0f ms, ->shown %.0f ms (total %.0f ms)",
                name, (s - a) / 1e6, (c - s) / 1e6, (now - c) / 1e6, (now - a) / 1e6);
        synchronized (LOCK) { out.accept(line); }
        moveAwtAt = 0L;
    }

    public static void queue(int depth) {
        if (!ON) return;
        synchronized (LOCK) { QUEUE.add(depth); }
    }

    // ---- the same with explicit clocks (what the self-test drives)

    public static void paintAt(String tag, long start, long now, int width, int height) {
        if (!ON) return;
        synchronized (LOCK) {
            if (windowStart == 0L) windowStart = start;
            Channel c = PAINT.computeIfAbsent(tag, k -> new Channel());
            if (c.last != 0L) c.gap.add(now - c.last);
            c.last = now;
            c.cost.add(now - start);
            c.frames++;
            if (c.width != width || c.height != height) {
                if (c.width != 0) c.resizes++;
                c.width = width;
                c.height = height;
            }
            long stamp = inputAt.getAndSet(0L);
            if (stamp != 0L && now - stamp < STALE_INPUT_NANOS) LATENCY.add(now - stamp);
            if (now - windowStart >= REPORT_NANOS) report(now); // the threaded Chromium loop has no pump() calls to report from
        }
    }

    public static void pumpAt(long start, long now) {
        if (!ON) return;
        synchronized (LOCK) {
            if (windowStart == 0L) windowStart = start;
            if (lastPump != 0L) PUMP_GAP.add(start - lastPump);
            lastPump = start;
            PUMP_COST.add(now - start);
            if (now - windowStart >= REPORT_NANOS) report(now);
        }
    }

    /**
     * Called every game tick/frame: writes a report when the 5 s window is over even if no frame or pump arrived. Without it an idle page
     * (no paint callbacks) printed nothing until the next frame, minutes later, as one huge window whose fps was averaged over the idle time.
     */
    public static void tick(long now) {
        if (!ON) return;
        synchronized (LOCK) {
            if (windowStart != 0L && now - windowStart >= REPORT_NANOS) report(now);
        }
    }

    public static void inputAt(long now) {
        if (ON) inputAt.compareAndSet(0L, now);
    }

    // ---- report

    private static void report(long now) {
        double seconds = (now - windowStart) / 1e9;
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Channel> e : PAINT.entrySet()) {
            Channel c = e.getValue();
            if (c.frames == 0) { // a page that stopped painting is a result too (idle pages are meant to), but only shortly after its last frame
                if (c.last != 0L && now - c.last < IDLE_REPORT_NANOS)
                    lines.add(String.format(java.util.Locale.ROOT, "[probe] paint %-7s   0.0 fps  no frame in this window (last one %.1f s ago)", e.getKey(), (now - c.last) / 1e9));
                continue;
            }
            lines.add(String.format(java.util.Locale.ROOT, "[probe] paint %-7s %5.1f fps  gap ms %s  copy ms %s  size %dx%d  resizes %d",
                    e.getKey(), c.frames / seconds, c.gap.summary(), c.cost.summary(), c.width, c.height, c.resizes));
        }
        if (PUMP_COST.n > 0)
            lines.add(String.format(java.util.Locale.ROOT, "[probe] pump         %5.1f /s  gap ms %s  cost ms %s", PUMP_COST.n / seconds, PUMP_GAP.summary(), PUMP_COST.summary()));
        if (QUEUE.n > 0) lines.add("[probe] queue        depth " + QUEUE.summaryRaw());
        if (LATENCY.n > 0) lines.add("[probe] latency      input->frame ms " + LATENCY.summary() + "  n=" + LATENCY.n);
        if (!lines.isEmpty()) {
            out.accept(String.format(java.util.Locale.ROOT, "[probe] ---- %.1f s window ----", seconds));
            for (String l : lines) out.accept(l);
        }
        for (Channel c : PAINT.values()) c.reset();
        PUMP_GAP.clear();
        PUMP_COST.clear();
        QUEUE.clear();
        LATENCY.clear();
        windowStart = now;
    }

    /** Forgets everything (tests). */
    public static void resetForTest() {
        synchronized (LOCK) {
            PAINT.clear();
            PUMP_GAP.clear();
            PUMP_COST.clear();
            QUEUE.clear();
            LATENCY.clear();
            lastPump = 0L;
            windowStart = 0L;
            inputAt.set(0L);
        }
    }

    /** Nearest-rank percentile of the first {@code n} values of an ascending array ({@code p} in 0..1). */
    public static long percentile(long[] sorted, int n, double p) {
        if (n <= 0) return 0L;
        int rank = (int) Math.ceil(p * n);
        return sorted[Math.max(1, Math.min(n, rank)) - 1];
    }

    private static final class Channel {
        final Series gap = new Series(), cost = new Series();
        long last;
        int frames, resizes, width, height;

        void reset() {
            gap.clear();
            cost.clear();
            frames = 0;
            resizes = 0;
            // last and the size are kept: the next window's first gap and resize still count against the previous frame
        }
    }

    /** Samples of one window. Values are nanoseconds (or plain counts for {@link #summaryRaw}). */
    private static final class Series {
        long[] v = new long[512];
        int n;

        void add(long x) {
            if (n == v.length) {
                if (n >= 100_000) return; // a runaway window keeps its first 100k samples
                v = Arrays.copyOf(v, n * 2);
            }
            v[n++] = x;
        }

        void clear() { n = 0; }

        private long[] sorted() {
            long[] s = Arrays.copyOf(v, n);
            Arrays.sort(s);
            return s;
        }

        /** p50 / p95 / p99 / max in milliseconds. */
        String summary() {
            if (n == 0) return "-";
            long[] s = sorted();
            return String.format(java.util.Locale.ROOT, "p50=%.1f p95=%.1f p99=%.1f max=%.1f",
                    percentile(s, n, .50) / 1e6, percentile(s, n, .95) / 1e6, percentile(s, n, .99) / 1e6, s[n - 1] / 1e6);
        }

        /** p50 / p95 / max of plain counts. */
        String summaryRaw() {
            if (n == 0) return "-";
            long[] s = sorted();
            return String.format(java.util.Locale.ROOT, "p50=%d p95=%d max=%d", percentile(s, n, .50), percentile(s, n, .95), s[n - 1]);
        }
    }
}
