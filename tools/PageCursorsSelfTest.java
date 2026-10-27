import com.levviata.integratedntwiki.shell.desktop.PageCursors;
import java.awt.Cursor;

/** PageCursors: Chromium cursor names to AWT cursor types. */
public class PageCursorsSelfTest {
    static int checks, failures;

    static void is(String name, int expected) {
        checks++;
        int got = PageCursors.awtType(name);
        if (got != expected) { failures++; System.out.println("FAIL: " + name + " -> " + got + ", expected " + expected); }
    }

    public static void main(String[] args) {
        is("POINTER", Cursor.DEFAULT_CURSOR);
        is("HAND", Cursor.HAND_CURSOR);
        is("GRAB", Cursor.HAND_CURSOR);
        is("GRABBING", Cursor.HAND_CURSOR);
        is("IBEAM", Cursor.TEXT_CURSOR);
        is("VERTICAL_IBEAM", Cursor.TEXT_CURSOR);
        is("CROSS", Cursor.CROSSHAIR_CURSOR);
        is("WAIT", Cursor.WAIT_CURSOR);
        is("PROGRESS", Cursor.WAIT_CURSOR);
        is("EAST_WEST_RESIZE", Cursor.E_RESIZE_CURSOR);
        is("COLUMN_RESIZE", Cursor.E_RESIZE_CURSOR);
        is("NORTH_SOUTH_RESIZE", Cursor.N_RESIZE_CURSOR);
        is("ROW_RESIZE", Cursor.N_RESIZE_CURSOR);
        is("NORTH_EAST_SOUTH_WEST_RESIZE", Cursor.NE_RESIZE_CURSOR);
        is("NORTH_WEST_SOUTH_EAST_RESIZE", Cursor.NW_RESIZE_CURSOR);
        is("MOVE", Cursor.MOVE_CURSOR);
        is("MIDDLE_PANNING", Cursor.MOVE_CURSOR);
        is("NORTH_WEST_PANNING", Cursor.MOVE_CURSOR);
        is("NONE", PageCursors.NONE);
        is("NOT_ALLOWED", Cursor.DEFAULT_CURSOR);
        is("SOMETHING_NEW_IN_A_LATER_CHROMIUM", Cursor.DEFAULT_CURSOR);
        is(null, Cursor.DEFAULT_CURSOR);
        checks++;
        if (PageCursors.NONE == Cursor.DEFAULT_CURSOR) { failures++; System.out.println("FAIL: NONE collides with an AWT type"); }

        System.out.println("PageCursorsSelfTest: " + checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
