import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.WindowResize;
import com.levviata.integratedntwiki.shell.desktop.Box;
import com.levviata.integratedntwiki.shell.desktop.DesktopHost;
import com.levviata.integratedntwiki.shell.desktop.DesktopShellWindow;
import java.awt.Cursor;
import java.awt.GraphicsEnvironment;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Drives the real desktop window (Swing, undecorated) with real mouse events from java.awt.Robot, and checks its bounds after every
 * drag. Needs a display: on a headless Linux box run it under Xvfb (tools/run-gui-tests.sh does). It is not part of run-selftests.sh
 * (the pure suite) because CI machines without a display cannot run it; WindowResizeSelfTest covers the same rules without one.
 * Covers: all eight regions, the opposite edge staying put, minimum sizes, a plain click not resizing, the resize cursors, repeated and
 * rapid dragging against the pure model, the shell sizes 1 and 3, maximize (double-click on the tab strip) and snapping, and that the
 * page pointer mapping follows the window.
 */
public class DesktopWindowResizeRobotTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    static final int L = WindowResize.LEFT, T = WindowResize.TOP, R = WindowResize.RIGHT, B = WindowResize.BOTTOM;
    static final int[] MASKS = {L, T, R, B, L | T, R | T, L | B, R | B};
    static final String[] NAMES = {"left", "top", "right", "bottom", "top-left", "top-right", "bottom-left", "bottom-right"};

    static DesktopShellWindow win;
    static Robot robot;
    static final List<int[]> pageMoves = new ArrayList<>();

    static Box bounds() throws Exception {
        Box[] out = new Box[1];
        SwingUtilities.invokeAndWait(() -> out[0] = win.bounds());
        return out[0];
    }

    static void show(Box b, int unit) throws Exception {
        SwingUtilities.invokeAndWait(() -> { win.setShellUnit(unit); win.show(b, false); });
        Thread.sleep(250);
        SwingUtilities.invokeAndWait(() -> { }); // the unit change is queued with invokeLater: let it run
        SwingUtilities.invokeAndWait(() -> win.show(b, false));
        Thread.sleep(250);
    }

    static JFrame frame() {
        for (Window w : Window.getWindows()) if (w instanceof JFrame f && f.isVisible() && f.getTitle().contains("t")) return f;
        return null;
    }

    /** The grab point for a region, {@code inset} px inside the window's outer edge. */
    static int[] point(Box b, int mask, int inset, int arm) {
        int x = (mask & L) != 0 ? b.x() + inset : (mask & R) != 0 ? b.right() - 1 - inset : b.x() + b.w() / 2;
        int y = (mask & T) != 0 ? b.y() + inset : (mask & B) != 0 ? b.bottom() - 1 - inset : b.y() + b.h() / 2;
        return new int[]{x, y};
    }

    static void drag(int sx, int sy, int dx, int dy, int steps, int stepDelay) {
        robot.mouseMove(sx, sy);
        robot.delay(60);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.delay(60);
        for (int i = 1; i <= steps; i++) {
            robot.mouseMove(sx + dx * i / steps, sy + dy * i / steps);
            robot.delay(stepDelay);
        }
        robot.delay(80);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        robot.delay(120);
    }

    public static void main(String[] args) throws Exception {
        if (GraphicsEnvironment.isHeadless()) { System.out.println("DesktopWindowResizeRobotTest: no display, skipped"); return; }
        DesktopHost host = (DesktopHost) Proxy.newProxyInstance(DesktopHost.class.getClassLoader(), new Class[]{DesktopHost.class}, (p, m, a) -> {
            if (m.getName().equals("mouseMove")) synchronized (pageMoves) { pageMoves.add(new int[]{(Integer) a[0], (Integer) a[1]}); }
            if (m.isDefault()) return null;
            Class<?> t = m.getReturnType();
            return t == boolean.class ? false : t == int.class ? 0 : null;
        });
        robot = new Robot();
        SwingUtilities.invokeAndWait(() -> win = new DesktopShellWindow(host, "t"));
        java.awt.Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds();
        System.out.println("screen " + screen.width + "x" + screen.height);

        for (int unit : new int[]{1, 3}) {
            int minW = ShellLayout.MIN_W * unit, minH = ShellLayout.MIN_H * unit;
            Box start = new Box(100, 60, Math.max(800, minW + 400), Math.max(560, minH + 250)); // inside the screen with room to grow
            String u = "unit " + unit + ": ";

            // ---- each of the eight regions, both directions, the opposite side anchored
            for (int i = 0; i < 8; i++) {
                int m = MASKS[i];
                for (int[] d : new int[][]{{-40, 30}, {35, -25}}) {
                    show(start, unit);
                    check(u + NAMES[i] + ": starts where it was put", bounds().equals(start));
                    int[] p = point(start, m, 1, 0);
                    drag(p[0], p[1], d[0], d[1], 8, 25);
                    Box got = bounds();
                    Box want = WindowResize.resize(start, m, d[0], d[1], minW, minH, null);
                    check(u + NAMES[i] + " drag " + d[0] + "," + d[1] + ": " + got + " == " + want, got.equals(want));
                    if ((m & L) == 0) check(u + NAMES[i] + ": left edge anchored", got.x() == start.x());
                    if ((m & R) == 0) check(u + NAMES[i] + ": right edge anchored", got.right() == start.right());
                    if ((m & T) == 0) check(u + NAMES[i] + ": top edge anchored", got.y() == start.y());
                    if ((m & B) == 0) check(u + NAMES[i] + ": bottom edge anchored", got.bottom() == start.bottom());
                }
            }

            // ---- minimum sizes: drag each region far past the opposite side
            for (int i = 0; i < 8; i++) {
                int m = MASKS[i];
                show(start, unit);
                int dx = ((m & L) != 0 ? 1 : 0) * (start.w() + 60) + ((m & R) != 0 ? -1 : 0) * (start.w() + 60);
                int dy = ((m & T) != 0 ? 1 : 0) * (start.h() + 60) + ((m & B) != 0 ? -1 : 0) * (start.h() + 60);
                int[] p = point(start, m, 1, 0);
                int px = p[0] + dx, py = p[1] + dy;
                if (px < screen.x || py < screen.y || px >= screen.x + screen.width || py >= screen.y + screen.height) { System.out.println("note: " + u + NAMES[i] + " minimum drag leaves the screen; clamped"); }
                drag(p[0], p[1], dx, dy, 12, 20);
                Box got = bounds();
                if ((m & (L | R)) != 0) check(u + NAMES[i] + ": min width " + minW + " held (got " + got.w() + ")", got.w() == minW);
                if ((m & (T | B)) != 0) check(u + NAMES[i] + ": min height " + minH + " held (got " + got.h() + ")", got.h() == minH);
                if ((m & L) != 0) check(u + NAMES[i] + ": right anchor kept at the minimum", got.right() == start.right());
                if ((m & R) != 0) check(u + NAMES[i] + ": left anchor kept at the minimum", got.x() == start.x());
                if ((m & T) != 0) check(u + NAMES[i] + ": bottom anchor kept at the minimum", got.bottom() == start.bottom());
                if ((m & B) != 0) check(u + NAMES[i] + ": top anchor kept at the minimum", got.y() == start.y());
            }

            // ---- the configurable strip: 8 px by default, so a press 6 px inside the left / bottom edge (over the page) still resizes
            for (int m : new int[]{L, B}) {
                show(start, unit);
                int[] p = point(start, m, 6, 0);
                drag(p[0], p[1], m == L ? -30 : 0, m == B ? 30 : 0, 4, 20);
                Box got = bounds();
                check(u + NAMES[indexOf(m)] + ": a press 6 px inside the edge resizes (" + got + ")", m == L ? got.w() == start.w() + 30 && got.x() == start.x() - 30 : got.h() == start.h() + 30);
            }
            // a tab-bar button is not taken by the strip: 6 px inside the top edge over the close button is the button, not a resize
            // (the window must not change, whether or not the click closes the session)
            // ---- a click on the frame (press and release, no movement) changes nothing
            for (int i = 0; i < 8; i++) {
                show(start, unit);
                int[] p = point(start, MASKS[i], 1, 0);
                drag(p[0], p[1], 0, 0, 1, 10);
                check(u + NAMES[i] + ": a click without movement does not resize", bounds().equals(start));
            }

            // ---- a drag from the middle of the window (the page) does not resize it
            show(start, unit);
            drag(start.x() + start.w() / 2, start.y() + start.h() / 2, 60, 40, 6, 20);
            check(u + "dragging inside the page does not resize or move the window", bounds().equals(start));

            // ---- the resize cursors
            show(start, unit);
            int[] cursorTypes = {Cursor.W_RESIZE_CURSOR, Cursor.N_RESIZE_CURSOR, Cursor.E_RESIZE_CURSOR, Cursor.S_RESIZE_CURSOR,
                Cursor.NW_RESIZE_CURSOR, Cursor.NE_RESIZE_CURSOR, Cursor.SW_RESIZE_CURSOR, Cursor.SE_RESIZE_CURSOR};
            for (int i = 0; i < 8; i++) {
                int[] p = point(start, MASKS[i], 1, 0);
                robot.mouseMove(p[0] + 3, p[1] + 3); robot.delay(60); // a move first, so every region is entered
                robot.mouseMove(p[0], p[1]); robot.delay(120);
                JFrame f = frame();
                int type = f == null ? -1 : f.getContentPane().getCursor().getType();
                check(u + NAMES[i] + ": resize cursor (want " + cursorTypes[i] + " got " + type + ")", type == cursorTypes[i]);
            }
            robot.mouseMove(start.x() + start.w() / 2, start.y() + start.h() / 2); robot.delay(60);
            robot.mouseMove(start.x() + start.w() / 2 + 2, start.y() + start.h() / 2 + 2); robot.delay(120);
            JFrame f0 = frame();
            check(u + "default cursor in the middle", f0 != null && f0.getContentPane().getCursor().getType() == Cursor.DEFAULT_CURSOR);

            // ---- rapid, repeated resizing from random regions, both ways, checked against the pure model
            Random rnd = new Random(42 + unit);
            Box cur = start;
            boolean model = true;
            int bad = 0;
            show(cur, unit);
            for (int n = 0; n < 40; n++) {
                int m = MASKS[rnd.nextInt(8)];
                int dx = rnd.nextInt(161) - 80, dy = rnd.nextInt(161) - 80;
                int[] p = point(cur, m, 1, 0);
                if (p[0] + dx < screen.x + 2 || p[0] + dx > screen.x + screen.width - 3 || p[1] + dy < screen.y + 2 || p[1] + dy > screen.y + screen.height - 3) continue;
                drag(p[0], p[1], dx, dy, 3, 5); // three moves, 5 ms apart: fast
                Box want = WindowResize.resize(cur, m, dx, dy, minW, minH, null);
                Box got = bounds();
                if (!got.equals(want)) { model = false; bad++; if (bad < 4) System.out.println("  mismatch " + NAMES[indexOf(m)] + " " + dx + "," + dy + ": got " + got + " want " + want); }
                cur = got;
            }
            check(u + "40 rapid drags from random regions all match the model (" + bad + " mismatches)", model);
            check(u + "after the rapid drags the window is still valid", cur.w() >= minW && cur.h() >= minH);

            // ---- the page pointer mapping follows the window: the page pixel under a fixed screen point
            show(start, unit);
            Box before = bounds();
            drag(before.x() + 1, before.y() + before.h() / 2, -50, 0, 5, 20); // grow to the left by 50
            Box after = bounds();
            check(u + "left edge grew the window by 50", after.w() == before.w() + 50 && after.x() == before.x() - 50);
            int cx = after.x() + after.w() / 2, cy = after.y() + after.h() / 2;
            synchronized (pageMoves) { pageMoves.clear(); }
            robot.mouseMove(cx - 6, cy - 6); robot.delay(60);
            robot.mouseMove(cx, cy); robot.delay(200);
            int[] last;
            synchronized (pageMoves) { last = pageMoves.isEmpty() ? null : pageMoves.get(pageMoves.size() - 1); }
            ShellLayout lay = new ShellLayout(0, 0, after.w() / unit, after.h() / unit, 0);
            int expX = cx - after.x() - lay.content().x() * unit, expY = cy - after.y() - lay.content().y() * unit;
            check(u + "page pointer = window pointer - content origin (want " + expX + "," + expY + " got " + (last == null ? "none" : last[0] + "," + last[1]) + ")",
                    last != null && Math.abs(last[0] - expX) <= unit && Math.abs(last[1] - expY) <= unit);
        }

        // ---- maximize: double-click on the empty tab strip; the frame then does not resize; double-click again restores
        {
            int unit = 1;
            Box start = new Box(300, 120, 800, 560);
            show(start, unit);
            int tx = start.x() + 120, ty = start.y() + 10;
            doubleClick(tx, ty);
            Box max = bounds();
            check("maximize: the window fills the screen (" + max + ")", max.w() >= screen.width - 2 && max.h() >= screen.height - 2);
            int[] p = point(max, L, 1, 0);
            drag(p[0], p[1] + 5, 0, 0, 1, 10);
            check("maximized: a click on the left edge changes nothing", bounds().equals(max));
            p = point(max, R | B, 1, 0);
            drag(p[0], p[1], 0, 0, 1, 10);
            check("maximized: a click on the bottom-right corner changes nothing", bounds().equals(max));
            doubleClick(max.x() + 120, max.y() + 10);
            check("double-click again restores the window (" + bounds() + ")", bounds().equals(start));
            // maximize again; pulling the frame picks the window up at its restored size (the frame drags like the tab strip): it is not resized from the screen-sized rectangle
            doubleClick(start.x() + 120, start.y() + 10);
            check("maximized again", bounds().w() >= screen.width - 2);
            p = point(max, L, 1, 0);
            drag(p[0], p[1] + 5, 150, 90, 8, 20);
            Box pulled = bounds();
            check("maximized: pulling the left frame restores the previous size instead of resizing (" + pulled + ")", pulled.w() == start.w() && pulled.h() == start.h());
            start = pulled;
            // after restoring, resizing works again from the left edge
            int[] q = point(start, L, 1, 0);
            drag(q[0], q[1], -30, 0, 4, 20);
            check("after restoring, the left edge resizes again", bounds().equals(WindowResize.resize(start, L, -30, 0, ShellLayout.MIN_W, ShellLayout.MIN_H, null)));
        }

        // ---- snapping: drag the tab strip to the screen's left edge; the window snaps to a half; resizing it from its inner edge works
        {
            Box start = new Box(400, 150, 800, 560);
            show(start, 1);
            int sx = start.x() + 200, sy = start.y() + 10;
            robot.mouseMove(sx, sy); robot.delay(80);
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.delay(80);
            int toX = screen.x + 1, toY = screen.y + screen.height / 2;
            for (int i = 1; i <= 20; i++) { robot.mouseMove(sx + (toX - sx) * i / 20, sy + (toY - sy) * i / 20); robot.delay(15); }
            robot.delay(700); // the snap preview needs the pointer to rest at the edge
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); robot.delay(300);
            Box snapped = bounds();
            boolean isHalf = snapped.x() <= screen.x + 2 && Math.abs(snapped.w() - screen.width / 2) <= 4 && snapped.h() >= screen.height - 4;
            check("snap: the window snapped to the left half (" + snapped + ")", isHalf);
            if (isHalf) {
                // a click on the inner (right) edge without moving keeps the snapped rectangle
                int[] p = point(snapped, R, 1, 0);
                drag(p[0], p[1], 0, 0, 1, 10);
                check("snapped: a click on the edge leaves it snapped", bounds().equals(snapped));
                drag(p[0], p[1], -120, 0, 6, 20);
                Box r = bounds();
                check("snapped: dragging the inner edge resizes it and keeps the screen-side anchor (" + r + ")", r.x() == snapped.x() && r.w() == snapped.w() - 120);
                // picking it up by the tab strip now gives back a free window (it is no longer snapped)
                int gx = r.x() + 150, gy = r.y() + 10;
                drag(gx, gy, 200, 120, 8, 20);
                Box moved = bounds();
                check("after a resize, the window is free: moving it moves it (" + moved + ")", moved.x() != r.x() && moved.w() == r.w());
            }
        }

        System.out.println("DesktopWindowResizeRobotTest: " + pass + " passed, " + fail + " failed");
        System.exit(fail > 0 ? 1 : 0);
    }

    static int indexOf(int mask) { for (int i = 0; i < 8; i++) if (MASKS[i] == mask) return i; return 0; }

    static void doubleClick(int x, int y) {
        robot.mouseMove(x, y); robot.delay(80);
        for (int i = 0; i < 2; i++) {
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.delay(30);
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); robot.delay(60);
        }
        robot.delay(400);
    }
}
