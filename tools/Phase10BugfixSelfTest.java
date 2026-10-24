import com.levviata.integratedntwiki.LogPolicy;
import com.levviata.integratedntwiki.shell.desktop.*;
import java.util.Map;

/** Phase 10 bug-fix regression checks (pure logic: snap intent timing, SnapDrag timing, logging policy). */
public class Phase10BugfixSelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    public static void main(String[] a) {
        SnapSettings s = SnapSettings.DEFAULTS;
        Box area = new Box(0, 0, 1920, 1040);

        // settings
        check("defaults: deliberate faster than hesitant", s.intentDelayMillis() < s.idleDelayMillis() && s.intentDelayMillis() > 0);
        check("hesitant never faster than deliberate", new SnapSettings(true, 24, 1.5, true, 0.5, 1000, 700, 6, 300, 100, 500).idleDelayMillis() >= 300);
        check("old 8-arg constructor keeps defaults", new SnapSettings(true, 24, 1.5, true, 0.5, 1000, 700, 6).idleDelayMillis() == SnapSettings.DEFAULT_IDLE_DELAY);

        // 1. a deliberate throw at the left edge: preview after the short delay, long before the hesitant one
        SnapIntent i = new SnapIntent();
        i.update(area, 400, 500, 0, s);
        i.update(area, 200, 500, 40, s);
        check("throw: not instant", i.update(area, 10, 500, 80, s) == SnapZone.NONE && i.pending());
        check("throw: still waiting before the short delay", i.tick(area, 80 + s.intentDelayMillis() - 5, s) == SnapZone.NONE);
        check("throw: active after the short delay", i.tick(area, 80 + s.intentDelayMillis(), s) == SnapZone.LEFT && !i.pending());
        check("short delay is shorter than the long one", s.intentDelayMillis() < s.idleDelayMillis());

        // 2. slow drift into the band and lingering: only the long delay
        i = new SnapIntent();
        long t = 0;
        for (int x = 80; x >= 20; x--) { i.update(area, x, 500, t, s); t += 40; } // 25 px/s
        long entered = t;
        check("drift: nothing at once", i.active() == SnapZone.NONE);
        check("drift: nothing after the short delay", i.tick(area, entered + s.intentDelayMillis() + 100, s) == SnapZone.NONE);
        check("drift: active after the long delay", i.tick(area, entered + s.idleDelayMillis() + 50, s) == SnapZone.LEFT);

        // 3. fast pass through the band and out again never snaps
        i = new SnapIntent();
        i.update(area, 300, 500, 0, s);
        i.update(area, 100, 500, 40, s);
        i.update(area, 20, 500, 60, s);
        i.update(area, 45, 500, 70, s); // beyond activation * exit factor (36)
        check("pass through: cancelled", !i.pending() && i.tick(area, 2000, s) == SnapZone.NONE);

        // 4. pointer pressed right against the border counts as deliberate
        i = new SnapIntent();
        t = 0;
        for (int x = 60; x >= 0; x -= 1) { i.update(area, x, 500, t, s); t += 100; } // 10 px/s, very slow
        i.update(area, 0, 500, t, s);
        check("pressed against the border: short delay", i.tick(area, t + s.intentDelayMillis(), s) == SnapZone.LEFT);

        // 5. an active preview stays (hysteresis) without a new wait; leaving cancels
        check("stays inside the exit distance", i.update(area, 30, 500, t + 1000, s) == SnapZone.LEFT);
        check("no flicker on re-entry", i.update(area, 10, 500, t + 1010, s) == SnapZone.LEFT && !i.pending());
        check("leaves beyond the exit distance", i.update(area, 200, 500, t + 1100, s) == SnapZone.NONE && !i.pending());

        // 6. corner: switching from an active zone uses the short delay, the old preview stays until then
        i = new SnapIntent();
        i.update(area, 400, 500, 0, s); i.update(area, 200, 500, 40, s); i.update(area, 3, 500, 80, s);
        i.tick(area, 80 + s.intentDelayMillis(), s);
        long c = 1000;
        check("corner: LEFT active first", i.active() == SnapZone.LEFT);
        check("corner: old preview kept while TOP waits", i.update(area, 20, 1, c, s) == SnapZone.LEFT && i.pendingZone() == SnapZone.TOP);
        check("corner: TOP after the short delay", i.tick(area, c + s.intentDelayMillis(), s) == SnapZone.TOP);

        // 7. every edge, other monitors, odd work areas
        Box second = new Box(1920, 40, 2560, 1360);
        int[][] pts = {{1922, 700}, {3000, 42}, {4477, 700}, {3000, 1397}};
        SnapZone[] want = {SnapZone.LEFT, SnapZone.TOP, SnapZone.RIGHT, SnapZone.BOTTOM};
        for (int k = 0; k < 4; k++) {
            SnapIntent e = new SnapIntent();
            e.update(second, pts[k][0], pts[k][1], 0, s);
            check("edge " + want[k] + " pending", e.pending() && e.pendingZone() == want[k]);
            check("edge " + want[k] + " active after the long delay", e.tick(second, s.idleDelayMillis(), s) == want[k]);
        }
        check("disabled never snaps", new SnapIntent().update(area, 0, 500, 0, new SnapSettings(false, 24, 1.5, true, 0.5, 1000, 700, 6)) == SnapZone.NONE);
        check("targets unchanged", SnapEngine.target(second, SnapZone.LEFT, s).equals(new Box(1920, 40, 1280, 1360)));

        // 8. SnapDrag with timing: the window never jumps; release before the delay does not snap; after it does
        SnapDrag d = new SnapDrag();
        d.begin(new Box(500, 300, 800, 500), 600, 310, null);
        d.update(400, 310, area, s, 0); d.update(200, 310, area, s, 40);
        SnapDrag.Frame f = d.update(5, 310, area, s, 80);
        check("drag: free window follows the pointer while waiting", f.window().equals(new Box(5 - 100, 300, 800, 500)) && f.preview() == null && d.waiting());
        SnapDrag.Result early = d.end();
        check("drag: release before the delay does not snap", early.zone() == SnapZone.NONE && early.window().equals(new Box(-95, 300, 800, 500)));
        d.begin(new Box(500, 300, 800, 500), 600, 310, null);
        d.update(400, 310, area, s, 0); d.update(200, 310, area, s, 40); d.update(5, 310, area, s, 80);
        f = d.tick(area, s, 80 + s.intentDelayMillis());
        check("drag: preview after the short delay", f.zone() == SnapZone.LEFT && f.preview() != null && !d.waiting());
        check("drag: release commits the snap", d.end().window().equals(SnapEngine.target(area, SnapZone.LEFT, s)));
        d.begin(new Box(500, 300, 800, 500), 600, 310, null);
        d.update(5, 310, area, s, 0);
        check("drag: cancel clears the wait", d.cancel() != null && !d.waiting());
        d.beginAt(new Box(0, 0, 800, 500), 10, 10);
        check("drag: tear-off starts without a pending zone", !d.waiting());

        // 9. logging policy: off by default; each switch turns it on
        Map<String, String> none = Map.of();
        check("log: off by default", !LogPolicy.enabled(none::get, none::get, false));
        check("log: JVM property", LogPolicy.enabled(Map.of(LogPolicy.PROPERTY, "true")::get, none::get, false));
        check("log: environment", LogPolicy.enabled(none::get, Map.of(LogPolicy.ENV, "1")::get, false));
        check("log: config flag", LogPolicy.enabled(none::get, none::get, true));
        check("log: false/0/empty stay off", !LogPolicy.enabled(Map.of(LogPolicy.PROPERTY, "false")::get, Map.of(LogPolicy.ENV, "0")::get, false) && !LogPolicy.enabled("", "  ", false));

        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
