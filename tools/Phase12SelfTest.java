import com.levviata.integratedntwiki.shell.ContextMenu;
import com.levviata.integratedntwiki.shell.IconGlyphs;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import com.levviata.integratedntwiki.shell.TabOrder;
import com.levviata.integratedntwiki.shell.UrlBarState;
import java.util.List;

/** Pure checks for phase 12: the desktop window's parity pieces (context menu geometry, tab drag order, shared icon data, URL bar rules). */
public class Phase12SelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    public static void main(String[] a) {
        menu();
        tabs();
        icons();
        urlBar();
        layout();
        System.out.println("phase 12: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }

    static void menu() {
        Rect box = ContextMenu.place(4, 80, 10, 20, 400, 300);
        check("menu opens where asked", box.x() == 10 && box.y() == 20);
        check("menu width is text plus sides", box.w() == 80 + 2 * ContextMenu.SIDE);
        check("menu height is rows plus margins", box.h() == 4 * ContextMenu.ITEM_H + 2 * ContextMenu.PAD_TOP);
        Rect edge = ContextMenu.place(4, 80, 395, 295, 400, 300);
        check("menu kept inside on the right", edge.right() <= 400 && edge.x() >= 0);
        check("menu kept inside at the bottom", edge.bottom() <= 300 && edge.y() >= 0);
        Rect big = ContextMenu.place(40, 500, 5, 5, 100, 100);
        check("menu bigger than the shell sits at the origin", big.x() == 0 && big.y() == 0);
        check("row 0 is just below the margin", ContextMenu.itemAt(box, 4, box.x() + 5, box.y() + ContextMenu.PAD_TOP) == 0);
        check("row 2 lies two rows down", ContextMenu.itemAt(box, 4, box.x() + 5, box.y() + ContextMenu.PAD_TOP + 2 * ContextMenu.ITEM_H + 1) == 2);
        check("the top margin is no row", ContextMenu.itemAt(box, 4, box.x() + 5, box.y()) == -1);
        check("below the last row is no row", ContextMenu.itemAt(box, 4, box.x() + 5, box.bottom() - 1) == -1);
        check("outside to the left is no row", ContextMenu.itemAt(box, 4, box.x() - 1, box.y() + 5) == -1);
        List<ContextMenu.Item> items = List.of(new ContextMenu.Item("Back", "", false), new ContextMenu.Item("Reload", "F5", true), ContextMenu.Item.separator());
        check("a disabled row is not choosable", !ContextMenu.choosable(items, 0));
        check("an enabled row is choosable", ContextMenu.choosable(items, 1));
        check("a separator is not choosable", !ContextMenu.choosable(items, 2));
        check("an index outside the menu is not choosable", !ContextMenu.choosable(items, 3) && !ContextMenu.choosable(items, -1));
        Rect row = ContextMenu.row(box, 1);
        check("row rect is inside the box", row.x() > box.x() && row.right() < box.right() && row.y() == box.y() + ContextMenu.PAD_TOP + ContextMenu.ITEM_H);
    }

    static void tabs() {
        check("slot under the first tab", TabOrder.slotAt(12, 10, 50, 4) == 0);
        check("slot under the third tab", TabOrder.slotAt(10 + 2 * 50 + 3, 10, 50, 4) == 2);
        check("left of the strip is the first slot", TabOrder.slotAt(-100, 10, 50, 4) == 0);
        check("right of the strip is the last slot", TabOrder.slotAt(9999, 10, 50, 4) == 3);
        check("no tabs: slot 0", TabOrder.slotAt(50, 10, 50, 0) == 0);
        check("an unpinned tab cannot enter the pinned group", TabOrder.clamp(false, 0, 2, 5) == 2);
        check("a pinned tab cannot leave the pinned group", TabOrder.clamp(true, 4, 2, 5) == 1);
        check("an unpinned tab moves freely after the pinned group", TabOrder.clamp(false, 4, 2, 5) == 4);
        check("with no pinned tabs the slot is kept", TabOrder.clamp(false, 3, 0, 5) == 3);
    }

    static void icons() {
        String[][] all = {IconGlyphs.CLOSE, IconGlyphs.MINIMIZE, IconGlyphs.PLUS, IconGlyphs.BACK, IconGlyphs.FORWARD, IconGlyphs.RELOAD, IconGlyphs.GLOBE,
                IconGlyphs.MINUS, IconGlyphs.ZOOM, IconGlyphs.CHEVRON_UP, IconGlyphs.CHEVRON_DOWN, IconGlyphs.MAXIMIZE, IconGlyphs.RESTORE, IconGlyphs.MARKER, IconGlyphs.KEYS};
        boolean square = true;
        for (String[] g : all) {
            if (g.length != IconGlyphs.SIZE) square = false;
            for (String row : g) if (row.length() != IconGlyphs.SIZE || !row.matches("[1.]+")) square = false;
        }
        check("every glyph is a 9x9 grid of 1 and .", square);
        check("forward is the mirror of back", IconGlyphs.FORWARD[0].equals(new StringBuilder(IconGlyphs.BACK[0]).reverse().toString()));
    }

    static void urlBar() {
        UrlBarState bar = new UrlBarState();
        long t = 1000;
        check("hidden at first", !bar.visible());
        bar.update(true, true, false, t);
        check("hovering the title reveals it", bar.visible() && !bar.pinned());
        bar.update(false, false, false, t + 10);
        check("it stays through the grace period", bar.visible());
        bar.update(false, false, false, t + 10 + UrlBarState.GRACE_MILLIS + 1);
        check("it hides once the pointer has been away", !bar.visible());
        check("the globe pins it", bar.toggle() && bar.visible() && bar.pinned());
        bar.update(false, false, false, t + 10_000);
        check("a pinned bar stays", bar.visible());
        check("the globe unpins and hides it", !bar.toggle() && !bar.visible());
        bar.reveal();
        bar.update(false, false, true, t + 50_000);
        check("editing keeps a revealed bar open", bar.visible());
        bar.dismissTemporary();
        check("Enter / Esc end a temporary reveal", !bar.visible());
    }

    static void layout() {
        ShellLayout lay = new ShellLayout(0, 0, 900, 560, 3);
        check("the find field is inside the find bar", lay.findBar().contains(lay.findField().x(), lay.findField().y()) && lay.findField().right() <= lay.findBar().right());
        check("a click in the find bar reaches the field", lay.hit(lay.findField().x() + 2, lay.findField().y() + 2, 0, false, false, true).part() == Part.FIND_FIELD);
        check("find buttons are hit", lay.hit(lay.findNext().x() + 2, lay.findNext().y() + 2, 0, false, false, true).part() == Part.FIND_NEXT
                && lay.hit(lay.findPrevious().x() + 2, lay.findPrevious().y() + 2, 0, false, false, true).part() == Part.FIND_PREVIOUS
                && lay.hit(lay.findClose().x() + 2, lay.findClose().y() + 2, 0, false, false, true).part() == Part.FIND_CLOSE);
        int rows = lay.markerRows(3);
        check("marker rows are hit", lay.hit(lay.markerRow(rows, 1).x() + 4, lay.markerRow(rows, 1).y() + 4, 0, false, false, false, rows).part() == Part.MARKER_ROW);
        check("marker delete is hit", lay.hit(lay.markerDelete(rows, 0).x() + 2, lay.markerDelete(rows, 0).y() + 2, 0, false, false, false, rows).part() == Part.MARKER_DELETE);
        check("the zoom value is a hit target", lay.hit(lay.zoomValue().x() + 2, lay.zoomValue().y() + 2, 0, false, true, false).part() == Part.ZOOM_VALUE);
        check("the hover zone is where the bar appears", lay.hoverZone().equals(lay.title()));
    }
}
