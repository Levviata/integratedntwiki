import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.WindowResize;
import com.levviata.integratedntwiki.shell.desktop.Box;
import java.util.Random;

/**
 * Resizing from all four edges and all four corners, for both windows (the Minecraft-drawn shell uses ShellLayout.hit + WindowResize.resize
 * in shell units, the desktop window WindowResize.edges + WindowResize.resize in pixels). Pure logic: hit-testing with corner priority,
 * the opposite edge staying put, minimum sizes in every direction, no jump or inversion at the minimum, the screen bounds, repeated and
 * rapid dragging (the result only depends on where the pointer is, never on how it got there), cursor shapes, the maximized and
 * snapped cases, and that the content rectangle and the pointer mapping follow the window.
 */
public class WindowResizeSelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    static final int L = WindowResize.LEFT, T = WindowResize.TOP, R = WindowResize.RIGHT, B = WindowResize.BOTTOM;
    static final int MIN_W = ShellLayout.MIN_W, MIN_H = ShellLayout.MIN_H;
    static final int[] MASKS = {L, T, R, B, L | T, R | T, L | B, R | B};
    static final String[] NAMES = {"left", "top", "right", "bottom", "top-left", "top-right", "bottom-left", "bottom-right"};

    public static void main(String[] a) {
        hitTest();
        layoutHitTest();
        anchoring();
        minimums();
        noJumpAtMinimum();
        bounds();
        randomWalks();
        cursors();
        maximizedAndSnapped();
        wideStrip();
        geometryFollows();
        System.out.println("WindowResizeSelfTest: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }

    // ---- hit-testing

    static void hitTest() {
        int x = 100, y = 50, w = 400, h = 300, band = 3, arm = 9;
        // one probe per region (a point in the middle of the edge / right in the corner)
        int[][] probe = {
            {x + 1, y + h / 2}, {x + w / 2, y + 1}, {x + w - 2, y + h / 2}, {x + w / 2, y + h - 2},
            {x + 1, y + 1}, {x + w - 2, y + 1}, {x + 1, y + h - 2}, {x + w - 2, y + h - 2}};
        for (int i = 0; i < 8; i++) {
            check("edges: " + NAMES[i], WindowResize.edges(probe[i][0], probe[i][1], x, y, w, h, band, arm) == MASKS[i]);
        }
        check("edges: inside is none", WindowResize.edges(x + w / 2, y + h / 2, x, y, w, h, band, arm) == 0);
        check("edges: just inside the band is none", WindowResize.edges(x + band, y + h / 2, x, y, w, h, band, arm) == 0);
        check("edges: outside left", WindowResize.edges(x - 1, y + h / 2, x, y, w, h, band, arm) == 0);
        check("edges: outside right (exclusive)", WindowResize.edges(x + w, y + h / 2, x, y, w, h, band, arm) == 0);
        check("edges: outside top", WindowResize.edges(x + w / 2, y - 1, x, y, w, h, band, arm) == 0);
        check("edges: outside bottom (exclusive)", WindowResize.edges(x + w / 2, y + h, x, y, w, h, band, arm) == 0);
        check("edges: empty window", WindowResize.edges(0, 0, 0, 0, 0, 0, band, arm) == 0);
        // corner priority: along the frame within the arm of the corner is the corner, farther is the plain edge
        check("corner arm along the top edge", WindowResize.edges(x + arm - 1, y + 1, x, y, w, h, band, arm) == (L | T));
        check("beyond the arm along the top edge is the edge", WindowResize.edges(x + arm, y + 1, x, y, w, h, band, arm) == T);
        check("corner arm along the left edge", WindowResize.edges(x + 1, y + arm - 1, x, y, w, h, band, arm) == (L | T));
        check("beyond the arm along the left edge", WindowResize.edges(x + 1, y + arm, x, y, w, h, band, arm) == L);
        check("corner arm along the bottom edge (right)", WindowResize.edges(x + w - arm, y + h - 1, x, y, w, h, band, arm) == (R | B));
        check("corner arm along the right edge (top)", WindowResize.edges(x + w - 1, y + arm - 1, x, y, w, h, band, arm) == (R | T));
        check("corner arm along the bottom edge (left)", WindowResize.edges(x + arm - 1, y + h - 1, x, y, w, h, band, arm) == (L | B));
        // the interior next to the arm is not the corner: the arm only extends along the frame
        check("inside the arm but off the frame is none", WindowResize.edges(x + arm - 1, y + band, x, y, w, h, band, arm) == 0);
        // exhaustive: every pixel of the frame maps to one of the 8 regions and never two opposite edges
        boolean sane = true;
        for (int py = y; py < y + h; py++) {
            for (int px = x; px < x + w; px++) {
                int m = WindowResize.edges(px, py, x, y, w, h, band, arm);
                boolean frame = px < x + band || px >= x + w - band || py < y + band || py >= y + h - band;
                if (frame != (m != 0)) sane = false;
                if ((m & L) != 0 && (m & R) != 0) sane = false;
                if ((m & T) != 0 && (m & B) != 0) sane = false;
            }
        }
        check("every frame pixel resizes, no pixel inside does, never opposite edges", sane);
        // a window narrower than two grab frames: the nearer edge wins
        check("narrow window: nearer edge", WindowResize.edges(x + 1, y + 20, x, y, 4, 100, 3, 9) == L && WindowResize.edges(x + 2, y + 20, x, y, 4, 100, 3, 9) == R);
        // the pixel grab frame of the desktop window grows with the shell size but is never thinner than its minimum
        for (int unit = 1; unit <= 8; unit++) {
            int bandPx = Math.max(5, ShellLayout.FRAME * unit), armPx = Math.max(ShellLayout.CORNER * unit, 2 * bandPx);
            int ww = ShellLayout.MIN_W * unit, hh = ShellLayout.MIN_H * unit;
            check("desktop unit " + unit + ": left", WindowResize.edges(0, hh / 2, 0, 0, ww, hh, bandPx, armPx) == L);
            check("desktop unit " + unit + ": top", WindowResize.edges(ww / 2, 0, 0, 0, ww, hh, bandPx, armPx) == T);
            check("desktop unit " + unit + ": bottom-right", WindowResize.edges(ww - 1, hh - 1, 0, 0, ww, hh, bandPx, armPx) == (R | B));
            check("desktop unit " + unit + ": top-left", WindowResize.edges(0, 0, 0, 0, ww, hh, bandPx, armPx) == (L | T));
            check("desktop unit " + unit + ": the band is at least 5 px", WindowResize.edges(4, hh / 2, 0, 0, ww, hh, bandPx, armPx) == L);
            check("desktop unit " + unit + ": the middle of the window is not a resize", WindowResize.edges(ww / 2, hh / 2, 0, 0, ww, hh, bandPx, armPx) == 0);
        }
    }

    /** The Minecraft-drawn shell's own hit-test (ShellLayout.hit): the eight regions, and that no control lost its click. */
    static void layoutHitTest() {
        ShellLayout lay = new ShellLayout(40, 30, 500, 300, 3);
        int x = 40, y = 30, w = 500, h = 300, f = ShellLayout.FRAME;
        Part[] expect = {Part.EDGE_LEFT, Part.EDGE_TOP, Part.EDGE_RIGHT, Part.EDGE_BOTTOM,
            Part.CORNER_TOP_LEFT, Part.CORNER_TOP_RIGHT, Part.CORNER_BOTTOM_LEFT, Part.CORNER};
        int[][] probe = {
            {x, y + h / 2}, {x + 200, y}, {x + w - 1, y + h / 2}, {x + 200, y + h - 1},
            {x, y}, {x + w - 1, y}, {x, y + h - 1}, {x + w - 1, y + h - 1}};
        for (int i = 0; i < 8; i++) {
            Hit hit = lay.hit(probe[i][0], probe[i][1], 0);
            check("layout hit: " + NAMES[i], hit.part() == expect[i]);
            check("layout hit: " + NAMES[i] + " edge set", hit.part().resizeEdges() == MASKS[i]);
            check("layout hit: " + NAMES[i] + " round trip", Part.ofEdges(MASKS[i]) == expect[i]);
            check("layout resizeEdges: " + NAMES[i], lay.resizeEdges(probe[i][0], probe[i][1]) == MASKS[i]);
        }
        check("bottom-right is still Part.CORNER (the original region)", lay.hit(x + w - 2, y + h - 2, 0).part() == Part.CORNER);
        check("the original right edge is still EDGE_RIGHT", lay.hit(x + w - 2, y + 100, 0).part() == Part.EDGE_RIGHT);
        check("the original bottom edge is still EDGE_BOTTOM", lay.hit(x + 200, y + h - 2, 0).part() == Part.EDGE_BOTTOM);
        check("non-resize parts do not resize", Part.CONTENT.resizeEdges() == 0 && Part.DRAG.resizeEdges() == 0 && !Part.TAB.isResize() && Part.CORNER_TOP_LEFT.isResize());
        // controls keep their clicks (the frame is the outer 3 units; the tab bar buttons start inside it)
        check("close button centre", lay.hit(lay.closeButton().x() + 10, lay.closeButton().y() + 10, 0).part() == Part.CLOSE);
        check("maximize button centre", lay.hit(lay.maximizeButton().x() + 10, lay.maximizeButton().y() + 10, 0).part() == Part.MAXIMIZE);
        check("minimize button centre", lay.hit(lay.minimizeButton().x() + 10, lay.minimizeButton().y() + 10, 0).part() == Part.MINIMIZE);
        check("first tab centre", lay.hit(lay.tab(0).x() + 20, lay.tab(0).y() + 8, 0).part() == Part.TAB);
        check("new tab button", lay.hit(lay.newTabButton().x() + 4, lay.newTabButton().y() + 4, 0).part() == Part.NEW_TAB);
        check("back button", lay.hit(lay.back().x() + 4, lay.back().y() + 4, 0).part() == Part.BACK);
        check("page content", lay.hit(lay.content().x() + 50, lay.content().y() + 50, 0).part() == Part.CONTENT);
        ShellLayout one = new ShellLayout(x, y, w, h, 1);
        check("empty tab strip still drags the window", one.hit(one.minimizeButton().x() - 5, one.tabBar().y() + 10, 0).part() == Part.DRAG);
        check("the content starts inside the frame", lay.content().x() == x + f && lay.content().right() == x + w - f && lay.content().bottom() == y + h - f);
        // every resize region reaches only frame pixels: the content, tabs and toolbar buttons are never inside it
        boolean clean = true;
        for (int py = y; py < y + h; py++) {
            for (int px = x; px < x + w; px++) {
                Part p = lay.hit(px, py, 0).part();
                if (p.isResize() && lay.content().contains(px, py)) clean = false;
                if (p.isResize() != (lay.resizeEdges(px, py) != 0)) clean = false;
            }
        }
        check("resize parts and resizeEdges agree everywhere and never cover the page", clean);
        // the top edge reaches into the first rows of the tab bar only (the tabs themselves start below it)
        check("a tab's top row is not stolen", lay.hit(lay.tab(0).x() + 20, lay.tab(0).y(), 0).part() == Part.TAB);
        check("outside the window is none", lay.hit(x - 1, y + 10, 0) == Hit.NONE || lay.hit(x - 1, y + 10, 0).part() == Part.NONE);
    }

    // ---- the geometry

    static void anchoring() {
        Box s = new Box(200, 150, 500, 320);
        int[][] deltas = {{25, -17}, {-60, 40}, {90, 90}, {-90, -90}, {0, 33}, {41, 0}};
        for (int i = 0; i < 8; i++) {
            int m = MASKS[i];
            for (int[] d : deltas) {
                Box r = WindowResize.resize(s, m, d[0], d[1], MIN_W, MIN_H, null);
                String tag = NAMES[i] + " (" + d[0] + "," + d[1] + "): ";
                if ((m & L) == 0) check(tag + "left edge stays", r.x() == s.x());
                if ((m & R) == 0) check(tag + "right edge stays", r.right() == s.right());
                if ((m & T) == 0) check(tag + "top edge stays", r.y() == s.y());
                if ((m & B) == 0) check(tag + "bottom edge stays", r.bottom() == s.bottom());
                if ((m & L) != 0) check(tag + "left edge follows the pointer", r.x() == s.x() + d[0]);
                if ((m & R) != 0) check(tag + "right edge follows the pointer", r.right() == s.right() + d[0]);
                if ((m & T) != 0) check(tag + "top edge follows the pointer", r.y() == s.y() + d[1]);
                if ((m & B) != 0) check(tag + "bottom edge follows the pointer", r.bottom() == s.bottom() + d[1]);
            }
        }
        // the four anchored corners named in the requirements
        Box tl = WindowResize.resize(s, L | T, -30, -20, MIN_W, MIN_H, null);
        check("top-left drag keeps the bottom-right corner", tl.right() == s.right() && tl.bottom() == s.bottom());
        Box tr = WindowResize.resize(s, R | T, 30, -20, MIN_W, MIN_H, null);
        check("top-right drag keeps the bottom-left corner", tr.x() == s.x() && tr.bottom() == s.bottom());
        Box bl = WindowResize.resize(s, L | B, -30, 20, MIN_W, MIN_H, null);
        check("bottom-left drag keeps the top-right corner", bl.right() == s.right() && bl.y() == s.y());
        Box br = WindowResize.resize(s, R | B, 30, 20, MIN_W, MIN_H, null);
        check("bottom-right drag keeps the top-left corner", br.x() == s.x() && br.y() == s.y());
        check("no movement is no change", WindowResize.resize(s, L | T, 0, 0, MIN_W, MIN_H, null).equals(s));
        check("no edge is no change", WindowResize.resize(s, 0, 50, 50, MIN_W, MIN_H, null).equals(s));
    }

    static void minimums() {
        Box s = new Box(200, 150, 500, 320);
        for (int i = 0; i < 8; i++) {
            int m = MASKS[i];
            // drag far past the opposite edge, in the shrinking direction of each moved edge
            int dx = ((m & L) != 0 ? 5000 : 0) + ((m & R) != 0 ? -5000 : 0);
            int dy = ((m & T) != 0 ? 5000 : 0) + ((m & B) != 0 ? -5000 : 0);
            Box r = WindowResize.resize(s, m, dx, dy, MIN_W, MIN_H, null);
            String tag = NAMES[i] + " dragged far past the opposite edge: ";
            if ((m & (L | R)) != 0) check(tag + "width is the minimum", r.w() == MIN_W);
            else check(tag + "width untouched", r.w() == s.w());
            if ((m & (T | B)) != 0) check(tag + "height is the minimum", r.h() == MIN_H);
            else check(tag + "height untouched", r.h() == s.h());
            check(tag + "not inverted", r.w() > 0 && r.h() > 0);
            // the anchored edges did not move
            if ((m & L) != 0) check(tag + "right anchor kept", r.right() == s.right());
            if ((m & R) != 0) check(tag + "left anchor kept", r.x() == s.x());
            if ((m & T) != 0) check(tag + "bottom anchor kept", r.bottom() == s.bottom());
            if ((m & B) != 0) check(tag + "top anchor kept", r.y() == s.y());
        }
        // exactly at and one past the minimum
        Box atMin = WindowResize.resize(s, R, MIN_W - s.w(), 0, MIN_W, MIN_H, null);
        check("exactly the minimum width is allowed", atMin.w() == MIN_W);
        check("one below the minimum is held at the minimum", WindowResize.resize(s, R, MIN_W - s.w() - 1, 0, MIN_W, MIN_H, null).w() == MIN_W);
        check("one above the minimum is exact", WindowResize.resize(s, R, MIN_W - s.w() + 1, 0, MIN_W, MIN_H, null).w() == MIN_W + 1);
        Box leftMin = WindowResize.resize(s, L, s.w() - MIN_W + 7, 0, MIN_W, MIN_H, null);
        check("left edge stops at right - min", leftMin.x() == s.right() - MIN_W && leftMin.right() == s.right());
        // a window already below the minimum is not resized on the axis the drag does not touch
        Box small = new Box(10, 10, 100, 60);
        Box r = WindowResize.resize(small, R, 5, 0, MIN_W, MIN_H, null);
        check("width brought up to the minimum, height left alone", r.w() == MIN_W && r.h() == 60);
        // the desktop window works in pixels with the minimum scaled by the shell size
        for (int unit = 1; unit <= 8; unit++) {
            Box d = new Box(100, 100, 2000, 1500);
            Box q = WindowResize.resize(d, L | T, 9000, 9000, MIN_W * unit, MIN_H * unit, null);
            check("desktop unit " + unit + ": minimum " + MIN_W * unit + "x" + MIN_H * unit, q.w() == MIN_W * unit && q.h() == MIN_H * unit && q.right() == d.right() && q.bottom() == d.bottom());
        }
        // a zero / negative minimum is treated as 1: never a zero-size window
        check("zero minimum is clamped to 1", WindowResize.resize(s, R, -9999, 0, 0, 0, null).w() == 1);
    }

    /** Reaching the minimum and going on must not make the window jump: it stays still, then follows again from where the pointer is. */
    static void noJumpAtMinimum() {
        Box s = new Box(300, 200, 500, 320);
        for (int i = 0; i < 8; i++) {
            int m = MASKS[i];
            int sx = ((m & L) != 0 ? 1 : 0) - ((m & R) != 0 ? 1 : 0);  // +1: dragging right shrinks
            int sy = ((m & T) != 0 ? 1 : 0) - ((m & B) != 0 ? 1 : 0);
            Box prev = null;
            boolean still = true, monotone = true;
            int firstMinStep = -1;
            for (int step = 0; step <= 1000; step++) {
                Box r = WindowResize.resize(s, m, sx * step, sy * step, MIN_W, MIN_H, null);
                if (prev != null) {
                    // per step, an edge moves by at most one unit: no jump
                    if (Math.abs(r.x() - prev.x()) > 1 || Math.abs(r.y() - prev.y()) > 1 || Math.abs(r.right() - prev.right()) > 1 || Math.abs(r.bottom() - prev.bottom()) > 1) still = false;
                    if (r.w() > prev.w() || r.h() > prev.h()) monotone = false;
                }
                boolean atMin = ((m & (L | R)) == 0 || r.w() == MIN_W) && ((m & (T | B)) == 0 || r.h() == MIN_H);
                if (atMin && firstMinStep < 0) firstMinStep = step;
                prev = r;
            }
            check(NAMES[i] + ": no jump in 1000 one-unit steps past the minimum", still);
            check(NAMES[i] + ": shrinking never grows", monotone);
            check(NAMES[i] + ": reaches the minimum", firstMinStep > 0);
            // then back out the other way: the window grows again from where it stopped (the pointer), not from a stale position
            Box atMax = WindowResize.resize(s, m, sx * 1000, sy * 1000, MIN_W, MIN_H, null);
            Box back = WindowResize.resize(s, m, sx * 1000 - sx * 5, sy * 1000 - sy * 5, MIN_W, MIN_H, null);
            check(NAMES[i] + ": pointer back 5 beyond the minimum point changes nothing yet or at most 5", Math.abs(back.w() - atMax.w()) <= 5 && Math.abs(back.h() - atMax.h()) <= 5);
        }
    }

    static void bounds() {
        Box screen = new Box(0, 0, 1000, 700);
        Box s = new Box(100, 80, 400, 300);
        check("left edge stops at the screen", WindowResize.resize(s, L, -500, 0, MIN_W, MIN_H, screen).x() == 0);
        check("top edge stops at the screen", WindowResize.resize(s, T, 0, -500, MIN_W, MIN_H, screen).y() == 0);
        check("right edge stops at the screen", WindowResize.resize(s, R, 5000, 0, MIN_W, MIN_H, screen).right() == 1000);
        check("bottom edge stops at the screen", WindowResize.resize(s, B, 0, 5000, MIN_W, MIN_H, screen).bottom() == 700);
        Box all = WindowResize.resize(s, L | T, -500, -500, MIN_W, MIN_H, screen);
        check("top-left against the screen keeps the bottom-right anchor", all.x() == 0 && all.y() == 0 && all.right() == s.right() && all.bottom() == s.bottom());
        Box rb = WindowResize.resize(s, R | B, 5000, 5000, MIN_W, MIN_H, screen);
        check("bottom-right against the screen keeps the top-left anchor", rb.x() == s.x() && rb.y() == s.y() && rb.right() == 1000 && rb.bottom() == 700);
        check("bounds do not block shrinking", WindowResize.resize(s, R, -50, 0, MIN_W, MIN_H, screen).w() == 350);
        Box monitor2 = new Box(1000, 0, 800, 600);
        check("a second monitor's bounds work the same", WindowResize.resize(new Box(1100, 50, 400, 300), L, -500, 0, MIN_W, MIN_H, monitor2).x() == 1000);
    }

    /** Rapid, back-and-forth dragging: invariants hold at every step and the result depends only on the pointer's displacement. */
    static void randomWalks() {
        Random rnd = new Random(20261027);
        Box screen = new Box(0, 0, 1920, 1080);
        boolean invariants = true, pathIndependent = true;
        for (int round = 0; round < 400; round++) {
            int sw = MIN_W + rnd.nextInt(900), sh = MIN_H + rnd.nextInt(500); // a window that lies inside the screen, as every real one does
            Box s = new Box(rnd.nextInt(1920 - sw + 1), rnd.nextInt(1080 - sh + 1), sw, sh);
            int m = MASKS[rnd.nextInt(8)];
            int dx = 0, dy = 0;
            for (int step = 0; step < 200; step++) {
                dx += rnd.nextInt(121) - 60;
                dy += rnd.nextInt(121) - 60;
                Box r = WindowResize.resize(s, m, dx, dy, MIN_W, MIN_H, screen);
                if (r.w() < MIN_W || r.h() < MIN_H) invariants = false;
                if (r.x() < 0 || r.y() < 0 || r.right() > screen.right() || r.bottom() > screen.bottom()) invariants = false;
                if ((m & L) == 0 && (m & R) == 0 && (r.x() != s.x() || r.w() != s.w())) invariants = false;
                if ((m & T) == 0 && (m & B) == 0 && (r.y() != s.y() || r.h() != s.h())) invariants = false;
                if ((m & L) == 0 && r.x() != s.x()) invariants = false;
                if ((m & R) == 0 && r.right() != s.right()) invariants = false;
                if ((m & T) == 0 && r.y() != s.y()) invariants = false;
                if ((m & B) == 0 && r.bottom() != s.bottom()) invariants = false;
                // stateless: the same displacement always gives the same box
                if (!r.equals(WindowResize.resize(s, m, dx, dy, MIN_W, MIN_H, screen))) pathIndependent = false;
            }
            // returning the pointer to where it started returns the window to where it started
            if (!WindowResize.resize(s, m, 0, 0, MIN_W, MIN_H, screen).equals(s)) pathIndependent = false;
        }
        check("400 random drags x 200 moves: size, bounds and anchors hold at every step", invariants);
        check("400 random drags: result depends only on the pointer, and returning to the start restores the window", pathIndependent);
        // a drag followed by a different-edge drag from the new window (repeated resizing in both directions)
        Box cur = new Box(300, 200, 600, 400);
        for (int i = 0; i < 100; i++) {
            int m = MASKS[i % 8];
            int sign = (i % 2 == 0) ? 1 : -1;
            Box next = WindowResize.resize(cur, m, 13 * sign, 7 * sign, MIN_W, MIN_H, screen);
            if (next.w() < MIN_W || next.h() < MIN_H) { invariants = false; break; }
            cur = next;
        }
        check("100 successive resizes from alternating edges stay valid", cur.w() >= MIN_W && cur.h() >= MIN_H && cur.x() >= 0 && cur.y() >= 0);
    }

    static void cursors() {
        check("none -> default", WindowResize.shape(0) == WindowResize.Shape.DEFAULT);
        check("left -> horizontal", WindowResize.shape(L) == WindowResize.Shape.HORIZONTAL);
        check("right -> horizontal", WindowResize.shape(R) == WindowResize.Shape.HORIZONTAL);
        check("top -> vertical", WindowResize.shape(T) == WindowResize.Shape.VERTICAL);
        check("bottom -> vertical", WindowResize.shape(B) == WindowResize.Shape.VERTICAL);
        check("top-left -> NW-SE diagonal", WindowResize.shape(L | T) == WindowResize.Shape.DIAGONAL_NW_SE);
        check("bottom-right -> NW-SE diagonal", WindowResize.shape(R | B) == WindowResize.Shape.DIAGONAL_NW_SE);
        check("top-right -> NE-SW diagonal", WindowResize.shape(R | T) == WindowResize.Shape.DIAGONAL_NE_SW);
        check("bottom-left -> NE-SW diagonal", WindowResize.shape(L | B) == WindowResize.Shape.DIAGONAL_NE_SW);
        // hovering a layout gives the shape through its parts
        ShellLayout lay = new ShellLayout(0, 0, 500, 300, 1);
        check("hover left edge -> horizontal", WindowResize.shape(lay.resizeEdges(0, 150)) == WindowResize.Shape.HORIZONTAL);
        check("hover top edge -> vertical", WindowResize.shape(lay.resizeEdges(250, 0)) == WindowResize.Shape.VERTICAL);
        check("hover top-right -> NE-SW", WindowResize.shape(lay.resizeEdges(499, 0)) == WindowResize.Shape.DIAGONAL_NE_SW);
        check("hover the page -> default", WindowResize.shape(lay.resizeEdges(250, 150)) == WindowResize.Shape.DEFAULT);
    }

    static void maximizedAndSnapped() {
        ShellLayout max = new ShellLayout(0, 0, 1920, 1080, 2).withResizable(false);
        check("maximized: left edge is not a resize", !max.hit(0, 500, 0).part().isResize());
        check("maximized: top edge is not a resize", !max.hit(900, 0, 0).part().isResize());
        check("maximized: bottom-right is not a resize", !max.hit(1919, 1079, 0).part().isResize());
        check("maximized: resizeEdges is none everywhere on the frame", max.resizeEdges(0, 0) == 0 && max.resizeEdges(1919, 1079) == 0);
        check("maximized: the top-right pixel above the close button is the close button", max.hit(max.closeButton().x() + 5, 1, 0).part() == Part.CLOSE);
        check("maximized: the frame drags the window (like the empty tab strip)", max.hit(0, 500, 0).part() == Part.DRAG);
        check("withResizable(true) is the default", new ShellLayout(0, 0, 500, 300, 1).hit(0, 100, 0).part() == Part.EDGE_LEFT);
        // a snapped window (half the screen) resized from its inner edge: the opposite side of the screen stays put
        Box snappedLeft = new Box(0, 0, 960, 1080);
        Box r = WindowResize.resize(snappedLeft, R, -200, 0, MIN_W, MIN_H, new Box(0, 0, 1920, 1080));
        check("snapped left half: right edge resizes, left stays on the screen edge", r.x() == 0 && r.w() == 760 && r.h() == 1080);
        Box snappedRight = new Box(960, 0, 960, 1080);
        Box r2 = WindowResize.resize(snappedRight, L, 200, 0, MIN_W, MIN_H, new Box(0, 0, 1920, 1080));
        check("snapped right half: left edge resizes, right stays on the screen edge", r2.x() == 1160 && r2.right() == 1920);
        // a plain click on the frame (no movement) changes nothing, so a snapped window stays snapped
        check("click without movement: unchanged", WindowResize.resize(snappedLeft, R, 0, 0, MIN_W, MIN_H, new Box(0, 0, 1920, 1080)).equals(snappedLeft));
    }

    /** The configurable resize strip (resizeGrabSize): wider than the frame, over the page and the empty tab strip, never over a control. */
    static void wideStrip() {
        check("units: 8 px at 1 px/unit", WindowResize.units(8, 1) == 8);
        check("units: 8 px at 3 px/unit rounds up", WindowResize.units(8, 3) == 3);
        check("units: exact", WindowResize.units(9, 3) == 3);
        check("units: never negative or divide by zero", WindowResize.units(-5, 0) == 0 && WindowResize.units(5, 0) == 5);
        check("grab limits", WindowResize.MIN_GRAB >= 2 && WindowResize.DEFAULT_GRAB > ShellLayout.FRAME && WindowResize.MAX_GRAB >= WindowResize.DEFAULT_GRAB);
        int x = 40, y = 30, w = 600, h = 360, g = 10;
        ShellLayout lay = new ShellLayout(x, y, w, h, 1).withGrab(g);
        ShellLayout narrow = new ShellLayout(x, y, w, h, 1);
        // the page edge: inside the strip but beyond the frame
        int midY = y + h / 2;
        check("wide: left strip over the page resizes", lay.hit(x + g - 1, midY, 0).part() == Part.EDGE_LEFT);
        check("wide: just beyond the strip is the page", lay.hit(x + g, midY, 0).part() == Part.CONTENT);
        check("wide: right strip", lay.hit(x + w - g, midY, 0).part() == Part.EDGE_RIGHT);
        check("wide: bottom strip", lay.hit(x + w / 2, y + h - g, 0).part() == Part.EDGE_BOTTOM);
        check("narrow layout: the same point is the page", narrow.hit(x + g - 1, midY, 0).part() == Part.CONTENT);
        check("wide: bottom-left corner along the strip", lay.hit(x + 2, y + h - 2, 0).part() == Part.CORNER_BOTTOM_LEFT);
        check("wide: bottom-right corner reaches 2x the strip along the edge", lay.hit(x + w - 2 * g + 1, y + h - 2, 0).part() == Part.CORNER);
        check("wide: its edges agree", lay.grabEdges(x + g - 1, midY) == WindowResize.LEFT);
        // controls keep their clicks under a wide strip
        check("wide: first tab still a tab (its top row)", lay.hit(lay.tab(0).x() + 20, lay.tab(0).y(), 0).part() == Part.TAB);
        check("wide: close button still the close button", lay.hit(lay.closeButton().x() + 10, lay.closeButton().y() + 3, 0).part() == Part.CLOSE);
        check("wide: back button still back", lay.hit(lay.back().x() + 2, lay.back().y() + 2, 0).part() == Part.BACK);
        check("wide: new-tab button still new tab", lay.hit(lay.newTabButton().x() + 2, lay.newTabButton().y() + 2, 0).part() == Part.NEW_TAB);
        // the empty tab strip: its top rows resize (the top edge), below them it drags
        ShellLayout one = new ShellLayout(x, y, w, h, 1).withGrab(g);
        int emptyX = one.minimizeButton().x() - 8;
        check("wide: the empty tab strip's top rows resize", one.hit(emptyX, y + g - 1, 0).part() == Part.EDGE_TOP);
        check("wide: below the strip it still drags", one.hit(emptyX, y + g, 0).part() == Part.DRAG);
        // maximized and the minimum grab
        check("wide: maximized has no strip", lay.withResizable(false).hit(x + g - 1, midY, 0).part() == Part.CONTENT);
        check("grab below the frame is the frame", new ShellLayout(x, y, w, h, 1).withGrab(1).hit(x + ShellLayout.FRAME, midY, 0).part() == Part.CONTENT);
        check("withGrab and withResizable keep each other", lay.withResizable(true).hit(x + g - 1, midY, 0).part() == Part.EDGE_LEFT);
        // an open panel over the page's edge beats the strip (the key map is inset by KEYS_MARGIN, the zoom menu hangs below the toolbar)
        boolean panelWins = true;
        ShellLayout.Rect zm = lay.zoomMenu();
        if (lay.hit(zm.x() + 3, zm.y() + 3, 0, false, true, false).part().isResize()) panelWins = false;
        check("wide: an open zoom menu is not taken by the strip", panelWins);
        // exhaustive: with any grab the strip never covers a control and a resize part always agrees with the geometry
        boolean clean = true;
        for (int grab = 3; grab <= 32; grab += 3) {
            ShellLayout l = new ShellLayout(x, y, w, h, 2).withGrab(grab);
            for (int py = y; py < y + h; py++) {
                for (int px = x; px < x + w; px++) {
                    Part p = l.hit(px, py, 0).part();
                    if (p.isResize() && p.resizeEdges() != l.grabEdges(px, py)) clean = false;
                    if (p.isResize() && !(px < x + grab || px >= x + w - grab || py < y + grab || py >= y + h - grab || l.resizeEdges(px, py) != 0 && false)) {
                        // a corner arm may reach along the edge but only inside the strip
                        clean = false;
                    }
                }
            }
        }
        check("every strip pixel for grabs 3..32 is a consistent resize part, none lies inside the window", clean);
    }

    /** The content rectangle (the page's viewport and the pointer mapping origin) follows the window through every resize. */
    static void geometryFollows() {
        Box s = new Box(120, 90, 640, 400);
        boolean ok = true;
        Random rnd = new Random(7);
        for (int i = 0; i < 500; i++) {
            int m = MASKS[rnd.nextInt(8)];
            Box w = WindowResize.resize(s, m, rnd.nextInt(801) - 400, rnd.nextInt(801) - 400, MIN_W, MIN_H, new Box(0, 0, 1920, 1080));
            ShellLayout lay = new ShellLayout(w.x(), w.y(), w.w(), w.h(), 3);
            ShellLayout.Rect c = lay.content();
            int top = ShellLayout.FRAME_TOP + ShellLayout.TAB_BAR + ShellLayout.TOOLBAR;
            if (c.x() != w.x() + ShellLayout.FRAME || c.y() != w.y() + top) ok = false;
            if (c.w() != w.w() - 2 * ShellLayout.FRAME || c.h() != w.h() - top - ShellLayout.FRAME) ok = false;
            if (c.w() <= 0 || c.h() <= 0) ok = false;
            // the page pixel under a pointer is (pointer - content origin) * unit: the origin moves with a left / top resize and not with right / bottom
            int pointerX = w.x() + w.w() / 2, pointerY = w.y() + w.h() / 2;
            if (!lay.content().contains(pointerX, pointerY)) ok = false;
            if (lay.hit(pointerX, pointerY, 0).part() != Part.CONTENT) ok = false;
            // the window buttons stay glued to the right edge, the tabs to the left
            if (lay.closeButton().right() != w.right() - ShellLayout.FRAME) ok = false;
            if (lay.tab(0).x() < w.x() + ShellLayout.FRAME) ok = false;
        }
        check("500 random resizes: content, centre hit, buttons and tabs follow the window", ok);
        // the content origin moves exactly with a left / top resize
        ShellLayout before = new ShellLayout(s.x(), s.y(), s.w(), s.h(), 1);
        Box moved = WindowResize.resize(s, L | T, 33, 21, MIN_W, MIN_H, null);
        ShellLayout after = new ShellLayout(moved.x(), moved.y(), moved.w(), moved.h(), 1);
        check("left/top resize moves the content origin by the drag", after.content().x() - before.content().x() == 33 && after.content().y() - before.content().y() == 21);
        check("left/top resize keeps the content's far corner", after.content().right() == before.content().right() && after.content().bottom() == before.content().bottom());
        Box grown = WindowResize.resize(s, R | B, 33, 21, MIN_W, MIN_H, null);
        ShellLayout g = new ShellLayout(grown.x(), grown.y(), grown.w(), grown.h(), 1);
        check("right/bottom resize keeps the content origin", g.content().x() == before.content().x() && g.content().y() == before.content().y());
        check("right/bottom resize grows the content by the drag", g.content().w() - before.content().w() == 33 && g.content().h() - before.content().h() == 21);
    }
}
