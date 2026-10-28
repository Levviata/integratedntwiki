import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.PadBindings;
import com.levviata.integratedntwiki.shell.PadCapture;
import com.levviata.integratedntwiki.shell.PadControl;
import com.levviata.integratedntwiki.shell.PadLauncher;
import com.levviata.integratedntwiki.shell.PadLayout;
import com.levviata.integratedntwiki.shell.PadSettings;
import com.levviata.integratedntwiki.shell.PadSnapshot;
import java.util.ArrayList;
import java.util.List;

/**
 * Phase 7: the player's controller layout from the Controls menu ({@link PadLayout}: swaps, stick rule, launcher and lookup buttons,
 * saved text), the "press a controller button" capture ({@link PadCapture}), the launcher + lookup chord ({@link PadLauncher}) and the
 * controller rows of the menu. Simulated input only.
 */
public class Phase7PadLayoutSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    static PadSnapshot down(PadControl... cs) {
        PadSnapshot.Builder b = PadSnapshot.builder();
        for (PadControl c : cs) b.down(c);
        return b.build();
    }

    public static void main(String[] a) {
        layout(); saved(); capture(); chord(); menu();
        System.out.println("Phase7PadLayoutSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void layout() {
        PadLayout d = PadLayout.defaults();
        for (PadControl c : PadControl.values())
            check(d.of(c).op() == PadBindings.of(c).op() && d.of(c).operation().equals(PadBindings.of(c).operation()), "defaults = the specified table: " + c);
        check(d.launcher() == PadControl.LEFT_SHOULDER && d.lookup() == PadControl.RIGHT_SHOULDER, "default launcher L1, lookup R1");

        PadLayout l = d.assign("DPAD_LEFT", PadControl.SYSTEM); // Back onto the PS / Xbox / Home button (which had nothing)
        check(l.of(PadControl.SYSTEM).operation().equals("Back") && l.of(PadControl.SYSTEM).control() == PadControl.SYSTEM, "Back moved to System");
        check(l.of(PadControl.DPAD_LEFT).op() == PadBindings.Op.NONE, "D-pad left is free after the move");
        check(l.controlOf(PadControl.DPAD_LEFT) == PadControl.SYSTEM, "the Back slot is on System");

        l = d.assign("DPAD_LEFT", PadControl.DPAD_RIGHT); // onto a control that has something: a swap
        check(l.of(PadControl.DPAD_RIGHT).operation().equals("Back") && l.of(PadControl.DPAD_LEFT).operation().equals("Forward"), "Back and Forward swapped");

        check(d.assign("LEFT_STICK", PadControl.PRIMARY) == d, "the pointer cannot go on a button");
        check(d.assign("PRIMARY", PadControl.LEFT_STICK) == d, "a click cannot go on a stick");
        l = d.assign("LEFT_STICK", PadControl.RIGHT_STICK);
        check(l.of(PadControl.RIGHT_STICK).op() == PadBindings.Op.POINTER && l.of(PadControl.LEFT_STICK).op() == PadBindings.Op.SCROLL, "pointer and scroll swap sticks");
        l = d.assign("PRIMARY", PadControl.RIGHT_TRIGGER);
        check(l.of(PadControl.RIGHT_TRIGGER).op() == PadBindings.Op.MOUSE && l.of(PadControl.PRIMARY).operation().equals("Zoom in"), "a click can go on a trigger (swap with zoom in)");

        // repeat follows the operation, not the control
        PadSettings s = PadSettings.defaults();
        l = d.assign("LEFT_TRIGGER", PadControl.DPAD_UP); // zoom out <-> scroll up
        check(l.repeatMs(PadControl.DPAD_UP, s) == s.zoomRepeatIntervalMs(), "zoom out on the D-pad repeats at the zoom rate");
        check(l.repeatMs(PadControl.LEFT_TRIGGER, s) == s.repeatIntervalMs(), "scroll up on the trigger repeats at the scroll rate");

        // launcher and lookup
        l = d.assign(PadLayout.LAUNCHER, PadControl.SYSTEM);
        check(l.launcher() == PadControl.SYSTEM && l.lookup() == PadControl.RIGHT_SHOULDER, "launcher moved");
        l = d.assign(PadLayout.LAUNCHER, PadControl.RIGHT_SHOULDER);
        check(l.launcher() == PadControl.RIGHT_SHOULDER && l.lookup() == PadControl.LEFT_SHOULDER, "launcher onto the lookup button: they swap");
        check(d.assign(PadLayout.LOOKUP, PadControl.LEFT_STICK) == d, "the lookup button cannot be a stick");
        check(!d.accepts("nonsense", PadControl.PRIMARY) && d.assign("nonsense", PadControl.PRIMARY) == d, "unknown slot: nothing changes");

        // reset
        l = d.assign("DPAD_LEFT", PadControl.SYSTEM).assign(PadLayout.LAUNCHER, PadControl.SYSTEM);
        check(l.reset("DPAD_LEFT").of(PadControl.DPAD_LEFT).operation().equals("Back"), "reset puts Back on D-pad left again");
        check(l.reset(PadLayout.LAUNCHER).launcher() == PadControl.LEFT_SHOULDER, "reset puts the launcher back");
        check(l.reset("DPAD_LEFT").reset(PadLayout.LAUNCHER).equals(d), "resetting everything gives the defaults");

        // pressed
        check(PadLayout.pressed(down(PadControl.PRIMARY), PadControl.PRIMARY), "button down = pressed");
        check(PadLayout.pressed(PadSnapshot.builder().rightTrigger(0.6).build(), PadControl.RIGHT_TRIGGER), "trigger past half = pressed");
        check(!PadLayout.pressed(PadSnapshot.builder().rightTrigger(0.3).build(), PadControl.RIGHT_TRIGGER), "trigger at 0.3 = not pressed");
        check(PadLayout.pressed(PadSnapshot.builder().left(0.7, 0).build(), PadControl.LEFT_STICK), "stick past 0.6 = pressed");

        // the active layout drives the dispatcher's lookups
        PadBindings.setLayout(d.assign("DPAD_LEFT", PadControl.SYSTEM));
        check(PadBindings.current(PadControl.SYSTEM).operation().equals("Back"), "current() follows the active layout");
        check(PadBindings.of(PadControl.SYSTEM).op() == PadBindings.Op.NONE, "of() stays the specified default");
        check(PadBindings.currentRepeatMs(PadControl.DPAD_UP, s) == s.repeatIntervalMs(), "repeat through the active layout");
        PadBindings.setLayout(null);
        check(PadBindings.current(PadControl.SYSTEM).op() == PadBindings.Op.NONE, "no layout set: defaults");
    }

    static void saved() {
        PadLayout d = PadLayout.defaults();
        check(d.serialize().isEmpty(), "the defaults save as nothing");
        PadLayout l = d.assign("DPAD_LEFT", PadControl.SYSTEM).assign("LEFT_STICK", PadControl.RIGHT_STICK).assign(PadLayout.LOOKUP, PadControl.RIGHT_SHOULDER);
        String text = l.serialize();
        check(PadLayout.parse(text).equals(l), "saved text reads back as the same layout: " + text);
        check(PadLayout.parse(null).equals(d) && PadLayout.parse("  ").equals(d), "empty text: defaults");
        check(PadLayout.parse("garbage;=;DPAD_LEFT=NOPE;LEFT_STICK=PRIMARY;launcher=LEFT_STICK").equals(d), "bad entries are skipped");
        check(PadLayout.parse("dpad_left=system").equals(d.assign("DPAD_LEFT", PadControl.SYSTEM)), "case does not matter");
    }

    static void capture() {
        List<PadControl> got = new ArrayList<>();
        check(!PadCapture.offer(down(PadControl.PRIMARY)), "no capture: offer says so");
        PadCapture.begin("DPAD_LEFT", c -> c.kind() != PadControl.Kind.STICK, got::add);
        check(PadCapture.active() && "DPAD_LEFT".equals(PadCapture.slot()), "capture running");
        check(PadCapture.offer(down(PadControl.PRIMARY)), "first reading: A (the click on the row) is down");
        PadCapture.offer(down(PadControl.PRIMARY));
        check(got.isEmpty(), "A still held from the click does not count");
        PadCapture.offer(PadSnapshot.builder().left(0.9, 0).build());
        check(got.isEmpty(), "a stick is not accepted for a button slot");
        PadCapture.offer(PadSnapshot.NEUTRAL);
        PadCapture.offer(null); // a frame with no controller
        PadCapture.offer(down(PadControl.SYSTEM));
        check(got.equals(List.of(PadControl.SYSTEM)), "the next new press is delivered: " + got);
        check(!PadCapture.active(), "the capture ended");
        PadCapture.offer(down(PadControl.CANCEL));
        check(got.size() == 1, "delivered once");

        PadCapture.begin("x", c -> true, got::add);
        PadCapture.offer(PadSnapshot.NEUTRAL);
        PadCapture.cancel();
        PadCapture.offer(down(PadControl.CANCEL));
        check(got.size() == 1 && !PadCapture.active(), "a cancelled capture delivers nothing");

        PadCapture.begin("x", c -> true, got::add);
        PadCapture.offer(PadSnapshot.NEUTRAL);
        PadCapture.offer(PadSnapshot.builder().leftTrigger(0.8).build());
        check(got.get(got.size() - 1) == PadControl.LEFT_TRIGGER, "a trigger can be captured");
    }

    static void chord() {
        long[] t = {0};
        PadLauncher l = new PadLauncher();
        l.update(false, false, t[0], true);
        List<PadLauncher.Action> out = new ArrayList<>();
        // Share alone, even long: nothing
        for (int i = 0; i < 100; i++) add(out, l.update(true, false, t[0] += 16, true));
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, true));
        check(out.isEmpty(), "Share alone opens nothing, tap or hold: " + out);
        // Share down, then Options, released early: one lookup on release
        for (int i = 0; i < 10; i++) add(out, l.update(true, false, t[0] += 16, true));
        for (int i = 0; i < 20; i++) add(out, l.update(true, true, t[0] += 16, true));
        check(out.isEmpty(), "nothing before the chord is released");
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, true));
        check(out.equals(List.of(PadLauncher.Action.OPEN_WIKI)), "Share then Options, short: one lookup: " + out);
        // Options first, then Share
        out.clear();
        for (int i = 0; i < 5; i++) add(out, l.update(false, true, t[0] += 16, true));
        for (int i = 0; i < 5; i++) add(out, l.update(true, true, t[0] += 16, true));
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, true));
        check(out.equals(List.of(PadLauncher.Action.OPEN_WIKI)), "Options then Share: lookup: " + out);
        // held 1 s: the desktop window, once, no lookup after
        out.clear();
        for (int i = 0; i < 80; i++) add(out, l.update(true, true, t[0] += 16, true));
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, true));
        check(out.equals(List.of(PadLauncher.Action.OPEN_DESKTOP)), "chord held 1 s: desktop window only: " + out);
        // inside the browser window: the hold works, the short chord does nothing
        out.clear();
        for (int i = 0; i < 20; i++) add(out, l.update(true, true, t[0] += 16, false));
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, false));
        check(out.isEmpty(), "short chord inside the browser window: nothing: " + out);
        for (int i = 0; i < 80; i++) add(out, l.update(true, true, t[0] += 16, false));
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, false));
        check(out.equals(List.of(PadLauncher.Action.OPEN_DESKTOP)), "held chord inside the browser window: desktop window: " + out);
        // after a chord, the button still held starts nothing until both are released
        out.clear();
        for (int i = 0; i < 5; i++) add(out, l.update(true, true, t[0] += 16, true));
        for (int i = 0; i < 100; i++) add(out, l.update(true, false, t[0] += 16, true));
        for (int i = 0; i < 5; i++) add(out, l.update(true, true, t[0] += 16, true));
        for (int i = 0; i < 5; i++) add(out, l.update(false, false, t[0] += 16, true));
        check(out.equals(List.of(PadLauncher.Action.OPEN_WIKI)), "a leftover button does not start a second chord: " + out);
    }

    static void add(List<PadLauncher.Action> out, PadLauncher.Action a) { if (a != null) out.add(a); }

    static void menu() {
        PadBindings.setLayout(PadLayout.defaults().assign("DPAD_LEFT", PadControl.SYSTEM));
        List<ControlList.Line> lines = ControlList.controller("Controller");
        ControlList.Line back = lines.stream().filter(x -> x.left().equals("Back")).findFirst().orElseThrow();
        check(back.padRow() && back.padSlot().equals("DPAD_LEFT") && back.note().contains("(moved)"), "the Back row names its slot and says it moved: " + back);
        check(back.right().contains("PS"), "the Back row shows the System button's labels: " + back.right());
        check(lines.stream().anyMatch(x -> x.padRow() && x.padSlot().equals(PadLayout.LAUNCHER)), "launcher row");
        ControlList.Line lookup = lines.stream().filter(x -> x.padRow() && PadLayout.LOOKUP.equals(x.padSlot())).findFirst().orElseThrow();
        check(lookup.right().contains(" + "), "the lookup row shows both buttons: " + lookup.right());
        check(lines.stream().filter(x -> x.left().equals("D-Pad Left")).allMatch(x -> !x.rebindable()), "a free control's row is not rebindable");
        PadBindings.setLayout(null);
    }
}
