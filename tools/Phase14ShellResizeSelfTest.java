import com.levviata.integratedntwiki.shell.desktop.Box;
import com.levviata.integratedntwiki.shell.desktop.RepaintRegion;

/**
 * Regression checks for the popped-out desktop shell after Ctrl+wheel (shell size) changes: the repaint rectangle is given in shell
 * units, JComponent.repaint(x, y, w, h) wants pixels, so it must be scaled by the shell unit. Before the fix the unit-space numbers
 * went straight to repaint(), so at unit N only the top-left 1/N of the page refreshed. Pure logic.
 */
public class Phase14ShellResizeSelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    public static void main(String[] a) {
        for (int unit = 1; unit <= 8; unit++) {
            int cw = 800 * unit, ch = 600 * unit; // component size in pixels for an 800x600 unit-space window
            Box content = RepaintRegion.pixels(0, 40, 800, 560, unit, cw, ch);
            check("unit " + unit + ": content reaches the right edge", content.right() == cw);
            check("unit " + unit + ": content reaches the bottom edge", content.bottom() == ch);
            check("unit " + unit + ": content starts at or above its pixel top", content.y() <= 40 * unit && content.y() >= 39 * unit);
            check("unit " + unit + ": content starts at the left edge", content.x() == 0);
            // the old behaviour (unit numbers passed as pixels) covered only 1/unit of the width
            if (unit > 1) check("unit " + unit + ": old behaviour was smaller", 800 < content.w());
        }
        // an interior rectangle is fully covered, with slack for the image scaling
        Box in = RepaintRegion.pixels(10, 20, 100, 50, 4, 4000, 4000);
        check("interior: covers", in.x() <= 40 && in.y() <= 80 && in.right() >= 440 && in.bottom() >= 280);
        // clipped to the component, never negative, never outside
        Box clip = RepaintRegion.pixels(-5, -5, 50, 50, 3, 100, 100);
        check("clip: inside the component", clip.x() >= 0 && clip.y() >= 0 && clip.right() <= 100 && clip.bottom() <= 100);
        check("empty component: nothing to repaint", RepaintRegion.pixels(0, 0, 10, 10, 2, 0, 0).isEmpty());
        check("rect outside the component: nothing", RepaintRegion.pixels(500, 500, 10, 10, 2, 100, 100).isEmpty());
        check("unit below 1 is treated as 1", RepaintRegion.pixels(0, 0, 10, 10, 0, 100, 100).w() == 11);
        // growing and shrinking repeatedly gives the same answer for the same size (no state)
        Box first = RepaintRegion.pixels(0, 18, 300, 200, 5, 1500, 1000);
        for (int i = 0; i < 20; i++) { RepaintRegion.pixels(0, 18, 300, 200, 1 + i % 8, 3000, 2000); }
        check("stateless", first.equals(RepaintRegion.pixels(0, 18, 300, 200, 5, 1500, 1000)));
        // integer overflow safe
        check("huge values do not overflow", RepaintRegion.pixels(0, 0, Integer.MAX_VALUE / 2, 10, 8, 1000, 1000).right() == 1000);

        System.out.println("Phase14ShellResizeSelfTest: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
