import com.levviata.integratedntwiki.shell.*;
import java.util.ArrayList;
import java.util.List;

/** Phase 7: edge detection, dead zones, trigger thresholds, repeat and D-pad arbitration of {@link PadMapper}. Simulated input only. */
public class Phase7PadMapperSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    static final PadSettings S = PadSettings.defaults();

    static PadMapper mapper() { return new PadMapper(S, c -> PadBindings.repeatMs(c, S)); }

    static long count(List<PadMapper.Event> ev, PadMapper.Kind k, PadControl c) {
        return ev.stream().filter(e -> e.kind() == k && e.control() == c).count();
    }

    /** Runs {@code frames} updates 16 ms apart with the same snapshot, collecting events. */
    static List<PadMapper.Event> run(PadMapper m, PadSnapshot s, int frames, long[] clock) {
        List<PadMapper.Event> all = new ArrayList<>();
        for (int i = 0; i < frames; i++) { all.addAll(m.update(s, clock[0])); clock[0] += 16; }
        return all;
    }

    static PadSnapshot down(PadControl... cs) {
        PadSnapshot.Builder b = PadSnapshot.builder();
        for (PadControl c : cs) b.down(c);
        return b.build();
    }

    public static void main(String[] a) {
        buttons(); repeat(); sticks(); triggers(); dpad(); latch(); release(); combos();
        System.out.println("Phase7PadMapperSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void buttons() {
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t); // prime
        List<PadMapper.Event> ev = run(m, down(PadControl.PRIMARY), 30, t);
        check(count(ev, PadMapper.Kind.PRESS, PadControl.PRIMARY) == 1, "held button: exactly one PRESS");
        check(count(ev, PadMapper.Kind.REPEAT, PadControl.PRIMARY) == 0, "Primary never repeats (a held confirm must not click again)");
        ev = run(m, PadSnapshot.NEUTRAL, 3, t);
        check(count(ev, PadMapper.Kind.RELEASE, PadControl.PRIMARY) == 1, "released: exactly one RELEASE");
        ev = run(m, PadSnapshot.NEUTRAL, 5, t);
        check(ev.isEmpty(), "neutral pad is silent");
        // press-release-press is two presses
        ev = new ArrayList<>();
        for (int i = 0; i < 3; i++) { ev.addAll(run(m, down(PadControl.CANCEL), 2, t)); ev.addAll(run(m, PadSnapshot.NEUTRAL, 2, t)); }
        check(count(ev, PadMapper.Kind.PRESS, PadControl.CANCEL) == 3, "three taps are three presses");
    }

    static void repeat() {
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t);
        long start = t[0];
        List<PadMapper.Event> ev = run(m, down(PadControl.DPAD_UP), 80, t); // ~1.28 s
        List<PadMapper.Event> reps = ev.stream().filter(e -> e.kind() == PadMapper.Kind.REPEAT).toList();
        check(!reps.isEmpty(), "D-pad up repeats while held");
        check(reps.get(0).timeMs() - start >= S.repeatDelayMs(), "first repeat only after the repeat delay: " + (reps.get(0).timeMs() - start));
        check(reps.get(0).timeMs() - start < S.repeatDelayMs() + 40, "first repeat not much later than the delay");
        boolean spaced = true;
        for (int i = 1; i < reps.size(); i++) spaced &= reps.get(i).timeMs() - reps.get(i - 1).timeMs() >= S.repeatIntervalMs();
        check(spaced, "repeats are at least one interval apart");
        // a long stall gives one repeat, not a burst
        m = mapper(); t[0] = 0;
        run(m, PadSnapshot.NEUTRAL, 1, t);
        run(m, down(PadControl.DPAD_UP), 1, t);
        t[0] += 5000;
        ev = run(m, down(PadControl.DPAD_UP), 1, t);
        check(count(ev, PadMapper.Kind.REPEAT, PadControl.DPAD_UP) == 1, "after a 5 s stall: a single repeat");
        // triggers repeat at the zoom rate
        m = mapper(); t[0] = 0;
        run(m, PadSnapshot.NEUTRAL, 1, t);
        ev = run(m, PadSnapshot.builder().rightTrigger(1).build(), 80, t);
        List<PadMapper.Event> zr = ev.stream().filter(e -> e.kind() == PadMapper.Kind.REPEAT).toList();
        boolean slow = true;
        for (int i = 1; i < zr.size(); i++) slow &= zr.get(i).timeMs() - zr.get(i - 1).timeMs() >= S.zoomRepeatIntervalMs();
        check(!zr.isEmpty() && slow, "zoom repeats no faster than the zoom interval");
        for (PadControl c : PadControl.values()) {
            int r = PadBindings.repeatMs(c, S);
            boolean expected = c == PadControl.DPAD_UP || c == PadControl.DPAD_DOWN || c == PadControl.LEFT_TRIGGER || c == PadControl.RIGHT_TRIGGER;
            check((r > 0) == expected, c + " repeat period " + r + (expected ? " should be set" : " should be 0"));
        }
    }

    static void sticks() {
        check(PadMapper.deadzone(0.2, 0, 0.2)[0] == 0, "exactly at the dead zone edge is centred");
        check(PadMapper.deadzone(0.2001, 0, 0.2)[0] < 0.001, "just outside the dead zone starts near 0 (continuous)");
        check(Math.abs(PadMapper.deadzone(1, 0, 0.2)[0] - 1) < 1e-9, "full deflection gives 1");
        check(Math.abs(PadMapper.deadzone(0.6, 0, 0.2)[0] - 0.5) < 1e-9, "0.6 with zone 0.2 rescales to 0.5");
        double[] diag = PadMapper.deadzone(0.5, 0.5, 0.2);
        check(Math.abs(diag[0] - diag[1]) < 1e-12, "dead zone keeps the direction");
        double[] over = PadMapper.deadzone(1, 1, 0.2); // corner of a square gate: length 1.41
        check(Math.hypot(over[0], over[1]) <= 1.0000001, "length is capped at 1");
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t);
        check(run(m, PadSnapshot.builder().left(0.19, 0).build(), 5, t).isEmpty(), "0.19 is inside the 0.20 dead zone: no event");
        check(run(m, PadSnapshot.builder().left(0, -0.19).build(), 5, t).isEmpty(), "drift on the other axis is also ignored");
        List<PadMapper.Event> ev = run(m, PadSnapshot.builder().left(0.21, 0).build(), 3, t);
        check(count(ev, PadMapper.Kind.STICK, PadControl.LEFT_STICK) == 3, "0.21 is outside: a STICK event per update");
        ev = run(m, PadSnapshot.NEUTRAL, 3, t);
        check(count(ev, PadMapper.Kind.STICK, PadControl.LEFT_STICK) == 1 && ev.get(0).value() == 0, "back to centre: one zero STICK event");
        // the four directions and a diagonal keep their sign
        double[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0.7, -0.7}};
        for (double[] d : dirs) {
            m = mapper(); t[0] = 0;
            run(m, PadSnapshot.NEUTRAL, 1, t);
            PadMapper.Event e = run(m, PadSnapshot.builder().right(d[0], d[1]).build(), 1, t).get(0);
            check(e.control() == PadControl.RIGHT_STICK && Math.signum(e.x()) == Math.signum(d[0]) && Math.signum(e.y()) == Math.signum(d[1]), "right stick direction " + d[0] + "," + d[1] + " -> " + e.x() + "," + e.y());
        }
        // both sticks at once are independent
        m = mapper(); t[0] = 0;
        run(m, PadSnapshot.NEUTRAL, 1, t);
        ev = run(m, PadSnapshot.builder().left(1, 0).right(0, 1).build(), 1, t);
        check(count(ev, PadMapper.Kind.STICK, PadControl.LEFT_STICK) == 1 && count(ev, PadMapper.Kind.STICK, PadControl.RIGHT_STICK) == 1, "two sticks, two events");
    }

    static void triggers() {
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t);
        check(count(run(m, PadSnapshot.builder().rightTrigger(0.54).build(), 2, t), PadMapper.Kind.PRESS, PadControl.RIGHT_TRIGGER) == 0, "0.54 is below the press threshold");
        List<PadMapper.Event> ev = run(m, PadSnapshot.builder().rightTrigger(0.55).build(), 1, t);
        check(count(ev, PadMapper.Kind.PRESS, PadControl.RIGHT_TRIGGER) == 1 && Math.abs(ev.get(0).value() - 0.55) < 1e-9, "0.55 presses and carries its travel");
        check(run(m, PadSnapshot.builder().rightTrigger(0.40).build(), 2, t).stream().noneMatch(e -> e.kind() == PadMapper.Kind.RELEASE), "0.40 is above the release threshold: still held");
        check(run(m, PadSnapshot.builder().rightTrigger(0.36).build(), 2, t).stream().noneMatch(e -> e.kind() == PadMapper.Kind.RELEASE), "0.36 still held");
        check(count(run(m, PadSnapshot.builder().rightTrigger(0.35).build(), 1, t), PadMapper.Kind.RELEASE, PadControl.RIGHT_TRIGGER) == 1, "0.35 releases");
        check(count(run(m, PadSnapshot.builder().rightTrigger(0.50).build(), 2, t), PadMapper.Kind.PRESS, PadControl.RIGHT_TRIGGER) == 0, "after release it needs 0.55 again");
        // a trigger hovering around one level does not flutter
        m = mapper(); t[0] = 0;
        run(m, PadSnapshot.NEUTRAL, 1, t);
        List<PadMapper.Event> all = new ArrayList<>();
        for (int i = 0; i < 10; i++) all.addAll(run(m, PadSnapshot.builder().leftTrigger(i % 2 == 0 ? 0.58 : 0.50).build(), 1, t));
        check(count(all, PadMapper.Kind.PRESS, PadControl.LEFT_TRIGGER) == 1 && count(all, PadMapper.Kind.RELEASE, PadControl.LEFT_TRIGGER) == 0, "hysteresis: one press, no release while 0.50..0.58");
        check(count(run(m, PadSnapshot.builder().leftTrigger(1).build(), 1, t), PadMapper.Kind.PRESS, PadControl.LEFT_TRIGGER) == 0, "pulling further does not press again");
    }

    static void dpad() {
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t);
        check(run(m, down(PadControl.DPAD_UP, PadControl.DPAD_DOWN), 3, t).isEmpty(), "up + down cancel");
        check(run(m, down(PadControl.DPAD_LEFT, PadControl.DPAD_RIGHT), 3, t).isEmpty(), "left + right cancel");
        run(m, PadSnapshot.NEUTRAL, 2, t);
        List<PadMapper.Event> ev = run(m, down(PadControl.DPAD_UP), 1, t);
        ev.addAll(run(m, down(PadControl.DPAD_UP, PadControl.DPAD_RIGHT), 3, t)); // diagonal: right joins later
        check(count(ev, PadMapper.Kind.PRESS, PadControl.DPAD_UP) == 1 && count(ev, PadMapper.Kind.PRESS, PadControl.DPAD_RIGHT) == 0, "a diagonal fires only the first direction");
        ev = run(m, down(PadControl.DPAD_RIGHT), 1, t);
        check(count(ev, PadMapper.Kind.RELEASE, PadControl.DPAD_UP) == 1 && count(ev, PadMapper.Kind.PRESS, PadControl.DPAD_RIGHT) == 1, "letting go of up promotes right with a fresh press");
        check(ev.get(0).kind() == PadMapper.Kind.RELEASE, "the release comes before the promoted press");
        ev = run(m, PadSnapshot.NEUTRAL, 1, t);
        check(count(ev, PadMapper.Kind.RELEASE, PadControl.DPAD_RIGHT) == 1, "neutral releases the promoted direction");
    }

    static void latch() {
        PadMapper m = mapper(); long[] t = {0};
        List<PadMapper.Event> ev = run(m, down(PadControl.PRIMARY), 10, t);
        check(ev.isEmpty(), "a button already held when input starts is ignored");
        check(m.ignored(down(PadControl.PRIMARY)).containsKey(PadControl.PRIMARY), "...and reported as ignored for the diagnostics");
        run(m, PadSnapshot.NEUTRAL, 1, t);
        check(count(run(m, down(PadControl.PRIMARY), 1, t), PadMapper.Kind.PRESS, PadControl.PRIMARY) == 1, "after letting go it works again");
        // reset mid-hold behaves like a fresh start: no stray release, no press
        ev = new ArrayList<>(run(m, down(PadControl.PRIMARY), 2, t));
        m.reset();
        ev = run(m, down(PadControl.PRIMARY), 5, t);
        check(ev.isEmpty(), "after reset() a held button stays ignored");
        // a trigger held at start is latched too
        m = mapper(); t[0] = 0;
        check(run(m, PadSnapshot.builder().rightTrigger(1).build(), 5, t).isEmpty(), "trigger held at start is ignored");
        check(run(m, PadSnapshot.builder().rightTrigger(0.2).build(), 1, t).isEmpty(), "...and releasing it is silent");
        check(count(run(m, PadSnapshot.builder().rightTrigger(1).build(), 1, t), PadMapper.Kind.PRESS, PadControl.RIGHT_TRIGGER) == 1, "...then it works");
    }

    static void release() {
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t);
        run(m, PadSnapshot.builder().down(PadControl.PRIMARY).down(PadControl.DPAD_LEFT).left(1, 0).build(), 3, t);
        List<PadMapper.Event> ev = m.releaseAll(t[0]);
        check(count(ev, PadMapper.Kind.RELEASE, PadControl.PRIMARY) == 1 && count(ev, PadMapper.Kind.RELEASE, PadControl.DPAD_LEFT) == 1, "releaseAll releases every held button");
        check(count(ev, PadMapper.Kind.STICK, PadControl.LEFT_STICK) == 1 && ev.stream().filter(e -> e.kind() == PadMapper.Kind.STICK).allMatch(e -> e.value() == 0), "...and centres the active stick");
        check(m.held().isEmpty(), "nothing is held afterwards");
    }

    static void combos() {
        PadMapper m = mapper(); long[] t = {0};
        run(m, PadSnapshot.NEUTRAL, 1, t);
        List<PadMapper.Event> ev = run(m, down(PadControl.PRIMARY, PadControl.RIGHT_SHOULDER, PadControl.LEFT_STICK_CLICK), 1, t);
        check(count(ev, PadMapper.Kind.PRESS, PadControl.PRIMARY) == 1 && count(ev, PadMapper.Kind.PRESS, PadControl.RIGHT_SHOULDER) == 1 && count(ev, PadMapper.Kind.PRESS, PadControl.LEFT_STICK_CLICK) == 1, "three buttons at once: three presses");
        ev = run(m, down(PadControl.PRIMARY, PadControl.RIGHT_SHOULDER), 1, t);
        check(count(ev, PadMapper.Kind.RELEASE, PadControl.LEFT_STICK_CLICK) == 1 && ev.size() == 1, "letting go of one leaves the others held");
    }
}
