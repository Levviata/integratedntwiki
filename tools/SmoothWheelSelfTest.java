import com.levviata.integratedntwiki.mcef.SmoothWheel;

/** Run by tools/run-selftests.sh. */
public class SmoothWheelSelfTest {
    static int failures;

    static void check(boolean ok, String what) {
        if (!ok) { failures++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what);
    }

    /** Runs 8 ms steps until idle; returns {sum, steps, maxStep}. */
    static long[] drain(SmoothWheel w) {
        long sum = 0, steps = 0, max = 0;
        for (int i = 0; i < 2000 && !w.idle(); i++) {
            int o = w.step(8_000_000L);
            if (o != 0) { sum += o; steps++; max = Math.max(max, Math.abs(o)); }
        }
        return new long[]{sum, steps, max};
    }

    public static void main(String[] a) {
        SmoothWheel w = new SmoothWheel();
        w.add(96);
        long[] r = drain(w);
        check(r[0] == 96, "one notch delivers exactly 96 px, got " + r[0]);
        check(r[1] >= 10, "one notch is spread over at least 10 steps, got " + r[1]);
        check(r[2] < 96, "no single step is the whole notch, biggest " + r[2]);

        w = new SmoothWheel();
        long total = 0; // 40 notches, one every 5 steps, the way a fast wheel arrives
        for (int n = 0; n < 40; n++) {
            w.add(-96);
            for (int k = 0; k < 5; k++) total += w.step(8_000_000L);
        }
        total += drain(w)[0];
        check(total == -3840, "40 quick notches deliver exactly -3840 px, got " + total);

        w = new SmoothWheel();
        w.add(96);
        w.step(8_000_000L);
        w.add(-96);
        long back = drain(w)[0];
        check(back <= -90 && back >= -96, "turning the wheel back drops the rest of the old notch, got " + back);

        w = new SmoothWheel();
        w.add(1e9);
        long big = drain(w)[0];
        check(big == 3000, "a runaway wheel is capped at 3000 px, got " + big);

        w = new SmoothWheel();
        check(w.step(8_000_000L) == 0 && w.idle(), "idle gives nothing");
        w.add(0);
        check(w.idle(), "adding zero stays idle");

        w = new SmoothWheel();
        w.add(96);
        int first = w.step(8_000_000L);
        SmoothWheel s2 = new SmoothWheel();
        s2.add(96);
        int stalled = s2.step(5_000_000_000L);
        check(first > 0 && first < 30, "first 8 ms step is a fraction of the notch, got " + first);
        check(stalled <= 96, "a long stall does not exceed the notch, got " + stalled);

        w = new SmoothWheel();
        w.add(7.4);
        check(drain(w)[0] == 7, "a fractional request rounds to whole pixels (7.4 -> 7)");

        System.out.println(failures == 0 ? "ALL OK" : failures + " FAILED");
        if (failures != 0) System.exit(1);
    }
}
