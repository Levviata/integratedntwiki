import com.levviata.integratedntwiki.shell.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Phase 7: the pipeline around the mapper: focus gating, mouse button pairing, pointer and scroll directions, the fast modifier,
 * duplicate prevention, controller identification, the raw gamepad layout, and the keyboard diagnostics layout. Simulated input only:
 * it says nothing about how a physical controller reaches the gamepad API.
 */
public class Phase7PadDispatchSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    static final class Recorder implements PadTarget {
        final List<PadRequest> requests = new ArrayList<>();
        boolean ready = true;
        public boolean ready() { return ready; }
        public Outcome accept(PadRequest r) { requests.add(r); return Outcome.accepted(r.label()); }
        public String context() { return "test"; }
        long count(PadRequest.Type t) { return requests.stream().filter(r -> r.type() == t).count(); }
        PadRequest last() { return requests.get(requests.size() - 1); }
    }

    static final class Rig {
        final Recorder target = new Recorder();
        final PadLog log = new PadLog(256);
        final SimulatedPad pad;
        final PadService service;
        long now = 1000;

        Rig(PadProfile p) {
            pad = new SimulatedPad(p);
            service = new PadService(PadSettings.defaults(), target, log, p);
            step();
        }

        void step() { service.frame(pad.snapshot(), now); now += 16; }
        void steps(int n) { for (int i = 0; i < n; i++) step(); }
    }

    public static void main(String[] a) {
        gating(); mouse(); pointer(); scroll(); duplicates(); samePerPlatform(); identity(); raw(); diagnostics(); simulated(); log(); controlsPanel(); sdl();
        System.out.println("Phase7PadDispatchSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void gating() {
        Rig r = new Rig(PadProfile.XBOX);
        r.target.ready = false;
        r.pad.press(PadControl.PRIMARY);
        r.steps(3);
        check(r.target.requests.isEmpty(), "no browser window: nothing is sent");
        // coming back with the button still down must not click
        r.target.ready = true;
        r.steps(3);
        check(r.target.requests.isEmpty(), "window active again with A still held: no click");
        r.pad.release(PadControl.PRIMARY); r.steps(2);
        r.pad.press(PadControl.PRIMARY); r.steps(1);
        check(r.target.count(PadRequest.Type.MOUSE) == 1, "after letting go, A clicks again");
        // losing the window while a mouse button is down lets it go exactly once
        r.target.ready = false; r.steps(2);
        long ups = r.target.requests.stream().filter(q -> q.type() == PadRequest.Type.MOUSE && !q.down()).count();
        check(ups == 1, "the held mouse button is released when the window is lost: " + ups);
        r.pad.release(PadControl.PRIMARY); r.steps(3);
        ups = r.target.requests.stream().filter(q -> q.type() == PadRequest.Type.MOUSE && !q.down()).count();
        check(ups == 1, "no second mouse-up afterwards");
    }

    static void mouse() {
        Rig r = new Rig(PadProfile.PLAYSTATION);
        r.pad.press("× Cross"); r.steps(5);
        check(r.target.requests.size() == 1 && r.target.last().type() == PadRequest.Type.MOUSE && r.target.last().down() && r.target.last().button() == 0, "Cross held: one left-button down");
        r.pad.release("× Cross"); r.steps(1);
        check(r.target.requests.size() == 2 && !r.target.last().down() && r.target.last().button() == 0, "Cross released: left-button up");
        r.pad.press("□ Square"); r.steps(1);
        check(r.target.last().button() == 1, "Square is the right button");
        r.pad.release("□ Square"); r.pad.press("△ Triangle"); r.steps(1);
        check(r.target.last().button() == 2 || r.target.requests.get(r.target.requests.size() - 1).button() == 2, "Triangle is the middle button");
    }

    static void pointer() {
        double[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (double[] d : dirs) {
            Rig r = new Rig(PadProfile.SWITCH2);
            r.pad.left(d[0], d[1]); r.steps(3);
            PadRequest q = r.target.last();
            check(q.type() == PadRequest.Type.POINTER && Math.signum(q.x()) == d[0] && Math.signum(q.y()) == d[1], "pointer " + d[0] + "," + d[1] + " -> " + q.x() + "," + q.y());
        }
        Rig slow = new Rig(PadProfile.XBOX), fast = new Rig(PadProfile.XBOX);
        slow.pad.left(1, 0); slow.steps(3);
        fast.pad.press(PadControl.LEFT_STICK_CLICK); fast.steps(1); fast.pad.left(1, 0); fast.steps(3);
        double ratio = fast.target.last().x() / slow.target.last().x();
        check(Math.abs(ratio - PadSettings.defaults().pointerFastFactor()) < 1e-9, "holding L3 / LS Click moves the pointer x" + ratio);
        fast.pad.release(PadControl.LEFT_STICK_CLICK); fast.steps(2);
        check(!fast.service.dispatcher().fast() && Math.abs(fast.target.last().x() / slow.target.last().x() - 1) < 1e-9, "releasing it returns to normal speed");
        Rig dz = new Rig(PadProfile.XBOX);
        dz.pad.left(0.12, 0.12); dz.steps(10);
        check(dz.target.requests.isEmpty(), "stick drift inside the dead zone moves nothing");
        // a long stall must not throw the pointer across the screen: one frame after 5 s moves at most 0.1 s worth
        Rig st = new Rig(PadProfile.XBOX);
        st.pad.left(1, 0); st.steps(1);
        st.now += 5000; st.step();
        check(Math.abs(st.target.last().x()) <= PadSettings.defaults().pointerSpeed() * 0.1 + 1e-9, "after a 5 s stall the pointer moves at most 0.1 s of travel: " + st.target.last().x());
    }

    static void scroll() {
        Rig up = new Rig(PadProfile.XBOX);
        up.pad.right(0, -1); up.steps(40);
        check(up.target.count(PadRequest.Type.WHEEL) > 0 && up.target.requests.stream().filter(q -> q.type() == PadRequest.Type.WHEEL).allMatch(q -> q.y() > 0), "stick up scrolls up (wheel positive)");
        Rig down = new Rig(PadProfile.XBOX);
        down.pad.right(0, 1); down.steps(40);
        check(down.target.requests.stream().filter(q -> q.type() == PadRequest.Type.WHEEL).allMatch(q -> q.y() < 0) && down.target.count(PadRequest.Type.WHEEL) > 0, "stick down scrolls down");
        Rig half = new Rig(PadProfile.XBOX), full = new Rig(PadProfile.XBOX);
        half.pad.right(0, 0.6); full.pad.right(0, 1);
        half.steps(100); full.steps(100);
        double h = half.target.requests.stream().mapToDouble(q -> Math.abs(q.y())).sum(), f = full.target.requests.stream().mapToDouble(q -> Math.abs(q.y())).sum();
        check(h < f && h > 0, "a gentler push scrolls slower: " + h + " < " + f);
        Rig dpad = new Rig(PadProfile.PLAYSTATION);
        dpad.pad.press(PadControl.DPAD_DOWN); dpad.steps(1);
        check(dpad.target.last().type() == PadRequest.Type.WHEEL && dpad.target.last().y() < 0, "D-pad down is a scroll step down");
        // a tap is one step; held past the repeat delay it scrolls smoothly (small, frequent wheel turns), not in repeated 3-notch jumps
        Rig tap = new Rig(PadProfile.XBOX);
        tap.pad.press(PadControl.DPAD_DOWN); tap.steps(4); tap.pad.release(PadControl.DPAD_DOWN); tap.steps(40);
        check(tap.target.count(PadRequest.Type.WHEEL) == 1 && tap.target.last().y() == -3, "a D-pad tap is exactly one 3-notch step");
        Rig held = new Rig(PadProfile.XBOX);
        held.pad.press(PadControl.DPAD_UP); held.steps(10);
        int atDelay = held.target.requests.size();
        held.steps(125); // ~2 s at 16 ms a frame
        long smooth = held.target.requests.stream().skip(atDelay).filter(q -> q.type() == PadRequest.Type.WHEEL).count();
        double notches = held.target.requests.stream().skip(1).mapToDouble(PadRequest::y).sum();
        check(smooth > 20, "held D-pad scrolls on many frames, not in a few jumps: " + smooth);
        check(held.target.requests.stream().skip(1).allMatch(q -> q.y() > 0 && q.y() <= 2), "...in small steps (at most 2 notches a frame)");
        check(notches > 14 * 1.0 && notches < 14 * 2.2 + 3, "...at about the right-stick full-tilt rate (14/s): " + notches + " notches");
        int before = held.target.requests.size();
        held.pad.release(PadControl.DPAD_UP); held.steps(30);
        check(held.target.requests.size() == before, "releasing the D-pad stops the scroll at once");
        Rig again = new Rig(PadProfile.PLAYSTATION);
        again.pad.press(PadControl.DPAD_DOWN); again.steps(60);
        again.pad.release(PadControl.DPAD_DOWN); again.steps(5);
        int n1 = again.target.requests.size();
        again.pad.press(PadControl.DPAD_DOWN); again.steps(3);
        check(again.target.requests.size() == n1 + 1, "pressing again after a long hold is a fresh single step");
    }

    static void duplicates() {
        Rig r = new Rig(PadProfile.PLAYSTATION);
        r.pad.press("Create"); r.steps(3);
        check(r.log.entries().stream().filter(e -> e.kind() == PadMapper.Kind.PRESS).count() == 1, "PS5 Create is one physical button: one event, not Secondary Menu and Capture");
        check(r.log.last().control() == PadControl.SECONDARY_MENU, "...resolved to Secondary Menu: " + r.log.last().control());
        Rig d = new Rig(PadProfile.XBOX);
        d.pad.press(PadControl.DPAD_UP); d.pad.press(PadControl.DPAD_RIGHT); d.steps(3);
        check(d.log.entries().stream().filter(e -> e.kind() == PadMapper.Kind.PRESS).count() == 1, "D-pad diagonal: one action");
        Rig k = new Rig(PadProfile.XBOX);
        k.pad.press(PadControl.RIGHT_SHOULDER); k.steps(20);
        check(k.target.requests.size() == 1, "a held shoulder sends its tab switch once");
    }

    static void samePerPlatform() {
        // the printed labels differ, the logical action is the same: Cross = A = B(Switch) -> left click, Circle = B = A(Switch) -> Escape
        String[][] primary = {{"PLAYSTATION", "× Cross"}, {"XBOX", "A"}, {"SWITCH2", "B"}};
        String[][] cancel = {{"PLAYSTATION", "○ Circle"}, {"XBOX", "B"}, {"SWITCH2", "A"}};
        for (String[] p : primary) {
            Rig r = new Rig(PadProfile.valueOf(p[0])); r.pad.press(p[1]); r.steps(1);
            check(r.target.last().type() == PadRequest.Type.MOUSE && r.target.last().button() == 0, p[0] + " '" + p[1] + "' is the primary action (left click)");
        }
        for (String[] p : cancel) {
            Rig r = new Rig(PadProfile.valueOf(p[0])); r.pad.press(p[1]); r.steps(1);
            check(r.target.last().type() == PadRequest.Type.KEY && r.target.last().key() == 256, p[0] + " '" + p[1] + "' is the cancel action (Escape)");
        }
        // unmapped inputs reach nothing
        Rig x = new Rig(PadProfile.XBOX);
        x.pad.press("Share"); x.pad.press("Xbox button"); x.steps(3);
        check(x.target.requests.isEmpty(), "Share / Xbox button have no browser operation");
        check(x.log.entries().size() == 2 && x.log.entries().stream().allMatch(e -> e.status() == PadTarget.Outcome.Status.IGNORED), "...and are logged as ignored");
        Rig s = new Rig(PadProfile.SWITCH2);
        for (String lbl : new String[]{"Capture", "C", "SL / SR"}) { s.pad.press(lbl); }
        s.steps(2);
        check(s.target.requests.isEmpty() && s.log.entries().size() == 3, "Switch 2 Capture, C and SL / SR: logged, nothing sent");
    }

    static void identity() {
        check(PadIdentity.identify("Xbox Controller", "030000005e040000130b000000000000").profile() == PadProfile.XBOX, "Microsoft vendor id -> Xbox");
        check(PadIdentity.identify(null, "78696e70757401000000000000000000").basis() == PadIdentity.Basis.XINPUT_DRIVER, "XInput GUID");
        PadIdentity.Result ds = PadIdentity.identify("PS5 Controller", "030000004c050000e60c000000000000");
        check(ds.profile() == PadProfile.PLAYSTATION && ds.exactModel() && ds.model().equals("DualSense") && ds.vendorId() == 0x054C && ds.productId() == 0x0CE6, "DualSense by product id: " + ds.describe());
        PadIdentity.Result sw = PadIdentity.identify("Nintendo Switch 2 Pro Controller", "030000007e0500006920000000000000");
        check(sw.profile() == PadProfile.SWITCH2 && sw.exactModel(), "Switch 2 Pro by product id: " + sw.describe());
        PadIdentity.Result sony = PadIdentity.identify("Wireless Controller", "030000004c0500000000000000000000");
        check(sony.profile() == PadProfile.PLAYSTATION && !sony.exactModel() && sony.basis() == PadIdentity.Basis.VENDOR_ID, "unknown Sony product: vendor only, model not claimed");
        PadIdentity.Result byName = PadIdentity.identify("DualSense Wireless Controller", "00000000000000000000000000000000");
        check(byName.profile() == PadProfile.PLAYSTATION && byName.basis() == PadIdentity.Basis.NAME && !byName.exactModel(), "name only is a guess and says so");
        PadIdentity.Result other = PadIdentity.identify("Generic USB Joystick", "03000000aa000000bb00000000000000");
        check(other.profile() == PadProfile.GENERIC && other.basis() == PadIdentity.Basis.NONE, "unknown maker -> generic");
        check(PadIdentity.identify(null, null).profile() == PadProfile.GENERIC, "nothing known -> generic");
        check(!PadIdentity.identify("8BitDo Pro", "03000000c82d00000631000000000000").describe().isBlank(), "describe() always says something");
    }

    static void raw() {
        byte[] b = new byte[15];
        float[] ax = {0, 0, 0, 0, -1, -1};
        check(PadRawGamepad.snapshot(PadProfile.PLAYSTATION, b, ax, null, false).equals(PadSnapshot.NEUTRAL) || !anyDown(PadRawGamepad.snapshot(PadProfile.PLAYSTATION, b, ax, null, false)), "released pad is neutral (triggers rest at -1)");
        b[PadRawGamepad.BTN_A] = 1;
        check(PadRawGamepad.snapshot(PadProfile.PLAYSTATION, b, ax, null, false).down(PadControl.PRIMARY), "layout slot A (bottom) is Primary on PlayStation");
        check(PadRawGamepad.snapshot(PadProfile.XBOX, b, ax, null, false).down(PadControl.PRIMARY), "...and on Xbox");
        check(PadRawGamepad.snapshot(PadProfile.SWITCH2, b, ax, null, false).down(PadControl.PRIMARY), "...and on Switch 2 by position (the printed label B is the bottom button)");
        check(PadRawGamepad.snapshot(PadProfile.SWITCH2, b, ax, null, true).down(PadControl.CANCEL), "swapNintendoFace moves it to Cancel on Switch 2");
        check(PadRawGamepad.snapshot(PadProfile.XBOX, b, ax, null, true).down(PadControl.PRIMARY), "swapNintendoFace leaves other platforms alone");
        float[] pulled = {0, 0, 0, 0, 1, 0.0f};
        PadSnapshot s = PadRawGamepad.snapshot(PadProfile.XBOX, new byte[15], pulled, null, false);
        check(Math.abs(s.leftTrigger() - 1) < 1e-9 && Math.abs(s.rightTrigger() - 0.5) < 1e-9, "trigger axis -1..1 becomes travel 0..1");
        check(PadRawGamepad.trigger(Float.NaN) == 0, "NaN axis is a released trigger");
        check(Math.abs(PadRawGamepad.trigger(PadRawGamepad.triggerAxis(0.3)) - 0.3) < 1e-6, "trigger conversion round-trips");
        for (PadProfile p : PadProfile.values()) {
            byte[] all = new byte[15];
            java.util.Arrays.fill(all, (byte) 1);
            PadSnapshot full = PadRawGamepad.snapshot(p, all, ax, null, false);
            for (PadControl c : PadControl.values())
                if (PadRawGamepad.slot(p, c, false) >= 0) check(!p.has(c) || full.down(p.canonical(c)), p + " slot for " + c + " not read");
        }
        byte[] guide = new byte[15];
        guide[PadRawGamepad.BTN_GUIDE] = 1;
        check(PadRawGamepad.snapshot(PadProfile.PLAYSTATION, guide, ax, null, false).down(PadControl.SYSTEM), "Guide slot is System / Guide");
    }

    static boolean anyDown(PadSnapshot s) {
        for (PadControl c : PadControl.values()) if (s.down(c)) return true;
        return s.leftTrigger() > 0 || s.rightTrigger() > 0;
    }

    static void diagnostics() {
        // every logical input can be produced from the keyboard
        java.util.Set<PadControl> reachable = java.util.EnumSet.of(PadControl.LEFT_STICK, PadControl.RIGHT_STICK);
        reachable.addAll(PadDiagnosticKeys.BUTTONS.values());
        for (PadControl c : PadControl.values()) check(reachable.contains(c), "no diagnostics key for " + c);
        check(new java.util.HashSet<>(PadDiagnosticKeys.BUTTONS.values()).size() == PadDiagnosticKeys.BUTTONS.size(), "no two keys press the same control");
        int[] stickKeys = {87, 65, 83, 68, 73, 74, 75, 76, 72, 80};
        for (int k : stickKeys) check(!PadDiagnosticKeys.BUTTONS.containsKey(k), "stick / mode key " + k + " also a button key");
        // end to end: the key Z is a left click on every platform
        for (PadProfile p : PadProfile.values()) {
            Rig r = new Rig(p);
            PadDiagnosticKeys keys = new PadDiagnosticKeys(r.pad);
            check(keys.key(90, true), "Z consumed");
            r.steps(2);
            check(r.target.count(PadRequest.Type.MOUSE) == 1, p + ": Z -> left click");
            keys.key(90, false); r.steps(1);
            // W moves the pointer up, D right; the diagonal is capped at 1
            keys.key(87, true); r.steps(2);
            check(r.target.last().type() == PadRequest.Type.POINTER && r.target.last().y() < 0, p + ": W -> pointer up");
            keys.key(87, false); keys.key(68, true); keys.key(83, true);
            check(Math.hypot(r.pad.snapshot().leftX(), r.pad.snapshot().leftY()) <= 1.0000001, p + ": D+S stays on the unit circle");
            keys.key(68, false); keys.key(83, false);
            // H: half deflection lands between the dead zone and full
            keys.key(72, true); keys.key(68, true);
            check(Math.abs(r.pad.snapshot().leftX() - 0.5) < 1e-9, p + ": H+D is half deflection");
            keys.key(68, false); keys.key(72, false);
            for (java.util.Map.Entry<Integer, PadControl> e : PadDiagnosticKeys.BUTTONS.entrySet()) {
                check(keys.key(e.getKey(), true), p + ": key " + e.getKey() + " consumed even if the platform lacks " + e.getValue());
                keys.key(e.getKey(), false);
                if (!p.has(e.getValue())) check(keys.lastNote().contains("has no"), p + ": absent control noted: " + keys.lastNote());
            }
        }
        SimulatedPad sp = new SimulatedPad(PadProfile.PLAYSTATION);
        PadDiagnosticKeys k = new PadDiagnosticKeys(sp);
        check(!k.key(299, true), "a key outside the layout is not consumed");
        PadProfile first = sp.profile();
        for (int i = 0; i < PadProfile.values().length; i++) k.key(80, true);
        check(sp.profile() == first, "P cycles through every profile and back");
        // half trigger travel stays below the press threshold only if set so: 0.5 < 0.55
        Rig t = new Rig(PadProfile.XBOX);
        PadDiagnosticKeys tk = new PadDiagnosticKeys(t.pad);
        tk.key(72, true); tk.key(50, true); t.steps(3);
        check(t.target.requests.isEmpty(), "H+2: half trigger travel (0.5) is below the press threshold (0.55)");
        tk.key(72, false); tk.key(50, false); t.steps(2); tk.key(50, true); t.steps(1);
        check(t.target.count(PadRequest.Type.KEY) == 1, "2 alone: full travel zooms in");
    }

    static void simulated() {
        SimulatedPad p = new SimulatedPad(PadProfile.XBOX);
        boolean threw = false;
        try { p.press("× Cross"); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "Xbox has no '× Cross': asking for it is an error, not a silent no-op");
        threw = false;
        try { p.press(PadControl.MUTE); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "Xbox has no Mute");
        threw = false;
        try { p.press(PadControl.LEFT_STICK); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "a stick cannot be pressed");
    }

    static void controlsPanel() {
        List<com.levviata.integratedntwiki.shell.ControlList.Line> lines = com.levviata.integratedntwiki.shell.ControlList.controller("Controller");
        check(lines.get(0).type() == com.levviata.integratedntwiki.shell.ControlList.Type.HEADING, "controller section starts with its heading");
        int ops = PadLayout.defaults().slots().size();
        check(lines.size() == 1 + ops + 2, "one row per browser operation plus the two launcher rows: " + lines.size());
        for (PadControl c : PadControl.values()) {
            PadBindings.Binding b = PadBindings.of(c);
            if (b.op() == PadBindings.Op.NONE) continue;
            boolean found = lines.stream().anyMatch(l -> l.left().equals(b.operation()));
            check(found, "panel lacks a row for " + c);
        }
        // rebinding never moves a row: same order and same names, only the button text changes
        PadLayout before = PadBindings.layout();
        try {
            PadBindings.setLayout(before.assign("DPAD_LEFT", PadControl.SYSTEM).assign("PRIMARY", PadControl.RIGHT_TRIGGER));
            List<com.levviata.integratedntwiki.shell.ControlList.Line> moved = com.levviata.integratedntwiki.shell.ControlList.controller("Controller");
            boolean sameOrder = moved.size() == lines.size();
            for (int i = 0; sameOrder && i < lines.size(); i++) sameOrder = lines.get(i).left().equals(moved.get(i).left()) && java.util.Objects.equals(lines.get(i).id(), moved.get(i).id());
            check(sameOrder, "controller rows keep their place when buttons are rebound");
            check(!moved.get(1 + before.slots().indexOf(PadControl.DPAD_LEFT)).right().equals(lines.get(1 + before.slots().indexOf(PadControl.DPAD_LEFT)).right()), "...but show the new button");
        } finally {
            PadBindings.setLayout(before);
        }
        com.levviata.integratedntwiki.shell.ControlList.Line prim = lines.stream().filter(l -> l.left().equals("Left click")).findFirst().orElseThrow();
        check(prim.right().equals("× Cross / A / B"), "Primary row shows each platform's label: " + prim.right());
    }

    static void sdl() {
        boolean[] b = new boolean[PadRawSdl.BUTTON_COUNT];
        short[] rest = new short[PadRawSdl.AXIS_COUNT];
        PadSnapshot neutral = PadRawSdl.snapshot(PadProfile.XBOX, b, rest, false);
        check(!anyDown(neutral), "SDL: released pad is neutral (triggers rest at 0)");
        b[PadRawSdl.BTN_SOUTH] = true;
        for (PadProfile p : new PadProfile[]{PadProfile.PLAYSTATION, PadProfile.XBOX, PadProfile.SWITCH2, PadProfile.GENERIC})
            check(PadRawSdl.snapshot(p, b, rest, false).down(PadControl.PRIMARY), "SDL: SOUTH is Primary on " + p);
        check(PadRawSdl.snapshot(PadProfile.SWITCH2, b, rest, true).down(PadControl.CANCEL), "SDL: swapNintendoFace moves SOUTH to Cancel on Switch 2");
        check(PadRawSdl.snapshot(PadProfile.PLAYSTATION, b, rest, true).down(PadControl.PRIMARY), "SDL: the swap leaves other platforms alone");
        // the extras SDL reports and GLFW cannot
        b = new boolean[PadRawSdl.BUTTON_COUNT];
        b[PadRawSdl.BTN_MISC1] = true;
        check(PadRawSdl.snapshot(PadProfile.PLAYSTATION, b, rest, false).down(PadControl.MUTE), "SDL: MISC1 is Mute on PlayStation");
        check(PadRawSdl.snapshot(PadProfile.XBOX, b, rest, false).down(PadControl.CAPTURE), "SDL: MISC1 is Share (Capture) on Xbox");
        check(PadRawSdl.snapshot(PadProfile.SWITCH2, b, rest, false).down(PadControl.CAPTURE), "SDL: MISC1 is Capture on Switch 2");
        check(!anyDown(PadRawSdl.snapshot(PadProfile.GENERIC, b, rest, false)), "SDL: MISC1 means nothing on a generic pad");
        b = new boolean[PadRawSdl.BUTTON_COUNT];
        b[PadRawSdl.BTN_TOUCHPAD] = true;
        check(PadRawSdl.snapshot(PadProfile.PLAYSTATION, b, rest, false).down(PadControl.TOUCH_SURFACE), "SDL: TOUCHPAD is the PlayStation touch surface");
        check(!anyDown(PadRawSdl.snapshot(PadProfile.XBOX, b, rest, false)), "SDL: TOUCHPAD means nothing on Xbox");
        b = new boolean[PadRawSdl.BUTTON_COUNT];
        b[PadRawSdl.BTN_BACK] = true;
        check(PadRawSdl.snapshot(PadProfile.PLAYSTATION, b, rest, false).down(PadControl.SECONDARY_MENU), "SDL: PS5 Create arrives as BACK = Secondary Menu (one event)");
        // axes
        check(PadRawSdl.stick((short) -32768) == -1.0 && PadRawSdl.stick((short) 32767) == 1.0 && PadRawSdl.stick((short) 0) == 0, "SDL: stick range maps to -1..1");
        check(PadRawSdl.trigger((short) 32767) == 1.0 && PadRawSdl.trigger((short) 0) == 0 && PadRawSdl.trigger((short) -5) == 0, "SDL: trigger 0..32767 maps to 0..1, negative is released");
        short[] pulled = new short[PadRawSdl.AXIS_COUNT];
        pulled[PadRawSdl.AXIS_RIGHT_TRIGGER] = 32767;
        pulled[PadRawSdl.AXIS_LEFT_Y] = (short) -32768;
        PadSnapshot ps = PadRawSdl.snapshot(PadProfile.XBOX, new boolean[PadRawSdl.BUTTON_COUNT], pulled, false);
        check(ps.rightTrigger() == 1.0 && ps.leftY() == -1.0, "SDL: axes land in the snapshot");
        // every SDL-readable control is exactly one slot, no two controls share one on the same platform
        for (PadProfile p : PadProfile.values()) {
            java.util.Map<Integer, PadControl> seen = new java.util.HashMap<>();
            for (PadControl c : PadControl.values()) {
                int s = PadRawSdl.slot(p, c, false);
                if (s < 0 || !p.has(c)) continue;
                PadControl other = seen.put(s, c);
                check(other == null || p.canonical(other) == p.canonical(c), p + ": SDL slot " + s + " shared by " + other + " and " + c);
            }
        }
        // identification: ids first, then SDL's type; a model only when the product id matched
        PadIdentity.Result ds = PadIdentity.identifySdl(PadRawSdl.TYPE_PS5, 0x054C, 0x0CE6, "PS5 Controller");
        check(ds.profile() == PadProfile.PLAYSTATION && ds.exactModel() && ds.model().equals("DualSense"), "SDL: DualSense by product id");
        PadIdentity.Result t = PadIdentity.identifySdl(PadRawSdl.TYPE_XBOXONE, 0, 0, "x");
        check(t.profile() == PadProfile.XBOX && t.basis() == PadIdentity.Basis.SDL_TYPE && !t.exactModel() && t.model() == null, "SDL: type only -> family, no model");
        check(PadIdentity.identifySdl(PadRawSdl.TYPE_SWITCH_PRO, 0x1234, 0x1, "pad").profile() == PadProfile.SWITCH2, "SDL: Switch type with another maker's id -> Switch layout");
        check(PadIdentity.identifySdl(PadRawSdl.TYPE_SWITCH_JOYCON_PAIR, 0, 0, null).profile() == PadProfile.SWITCH2, "SDL: Joy-Con pair is the Switch profile");
        check(PadIdentity.identifySdl(PadRawSdl.TYPE_PS4, 0, 0, null).profile() == PadProfile.PLAYSTATION, "SDL: DualShock 4 is the PlayStation family");
        check(PadIdentity.identifySdl(PadRawSdl.TYPE_STANDARD, 0x2DC8, 6, "8BitDo").profile() == PadProfile.GENERIC, "SDL: standard type, unknown maker -> generic");
        check(PadIdentity.identifySdl(PadRawSdl.TYPE_UNKNOWN, 0, 0, "Xbox 360 Controller").basis() == PadIdentity.Basis.NAME, "SDL: name is the last resort");
    }

    static void log() {
        PadLog l = new PadLog(3);
        for (int i = 0; i < 5; i++) l.add(new PadLog.Entry(i, PadControl.PRIMARY, "A", PadMapper.Kind.PRESS, 1, "x", PadTarget.Outcome.Status.ACCEPTED, ""));
        check(l.entries().size() == 3 && l.total() == 5 && l.entries().get(0).timeMs() == 2, "log keeps the newest 3 of 5");
        // the profile switch releases what is held
        Rig r = new Rig(PadProfile.XBOX);
        r.pad.press(PadControl.PRIMARY); r.steps(1);
        r.service.setProfile(PadProfile.PLAYSTATION, r.now);
        long ups = r.target.requests.stream().filter(q -> q.type() == PadRequest.Type.MOUSE && !q.down()).count();
        check(ups == 1, "switching controller type lets go of the held mouse button");
    }
}
