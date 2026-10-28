import com.levviata.integratedntwiki.shell.PadLauncher;
import com.levviata.integratedntwiki.shell.PadLauncher.Action;
import java.util.ArrayList;
import java.util.List;

/** Phase 7: the launcher chord (Share + Options): short = wiki lookup, hold 1 s = desktop window; Share alone opens nothing. Simulated input. */
public class Phase7PadLauncherSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    /** Feeds {@code ms} of the same state, one update every 16 ms; returns the actions in order. */
    static List<Action> run(PadLauncher l, boolean down, boolean chord, long ms, long[] t, boolean tapAllowed) {
        List<Action> out = new ArrayList<>();
        for (long end = t[0] + ms; t[0] < end; t[0] += 16) {
            Action a = l.update(down, chord, t[0], tapAllowed);
            if (a != null) out.add(a);
        }
        return out;
    }

    public static void main(String[] args) {
        long[] t = {0};
        PadLauncher l = new PadLauncher();
        run(l, false, false, 50, t, true);

        List<Action> a = run(l, true, false, 300, t, true);
        a.addAll(run(l, false, false, 50, t, true));
        check(a.isEmpty(), "launcher button alone, tapped: nothing");
        a = run(l, true, false, 1500, t, true);
        a.addAll(run(l, false, false, 50, t, true));
        check(a.isEmpty(), "launcher button alone, held: nothing");

        a = run(l, true, true, 200, t, true);
        check(a.isEmpty(), "chord still down: nothing yet");
        a = run(l, false, false, 50, t, true);
        check(a.equals(List.of(Action.OPEN_WIKI)), "short chord: lookup on release");

        a = run(l, true, true, 1200, t, true);
        check(a.equals(List.of(Action.OPEN_DESKTOP)), "chord held 1 s: desktop window once, while still held");
        a = run(l, false, false, 50, t, true);
        check(a.isEmpty(), "releasing after the hold adds nothing");

        a = run(l, true, true, 900, t, true);
        a.addAll(run(l, false, false, 50, t, true));
        check(a.equals(List.of(Action.OPEN_WIKI)), "0.9 s is still a short chord");

        a = run(l, true, true, 300, t, false);
        a.addAll(run(l, false, false, 50, t, false));
        check(a.isEmpty(), "inside the browser window a short chord does nothing");
        a = run(l, true, true, 1100, t, false);
        check(a.equals(List.of(Action.OPEN_DESKTOP)), "inside the browser window the hold still opens the desktop window");
        run(l, false, false, 50, t, false);

        PadLauncher fresh = new PadLauncher();
        a = run(fresh, true, true, 2000, t, true);
        a.addAll(run(fresh, false, false, 50, t, true));
        check(a.isEmpty(), "held before listening started: nothing");
        a = run(fresh, true, true, 100, t, true);
        a.addAll(run(fresh, false, false, 50, t, true));
        check(a.equals(List.of(Action.OPEN_WIKI)), "after that release it works normally");

        l.update(true, true, t[0], true);
        l.reset();
        a = run(l, true, true, 1500, t, true);
        a.addAll(run(l, false, false, 50, t, true));
        check(a.isEmpty(), "reset while held (window changed): the press is dropped");

        System.out.println("Phase7PadLauncherSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
