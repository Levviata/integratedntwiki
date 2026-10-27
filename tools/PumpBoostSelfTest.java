import com.levviata.integratedntwiki.shell.PumpBoost;

/** PumpBoost: when it applies, and that it spends its budget in steady steps (fake clock, nothing sleeps for real). */
public class PumpBoostSelfTest {
    static int checks, failures;
    static long now;

    static void is(long got, long expected, String what) {
        checks++;
        if (got != expected) { failures++; System.out.println("FAIL: " + what + ": " + got + ", expected " + expected); }
    }

    static int run(PumpBoost b, int ms, long start, boolean[] stop) {
        now = start;
        return b.run(ms, start, () -> now, () -> !(stop != null && stop[0]), ns -> { now += ns; return true; });
    }

    public static void main(String[] args) {
        // wanted
        is(PumpBoost.wanted(90, true, false, false) ? 1 : 0, 1, "unfocused game, window up");
        is(PumpBoost.wanted(90, true, true, true) ? 1 : 0, 1, "minimized");
        is(PumpBoost.wanted(90, true, true, false) ? 1 : 0, 0, "focused game: the loop is not throttled");
        is(PumpBoost.wanted(90, false, false, false) ? 1 : 0, 0, "no desktop window");
        is(PumpBoost.wanted(0, true, false, false) ? 1 : 0, 0, "option off");

        // a 40 ms budget at 4 ms per step: steps at 0,4,...,36 then the clock passes the end after the 10th sleep
        is(run(new PumpBoost(), 40, 1_000_000_000L, null), 10, "40 ms budget runs 10 steps");
        is(now - 1_000_000_000L, 40_000_000L, "and spends exactly the budget");
        is(run(new PumpBoost(), 90, 5L, null), 23, "90 ms budget runs 23 steps (the last one is shortened)");

        // one boost per budget: a second call right after is skipped, one after the budget runs
        PumpBoost b = new PumpBoost();
        is(run(b, 40, 0L, null) > 0 ? 1 : 0, 1, "first call runs");
        is(run(b, 40, 10_000_000L, null), 0, "10 ms later (the client tick): skipped");
        is(run(b, 40, 41_000_000L, null) > 0 ? 1 : 0, 1, "after the budget: runs again");

        // stopping early, off, and the cap
        boolean[] stop = {true};
        is(run(new PumpBoost(), 90, 0L, stop), 1, "step reporting false ends it after one step");
        is(run(new PumpBoost(), 0, 0L, null), 0, "0 budget does nothing");
        is(run(new PumpBoost(), 100000, 0L, null) <= PumpBoost.MAX_BUDGET_MS / 4 + 2 ? 1 : 0, 1, "budget is capped");
        // interrupted sleep
        PumpBoost c = new PumpBoost();
        now = 0;
        is(c.run(90, 0, () -> now, () -> true, ns -> false), 1, "interrupted sleep ends it");

        System.out.println("PumpBoostSelfTest: " + checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
