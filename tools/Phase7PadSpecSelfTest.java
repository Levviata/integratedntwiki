import com.levviata.integratedntwiki.shell.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Phase 7 acceptance test driven by the controller spreadsheet (tools/controller-spec/*.csv, exported from controller_controls.xlsx).
 * One section per platform, each judged on its own column: DualSense, Xbox, Switch 2, then the generic abstraction. For every row it checks
 * that the platform's printed label resolves to the sheet's logical input, and that the input runs the browser operation the
 * binding table says through the real pipeline. SIMULATED INPUT ONLY: no physical controller is involved. Run from the repository root.
 */
public class Phase7PadSpecSelfTest {
    static int failed, checks;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { failed++; System.out.println("FAIL " + what); }
    }

    /** Minimal RFC-4180 reader (quoted cells, doubled quotes). */
    static List<List<String>> csv(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') { if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; } else quoted = false; }
                else cell.append(c);
            } else if (c == '"') quoted = true;
            else if (c == ',') { row.add(cell.toString()); cell.setLength(0); }
            else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); cell.setLength(0);
                rows.add(row); row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); rows.add(row); }
        return rows;
    }

    /** Records what the pipeline asks of the browser window. */
    static final class Recorder implements PadTarget {
        final List<PadRequest> requests = new ArrayList<>();
        public boolean ready() { return true; }
        public Outcome accept(PadRequest r) { requests.add(r); return Outcome.accepted(r.label()); }
        public String context() { return "test"; }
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
            step(); // the first update primes the mapper
        }

        void step() { service.frame(pad.snapshot(), now); now += 16; }
    }

    public static void main(String[] a) throws Exception {
        List<List<String>> sheet = csv(Files.readString(Path.of("tools/controller-spec/controller_controls.csv")));
        check(sheet.size() == 29, "sheet 1 has 28 rows + header, found " + sheet.size());
        PadProfile[] cols = {null, null, PadProfile.PLAYSTATION, PadProfile.XBOX, PadProfile.SWITCH2};
        for (int col = 2; col <= 4; col++) platform(sheet, cols[col], col);
        generic(sheet);
        mapping(csv(Files.readString(Path.of("tools/controller-spec/cross_platform_mapping.csv"))));
        System.out.println("Phase7PadSpecSelfTest: " + checks + " checks, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void platform(List<List<String>> sheet, PadProfile p, int col) {
        int present = 0, absent = 0;
        for (List<String> row : sheet.subList(1, sheet.size())) {
            String category = row.get(0), logical = row.get(1), cell = row.get(col);
            if (category.equals("Generic")) continue; // the generic abstraction is judged in its own section
            PadControl c = PadControl.fromSpecName(logical).orElse(null);
            String id = p.displayName() + " / " + logical + " [" + cell + "]";
            check(c != null, id + ": row has no logical input");
            if (c == null) continue;
            boolean none = cell.equals("—") || cell.equals("-") || cell.isEmpty();
            if (none) {
                absent++;
                check(!p.has(c), id + ": sheet says the platform lacks it, profile has it");
                continue;
            }
            present++;
            check(p.has(c), id + ": sheet lists it, profile lacks it");
            if (!p.has(c)) continue;
            check(p.cell(c).equals(cell), id + ": printed label differs from the sheet cell: " + p.cell(c));
            // every spelling of the cell ("LS Click / L3") resolves to the right input
            check(p.controlFor(cell).map(p::canonical).orElse(null) == p.canonical(c), id + ": whole cell does not resolve to " + c);
            // a cell that is a description, not a label ("Touchscreen / mouse-capable Joy-Con 2") has no printed parts to resolve
            for (String part : c == PadControl.TOUCH_SURFACE ? new String[0] : cell.split(" / ")) {
                PadControl got = p.controlFor(part.trim()).orElse(null);
                check(got != null && p.canonical(got) == p.canonical(c), id + ": part '" + part + "' resolves to " + got);
            }
            pipeline(p, c, id);
        }
        System.out.println("  " + p.displayName() + ": " + present + " rows present, " + absent + " rows absent per the sheet");
    }

    /** Press the control as the platform names it, and check the operation that reaches the browser window against the binding table. */
    static void pipeline(PadProfile p, PadControl c, String id) {
        PadBindings.Binding b = PadBindings.of(c);
        check(b != null, id + ": no binding entry");
        if (b == null) return;
        Rig r = new Rig(p);
        if (c.kind() == PadControl.Kind.STICK) {
            // deflect to the right and down, past the dead zone
            if (c == PadControl.LEFT_STICK) r.pad.left(1, 0.5); else r.pad.right(1, 0.5);
            for (int i = 0; i < 12; i++) r.step(); // the wheel accumulates fractions of a notch
            check(!r.target.requests.isEmpty(), id + ": stick produced no request");
            if (!r.target.requests.isEmpty()) {
                PadRequest q = r.target.requests.get(r.target.requests.size() - 1);
                if (c == PadControl.LEFT_STICK) check(q.type() == PadRequest.Type.POINTER && q.x() > 0 && q.y() > 0, id + ": pointer should move right/down: " + q);
                else check(q.type() == PadRequest.Type.WHEEL, id + ": right stick should scroll: " + q);
            }
            return;
        }
        if (c.kind() == PadControl.Kind.TRIGGER) r.pad.trigger(c, 1); else r.pad.press(c);
        r.step();
        PadLog.Entry e = r.log.last();
        check(e != null, id + ": nothing logged");
        if (e == null) return;
        check(e.control() == c, id + ": logged control " + e.control());
        check(e.printed().equals(p.cell(c)), id + ": logged label '" + e.printed() + "'");
        check(e.operation().equals(b.operation()), id + ": operation '" + e.operation() + "' != binding '" + b.operation() + "'");
        switch (b.op()) {
            case NONE -> {
                check(e.status() == PadTarget.Outcome.Status.IGNORED, id + ": unbound input must be IGNORED, was " + e.status());
                check(r.target.requests.isEmpty(), id + ": unbound input reached the browser: " + r.target.requests);
            }
            case KEY -> {
                check(r.target.requests.size() == 1, id + ": one request expected, got " + r.target.requests.size());
                if (!r.target.requests.isEmpty()) {
                    PadRequest q = r.target.requests.get(0);
                    check(q.type() == PadRequest.Type.KEY && q.key() == b.value() && q.modifiers() == b.modifiers(), id + ": wrong chord " + q);
                    if (b.action() != null) {
                        Shortcuts.Match m = Shortcuts.match(q.key(), q.modifiers(), 8);
                        check(m != null && m.action() == b.action(), id + ": chord does not resolve to " + b.action() + " in the browser shortcut table: " + (m == null ? "null" : m.action()));
                    }
                }
            }
            case MOUSE -> check(r.target.requests.size() == 1 && r.target.requests.get(0).type() == PadRequest.Type.MOUSE
                    && r.target.requests.get(0).button() == b.value() && r.target.requests.get(0).down(), id + ": expected mouse button " + b.value() + " down");
            case SCROLL_STEP -> check(r.target.requests.size() == 1 && r.target.requests.get(0).type() == PadRequest.Type.WHEEL, id + ": expected a wheel step");
            case OPEN_CONTROLS -> check(r.target.requests.size() == 1 && r.target.requests.get(0).type() == PadRequest.Type.OPEN_CONTROLS, id + ": expected OPEN_CONTROLS");
            case POINTER_FAST -> check(r.service.dispatcher().fast() && r.target.requests.isEmpty(), id + ": fast modifier should be held and send nothing");
            default -> check(false, id + ": unexpected op " + b.op());
        }
        // released again: a mouse button goes up exactly once; nothing else is sent
        int before = r.target.requests.size();
        if (c.kind() == PadControl.Kind.TRIGGER) r.pad.trigger(c, 0); else r.pad.release(c);
        r.step();
        int sent = r.target.requests.size() - before;
        check(sent == (b.op() == PadBindings.Op.MOUSE ? 1 : 0), id + ": release sent " + sent + " requests");
        // and holding does not press again (no repeat for non-repeating controls within the repeat delay)
        Rig h = new Rig(p);
        if (c.kind() == PadControl.Kind.TRIGGER) h.pad.trigger(c, 1); else h.pad.press(c);
        for (int i = 0; i < 10; i++) h.step();
        int presses = (int) h.log.entries().stream().filter(x -> x.kind() == PadMapper.Kind.PRESS).count();
        check(presses == 1, id + ": held for 160 ms produced " + presses + " presses");
    }

    static void generic(List<List<String>> sheet) {
        PadProfile g = PadProfile.GENERIC;
        int rows = 0;
        for (List<String> row : sheet.subList(1, sheet.size())) {
            String logical = row.get(1);
            PadControl c = PadControl.fromSpecName(logical).orElse(null);
            if (c == null) { check(false, "generic: unknown logical input " + logical); continue; }
            if (!g.has(c)) {
                check(!c.reachableByGamepadApi() || c == PadControl.SYSTEM, "generic lacks " + c + " although every pad has it");
                continue;
            }
            rows++;
            check(g.controlFor(logical).map(g::canonical).orElse(null) == c, "generic: '" + logical + "' does not resolve to " + c);
            if (row.get(0).equals("Generic")) check(g.controlFor(logical).isPresent(), "generic: face name '" + logical + "' unresolved");
            pipeline(g, c, "Generic / " + logical);
        }
        // the four generic face positions are the recommended abstraction: they must be the four face logical inputs
        check(g.controlFor("Face Bottom").orElse(null) == PadControl.PRIMARY, "Face Bottom -> Primary");
        check(g.controlFor("Face Right").orElse(null) == PadControl.CANCEL, "Face Right -> Cancel");
        check(g.controlFor("Face Left").orElse(null) == PadControl.SECONDARY, "Face Left -> Secondary");
        check(g.controlFor("Face Top").orElse(null) == PadControl.ALTERNATE, "Face Top -> Alternate");
        for (PadControl hw : new PadControl[]{PadControl.CAPTURE, PadControl.TOUCH_SURFACE, PadControl.MUTE, PadControl.GAME_CHAT, PadControl.JOYCON_SIDE})
            check(!g.has(hw), "generic must not claim hardware-specific " + hw);
        System.out.println("  Generic: " + rows + " logical inputs");
    }

    /** Sheet 2 (cross-platform mapping): its generic names agree with the same face-button positions the first sheet gives. */
    static void mapping(List<List<String>> sheet2) {
        int rows = 0;
        for (List<String> row : sheet2.subList(1, sheet2.size())) {
            if (row.size() < 4 || row.get(0).isBlank()) continue;
            rows++;
            // columns: generic input, PS5, Xbox, Switch 2 (sheet 2 header); every cell it names must resolve on its platform
            PadProfile[] ps = {PadProfile.PLAYSTATION, PadProfile.XBOX, PadProfile.SWITCH2};
            if (row.get(0).equals("D-Pad")) { // one row for the four directions: each platform prints "D-Pad" plus an arrow
                for (int i = 0; i < 3; i++) for (PadControl d : new PadControl[]{PadControl.DPAD_UP, PadControl.DPAD_DOWN, PadControl.DPAD_LEFT, PadControl.DPAD_RIGHT})
                    check(ps[i].has(d) && ps[i].cell(d).startsWith(row.get(i + 1)), "sheet 2: " + ps[i].displayName() + " " + d + " should start with D-Pad");
                continue;
            }
            PadControl c = PadControl.fromSpecName(row.get(0)).orElse(null);
            check(c != null, "sheet 2: unknown generic input '" + row.get(0) + "'");
            if (c == null) continue;
            for (int i = 0; i < 3; i++) {
                String cell = row.get(i + 1).trim();
                if (cell.isEmpty() || cell.equals("—")) continue;
                PadControl got = ps[i].controlFor(cell).orElse(null);
                check(got != null && ps[i].canonical(got) == ps[i].canonical(c), "sheet 2: " + ps[i].displayName() + " '" + cell + "' should be " + c + ", resolved " + got);
            }
        }
        System.out.println("  Sheet 2: " + rows + " rows");
    }
}
