import com.levviata.integratedntwiki.shell.PadLauncher;
import com.levviata.integratedntwiki.shell.PadLauncher.Action;
import java.util.ArrayList;
import java.util.List;

/** Phase 7: the Secondary Menu (PlayStation Create / Share) launcher: tap = browser window, hold 1 s = desktop window. Simulated input. */
public class Phase7PadLauncherSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    /** Feeds {@code ms} of the same button state, one update every 16 ms; returns the actions in order. */
    static List<Action> run(PadLauncher l, boolean down, long ms, long[] t, boolean tapAllowed) {
        List<Action> out = new ArrayList<>();
        for (long end = t[0] + ms; t[0] < end; t[0] += 16) {
            Action a = l.update(down, t[0], tapAllowed);
            if (a != null) out.add(a);
        }
        return out;
    }

    public static void main(String[] args) {
        long[] t = {0};
        PadLauncher l = new PadLauncher();
        run(l, false, 50, t, true); // armed by a released button

        List<Action> a = run(l, true, 200, t, true);
        check(a.isEmpty(), "nothing while a short press is still down");
        a = run(l, false, 50, t, true);
        check(a.equals(List.of(Action.OPEN_BROWSER)), "tap: the browser window opens on release");

        a = run(l, true, 1200, t, true);
        check(a.equals(List.of(Action.OPEN_DESKTOP)), "held 1 s: the desktop window opens once, while still held");
        a = run(l, false, 50, t, true);
        check(a.isEmpty(), "releasing after the hold does not also open the browser window");

        a = run(l, true, 900, t, true);
        a.addAll(run(l, false, 50, t, true));
        check(a.equals(List.of(Action.OPEN_BROWSER)), "0.9 s is still a tap");

        a = run(l, true, 300, t, false);
        a.addAll(run(l, false, 50, t, false));
        check(a.isEmpty(), "inside the browser window a tap does nothing here (the browser binding handles it)");
        a = run(l, true, 1100, t, false);
        check(a.equals(List.of(Action.OPEN_DESKTOP)), "inside the browser window the hold still opens the desktop window");
        run(l, false, 50, t, false);

        // a button already down when listening starts is ignored until released
        PadLauncher fresh = new PadLauncher();
        a = run(fresh, true, 2000, t, true);
        a.addAll(run(fresh, false, 50, t, true));
        check(a.isEmpty(), "held before listening started: neither tap nor hold");
        a = run(fresh, true, 100, t, true);
        a.addAll(run(fresh, false, 50, t, true));
        check(a.equals(List.of(Action.OPEN_BROWSER)), "after that release it works normally");

        l.update(true, t[0], true);
        l.reset();
        a = run(l, true, 1500, t, true);
        a.addAll(run(l, false, 50, t, true));
        check(a.isEmpty(), "reset while held (window changed): the press is dropped");

        System.out.println("Phase7PadLauncherSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
