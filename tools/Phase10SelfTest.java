import com.levviata.integratedntwiki.shell.desktop.*;
import java.util.List;

/** Pure checks for the desktop shell / snapping core (no Minecraft, AWT or CEF). */
public class Phase10SelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    public static void main(String[] a) {
        SnapSettings s = SnapSettings.DEFAULTS;
        Box area = new Box(0, 0, 1920, 1040); // work area (taskbar excluded)

        // zones: each edge, priority, none in the middle
        check("left", SnapEngine.detect(area, 5, 500, SnapZone.NONE, s) == SnapZone.LEFT);
        check("top", SnapEngine.detect(area, 900, 3, SnapZone.NONE, s) == SnapZone.TOP);
        check("right", SnapEngine.detect(area, 1915, 500, SnapZone.NONE, s) == SnapZone.RIGHT);
        check("bottom", SnapEngine.detect(area, 900, 1036, SnapZone.NONE, s) == SnapZone.BOTTOM);
        check("middle none", SnapEngine.detect(area, 960, 520, SnapZone.NONE, s) == SnapZone.NONE);
        check("corner tie -> left first", SnapEngine.detect(area, 4, 4, SnapZone.NONE, s) == SnapZone.LEFT);
        check("corner nearer top", SnapEngine.detect(area, 10, 2, SnapZone.NONE, s) == SnapZone.TOP);
        check("just outside activation", SnapEngine.detect(area, s.activation() + 1, 500, SnapZone.NONE, s) == SnapZone.NONE);
        check("at activation", SnapEngine.detect(area, s.activation(), 500, SnapZone.NONE, s) == SnapZone.LEFT);
        check("disabled", SnapEngine.detect(area, 0, 500, SnapZone.NONE, new SnapSettings(false, 24, 1.5, true, 0.5, 1000, 700, 6)) == SnapZone.NONE);
        // hysteresis: stays while inside exit distance, leaves beyond it
        int inside = (int) (s.activation() * 1.4), beyond = (int) (s.activation() * 1.6);
        check("sticky", SnapEngine.detect(area, inside, 500, SnapZone.LEFT, s) == SnapZone.LEFT);
        check("not sticky from none", SnapEngine.detect(area, inside, 500, SnapZone.NONE, s) == SnapZone.NONE);
        check("leaves", SnapEngine.detect(area, beyond, 500, SnapZone.LEFT, s) == SnapZone.NONE);
        check("corner switch", SnapEngine.detect(area, 20, 1, SnapZone.LEFT, s) == SnapZone.TOP);

        // targets use the actual (non-origin, non-1080p) area
        Box second = new Box(1920, 40, 2560, 1360); // other monitor, taskbar on top
        check("left target", SnapEngine.target(second, SnapZone.LEFT, s).equals(new Box(1920, 40, 1280, 1360)));
        check("right target", SnapEngine.target(second, SnapZone.RIGHT, s).equals(new Box(3200, 40, 1280, 1360)));
        check("top target maximizes (whole work area)", SnapEngine.target(second, SnapZone.TOP, s).equals(second) && SnapZone.TOP.maximizes() && !SnapZone.LEFT.maximizes());
        {   // releasing in the TOP zone ends with the whole work area; the free window is what restoring gives back
            SnapDrag td = new SnapDrag();
            td.begin(new Box(2500, 300, 800, 500), 2900, 320, null);
            td.update(3000, 45, second, s, 0);
            td.update(3000, 41, second, s, 1000);
            SnapDrag.Result tr = td.end();
            check("top release: zone TOP, window = work area", tr.zone() == SnapZone.TOP && tr.window().equals(second));
        }
        check("bottom target", SnapEngine.target(second, SnapZone.BOTTOM, s).equals(new Box(1920, 720, 2560, 680)));
        SnapSettings third = new SnapSettings(true, 24, 1.5, true, 0.33, 1000, 700, 6);
        check("fraction", SnapEngine.target(area, SnapZone.LEFT, third).w() == 634);
        check("fraction clamped", new SnapSettings(true, 24, 1.5, true, 0.01, 1, 1, 0).fraction() == SnapSettings.MIN_FRACTION);
        check("odd area", SnapEngine.target(new Box(0, 0, 1001, 777), SnapZone.RIGHT, s).right() == 1001);

        // monitors / centre / reachability
        Monitor m1 = new Monitor(new Box(0, 0, 1920, 1080), new Box(0, 0, 1920, 1040), 1.0);
        Monitor m2 = new Monitor(new Box(1920, 0, 2560, 1440), new Box(1920, 0, 2560, 1400), 1.5);
        List<Monitor> ms = List.of(m1, m2);
        check("monitorAt 1", Desktop.monitorAt(ms, 100, 100) == m1);
        check("monitorAt 2", Desktop.monitorAt(ms, 2000, 100) == m2);
        check("monitorAt outside nearest", Desktop.monitorAt(ms, 5000, 5000) == m2);
        check("monitorAt negative", Desktop.monitorAt(ms, -300, 10) == m1);
        check("monitorFor overlap", Desktop.monitorFor(ms, new Box(1800, 100, 400, 300)) == m2);
        Box c = Desktop.centered(m1.work(), 1000, 700, 300, 180);
        check("centered", c.equals(new Box(460, 170, 1000, 700)));
        check("centered clamps big", Desktop.centered(new Box(0, 0, 800, 600), 1000, 700, 300, 180).equals(new Box(0, 0, 800, 600)));
        check("centered offset monitor", Desktop.centered(m2.work(), 1000, 700, 300, 180).x() == 1920 + 780);
        Box gone = new Box(5000, 300, 800, 600);
        Box back = Desktop.ensureReachable(gone, ms, 21, 100);
        check("unreachable moved", back.x() < 4480 && m2.work().overlap(back) == back.w() * (long) back.h());
        Box fine = new Box(1800, 100, 800, 600);
        check("reachable untouched", Desktop.ensureReachable(fine, ms, 21, 100).equals(fine));
        check("strip off top unreachable", !Desktop.ensureReachable(new Box(100, -500, 800, 600), ms, 21, 100).equals(new Box(100, -500, 800, 600)));
        check("shellToDesktop", Desktop.shellToDesktop(100, 3, 1.5) == 200);
        check("desktopToShell", Desktop.desktopToShell(200, 3, 1.5) == 100);
        check("toPhysical", Desktop.toPhysical(200, 1.25) == 250);
        check("bad scale tolerated", Desktop.shellToDesktop(10, 2, 0) == 20 && new Monitor(m1.bounds(), m1.work(), -1).scale() == 1.0);
        Box t = Desktop.tearOff(2000, 50, 40, 5, 600, 400, 2, 1.0);
        check("tearOff keeps grab", t.equals(new Box(2000 - 80, 50 - 10, 1200, 800)));

        // drag: window free, preview first, commit on release
        SnapDrag d = new SnapDrag();
        d.begin(new Box(500, 300, 800, 600), 700, 310, null);
        SnapDrag.Frame f = d.update(600, 400, area, s);
        check("free move", f.window().equals(new Box(400, 390, 800, 600)) && f.zone() == SnapZone.NONE && f.preview() == null);
        f = d.update(10, 400, area, s);
        check("preview left", f.zone() == SnapZone.LEFT && f.preview().equals(new Box(0, 0, 960, 1040)));
        check("window did not jump", f.window().equals(new Box(-190, 390, 800, 600)));
        f = d.update(300, 400, area, s);
        check("preview gone", f.zone() == SnapZone.NONE && f.preview() == null);
        d.update(1915, 400, area, s);
        SnapDrag.Result r = d.end();
        check("commit right", r.zone() == SnapZone.RIGHT && r.window().equals(new Box(960, 0, 960, 1040)));
        check("ended", !d.active());
        d.begin(new Box(0, 0, 100, 100), 50, 50, null);
        d.update(1, 500, area, s);
        r = d.end();
        d.begin(new Box(0, 0, 100, 100), 50, 50, null);
        d.update(500, 500, area, s);
        check("release away -> free", d.end().zone() == SnapZone.NONE);
        d.begin(new Box(200, 200, 300, 300), 250, 210, null);
        d.update(1, 1, area, s);
        check("cancel restores", d.cancel().equals(new Box(200, 200, 300, 300)) && !d.active());
        // picking up a snapped window restores its free size under the pointer
        d.begin(new Box(0, 0, 960, 1040), 480, 10, new Box(0, 0, 600, 400));
        check("restore size", d.window().equals(new Box(180, 0, 600, 400)));
        // preview disabled in settings: no preview frame, zone still resolves (commit still works)
        SnapSettings noPreview = new SnapSettings(true, 24, 1.5, false, 0.5, 1000, 700, 6);
        d.begin(new Box(0, 0, 100, 100), 50, 50, null);
        check("preview off hides rect", d.update(2, 500, area, noPreview).preview() == null);
        d.cancel();
        // tear-off drag
        d.beginAt(t, 80, 10);
        check("tear-off follows pointer", d.update(2100, 60, m2.work(), s).window().equals(new Box(2020, 50, 1200, 800)));

        // state machine
        ShellState st = new ShellState();
        check("starts in minecraft", st.mode() == ShellMode.MINECRAFT && !st.dragging());
        st.preview(SnapZone.LEFT);
        check("preview ignored without drag", !st.previewing());
        st.beginDrag(); st.preview(SnapZone.LEFT);
        check("previewing", st.previewing() && st.preview() == SnapZone.LEFT);
        st.preview(SnapZone.NONE);
        check("preview cleared", !st.previewing());
        st.preview(SnapZone.TOP);
        check("commit returns zone", st.commit() == SnapZone.TOP && st.snapped() == SnapZone.TOP && !st.dragging());
        st.beginDrag();
        check("pick up un-snaps", st.snapped() == SnapZone.NONE);
        st.preview(SnapZone.RIGHT); st.cancelDrag();
        check("cancel keeps nothing", !st.dragging() && !st.previewing() && st.snapped() == SnapZone.NONE);
        st.beginDrag(); st.toDesktop();
        check("tear-off keeps drag", st.onDesktop() && st.dragging());
        st.preview(SnapZone.BOTTOM);
        check("desktop snap", st.commit() == SnapZone.BOTTOM && st.mode() == ShellMode.DESKTOP);
        st.freeform();
        check("freeform un-snaps", st.snapped() == SnapZone.NONE);
        st.dock(true);
        check("dock overlay", st.mode() == ShellMode.OVERLAY && !st.onDesktop() && !st.dragging());
        st.showInMinecraft(false);
        check("back to minecraft", st.mode() == ShellMode.MINECRAFT);
        // key maps
        check("awt A", AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_A, 1) == 65);
        check("awt F9", AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_F9, 1) == 298);
        check("awt enter", AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_ENTER, 1) == 257 && AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_ENTER, java.awt.event.KeyEvent.KEY_LOCATION_NUMPAD) == 335);
        check("awt arrows", AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_LEFT, 1) == 263 && AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_UP, 1) == 265);
        check("awt unknown", AwtKeys.toGlfw(java.awt.event.KeyEvent.VK_WINDOWS, 1) == -1);
        check("awt mods", AwtKeys.glfwMods(java.awt.event.InputEvent.CTRL_DOWN_MASK | java.awt.event.InputEvent.SHIFT_DOWN_MASK) == 3);
        check("awt buttons", AwtKeys.mouseButton(1) == 0 && AwtKeys.mouseButton(3) == 1 && AwtKeys.mouseButton(2) == 2 && AwtKeys.mouseButton(4) == -1);
        check("hotkey F9", HotkeyKeys.virtualKey(298) == 0x78 && HotkeyKeys.spec(298, 0) == 0x78);
        check("hotkey ctrl+H", HotkeyKeys.spec(72, 2) == ((2 << 16) | 72));
        check("hotkey unsupported", HotkeyKeys.spec(263, 0) == 0);
        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
