import com.levviata.integratedntwiki.mcef.AutoscrollCursor;
import com.levviata.integratedntwiki.shell.FaviconStore;
import com.levviata.integratedntwiki.shell.FaviconSupport;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.Shortcuts;
import com.levviata.integratedntwiki.shell.Shortcuts.Action;
import com.levviata.integratedntwiki.shell.TextField;
import com.levviata.integratedntwiki.shell.WindowRestore;
import com.levviata.integratedntwiki.shell.Zoom;

/**
 * Plain-Java checks for the Phase 6 pure pieces: zoom maths, the shortcut table, the autoscroll cursor image, text
 * undo/redo, the new layout parts and the favicon cache policy.
 * Run: see /tmp-free command in PHASE6.md
 */
public class Phase6SelfTest {
    static int checks, failures;
    static void eq(String what, Object actual, Object expected) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) { failures++; System.out.println("FAIL: " + what + " -> " + actual + ", expected " + expected); }
    }
    static void check(String what, boolean ok) { eq(what, ok, true); }

    static final int C = Shortcuts.MOD_CONTROL, S = Shortcuts.MOD_SHIFT, A = Shortcuts.MOD_ALT;
    static Action act(int key, int mods) { Shortcuts.Match m = Shortcuts.match(key, mods); return m == null ? null : m.action(); }

    public static void main(String[] a) {
        zoom(); shortcuts(); tabLimit(); restore(); cursor(); undo(); layout(); favicons();
        System.out.println(checks + " checks, " + failures + " failures");
        if (failures > 0) System.exit(1);
    }

    static void zoom() {
        eq("default percent", Zoom.percent(0), 100);
        eq("level 0 for 100%", Zoom.levelForPercent(100), 0.0);
        for (int p : Zoom.PRESETS_PERCENT) eq("round trip " + p, Zoom.percent(Zoom.levelForPercent(p)), p);
        eq("in from 100", Zoom.percent(Zoom.step(0, 1)), 110);
        eq("out from 100", Zoom.percent(Zoom.step(0, -1)), 90);
        eq("in x3", Zoom.percent(Zoom.step(Zoom.step(Zoom.step(0, 1), 1), 1)), 150);
        eq("in from custom 120", Zoom.percent(Zoom.step(Zoom.levelForPercent(120), 1)), 125);
        eq("out from custom 120", Zoom.percent(Zoom.step(Zoom.levelForPercent(120), -1)), 110);
        eq("max stays", Zoom.percent(Zoom.step(Zoom.levelForPercent(500), 1)), 500);
        eq("min stays", Zoom.percent(Zoom.step(Zoom.levelForPercent(25), -1)), 25);
        eq("clamp high", Zoom.percent(Zoom.levelForPercent(9999)), 500);
        eq("clamp low", Zoom.percent(Zoom.levelForPercent(1)), 25);
        eq("parse 150", Zoom.parsePercent("150").getAsInt(), 150);
        eq("parse 150%", Zoom.parsePercent(" 150 % ").getAsInt(), 150);
        eq("parse clamps", Zoom.parsePercent("9000").getAsInt(), 500);
        check("parse empty", Zoom.parsePercent("").isEmpty());
        check("parse junk", Zoom.parsePercent("12a").isEmpty());
        check("parse negative", Zoom.parsePercent("-5").isEmpty());
        eq("label", Zoom.label(0), "100%");
        double down = 0; for (int i = 0; i < 30; i++) down = Zoom.step(down, -1);
        eq("stepping out always ends at min", Zoom.percent(down), 25);
    }

    static void shortcuts() {
        eq("Ctrl+T", act(84, C), Action.NEW_TAB);
        eq("Ctrl+Shift+T", act(84, C | S), Action.REOPEN_TAB);
        eq("Ctrl+W", act(87, C), Action.CLOSE_TAB);
        eq("Ctrl+F4", act(293, C), Action.CLOSE_TAB);
        eq("Ctrl+Shift+W", act(87, C | S), Action.CLOSE_WINDOW);
        eq("Ctrl+Tab", act(258, C), Action.NEXT_TAB);
        eq("Ctrl+PgDn", act(267, C), Action.NEXT_TAB);
        eq("Ctrl+Shift+Tab", act(258, C | S), Action.PREVIOUS_TAB);
        eq("Ctrl+PgUp", act(266, C), Action.PREVIOUS_TAB);
        for (int n = 1; n <= 8; n++) {
            Shortcuts.Match m = Shortcuts.match(48 + n, C);
            check("Ctrl+" + n, m != null && m.action() == Action.SELECT_TAB && m.tab() == n);
        }
        eq("Ctrl+9 last", act(57, C), Action.LAST_TAB);
        eq("Alt+Left", act(263, A), Action.BACK);
        eq("Alt+Right", act(262, A), Action.FORWARD);
        eq("Alt+Home", act(268, A), Action.HOME);
        eq("Ctrl+L", act(76, C), Action.FOCUS_ADDRESS_BAR);
        eq("Alt+D", act(68, A), Action.FOCUS_ADDRESS_BAR);
        eq("F6", act(295, 0), Action.CYCLE_PANES);
        eq("Shift+F6", act(295, S), Action.CYCLE_PANES_REVERSE);
        eq("Ctrl+R", act(82, C), Action.RELOAD);
        eq("F5", act(294, 0), Action.RELOAD);
        eq("Ctrl+Shift+R", act(82, C | S), Action.HARD_RELOAD);
        eq("Ctrl+F5", act(294, C), Action.HARD_RELOAD);
        eq("Ctrl+F", act(70, C), Action.FIND);
        eq("Ctrl+G", act(71, C), Action.FIND_NEXT);
        eq("Ctrl+Shift+G", act(71, C | S), Action.FIND_PREVIOUS);
        eq("Ctrl+=", act(61, C), Action.ZOOM_IN);
        eq("Ctrl+Shift+= (+)", act(61, C | S), Action.ZOOM_IN);
        eq("Ctrl+KP+", act(334, C), Action.ZOOM_IN);
        eq("Ctrl+-", act(45, C), Action.ZOOM_OUT);
        eq("Ctrl+KP-", act(333, C), Action.ZOOM_OUT);
        eq("Ctrl+0", act(48, C), Action.ZOOM_RESET);
        // lock keys must not break a match (GLFW adds CAPS 16 / NUM 32)
        eq("Ctrl+T with caps+num lock", act(84, C | 16 | 32), Action.NEW_TAB);
        // things that are NOT shortcuts must reach the page / text fields
        eq("plain T", act(84, 0), null);
        eq("Ctrl+A is editing, not a shortcut", act(65, C), null);
        eq("Ctrl+C", act(67, C), null);
        eq("Ctrl+V", act(86, C), null);
        eq("Ctrl+Z", act(90, C), null);
        eq("Ctrl+Backspace", act(259, C), null);
        eq("Ctrl+Left (word move)", act(263, C), null);
        eq("Page Down scrolls", act(267, 0), null);
        eq("Space scrolls", act(32, 0), null);
        eq("Shift+Space scrolls up", act(32, S), null);
        eq("Home / End scroll", act(268, 0), null);
        eq("Esc is not in the table", act(256, 0), null);
        eq("Ctrl+Alt+T (AltGr) is not NEW_TAB", act(84, C | A), null);
        eq("Alt+Left with Shift is not back", act(263, A | S), null);
    }

    static Action lim(int key, int max) { Shortcuts.Match m = Shortcuts.match(key, C, max); return m == null ? null : m.action(); }

    static void tabLimit() {
        for (int n = 1; n <= 8; n++) {
            eq("default 8: Ctrl+" + n + " on", lim(48 + n, 8), Action.SELECT_TAB);
            eq("limit 3: Ctrl+" + n + (n <= 3 ? " on" : " off"), lim(48 + n, 3), n <= 3 ? Action.SELECT_TAB : null);
        }
        eq("limit 8: Ctrl+9 off", lim(57, 8), null);
        eq("limit 9: Ctrl+9 = last tab", lim(57, 9), Action.LAST_TAB);
        eq("limit 24: Ctrl+9 = last tab", lim(57, 24), Action.LAST_TAB);
        eq("limit 1: Ctrl+1 on", lim(49, 1), Action.SELECT_TAB);
        eq("limit 1: Ctrl+2 off", lim(50, 1), null);
        eq("keypad follows the limit", lim(323, 2), null); // KP_3
        eq("keypad 2 within limit", lim(322, 2), Action.SELECT_TAB);
        eq("limit does not touch Ctrl+T", lim(84, 1), Action.NEW_TAB);
        eq("limit does not touch Ctrl+Tab", lim(258, 1), Action.NEXT_TAB);
    }

    static void restore() {
        eq("pointer at left edge -> window at 0", WindowRestore.x(0, 1000, 600), 0);
        eq("pointer in the middle -> centred on it", WindowRestore.x(500, 1000, 600), 200);
        eq("pointer at right edge -> window flush right", WindowRestore.x(1000, 1000, 600), 400);
        eq("pointer at 1/4 keeps proportion", WindowRestore.x(250, 1000, 600), 100);
        check("never off screen", WindowRestore.x(999, 1000, 900) + 900 <= 1000 && WindowRestore.x(1, 1000, 900) >= 0);
        eq("restored size equals screen", WindowRestore.x(300, 1000, 1000), 0);
        check("pointer lands in the tab strip", WindowRestore.y(40) <= 40 && 40 - WindowRestore.y(40) < ShellLayout.TAB_BAR + 1);
        eq("y clamps at 0", WindowRestore.y(2), 0);
    }

    static void cursor() {
        for (AutoscrollCursor.Direction d : AutoscrollCursor.Direction.values()) {
            int[] px = AutoscrollCursor.pixels(d);
            eq("size " + d, px.length, AutoscrollCursor.SIZE * AutoscrollCursor.SIZE);
            eq("rgba size " + d, AutoscrollCursor.rgba(d).length, px.length * 4);
            eq("corner transparent " + d, px[0] >>> 24, 0);
            int centre = px[AutoscrollCursor.HOT * AutoscrollCursor.SIZE + AutoscrollCursor.HOT];
            eq("centre dot opaque black " + d, centre, 0xFF000000);
        }
        int[] c = AutoscrollCursor.pixels(AutoscrollCursor.Direction.CENTER), n = AutoscrollCursor.pixels(AutoscrollCursor.Direction.NORTH);
        int top = 8 * AutoscrollCursor.SIZE + 16, bottom = 23 * AutoscrollCursor.SIZE + 16;
        eq("centre: up arrow black", c[top], 0xFF000000);
        eq("centre: down arrow black", c[bottom], 0xFF000000);
        eq("north: up arrow black", n[top], 0xFF000000);
        check("north: down arrow dimmed, not black", n[bottom] != 0xFF000000);
        if (System.getProperty("dump") != null) {
            for (int y = 0; y < 32; y++) { StringBuilder sb = new StringBuilder(); for (int x = 0; x < 32; x++) { int p = c[y * 32 + x]; sb.append((p >>> 24) < 40 ? '.' : (p & 0xFFFFFF) == 0 ? '#' : (p & 0xFF) > 200 ? 'o' : '+'); } System.out.println(sb); }
        }
    }

    static void undo() {
        TextField f = new TextField();
        f.setText("hello");
        check("nothing to undo after setText", !f.undo());
        f.insert("a"); f.insert("b"); f.insert("c");
        eq("typed", f.text(), "helloabc");
        check("undo", f.undo());
        eq("a typed run is one step", f.text(), "hello");
        check("redo", f.redo());
        eq("redo restores", f.text(), "helloabc");
        f.backspace(false);
        eq("backspace", f.text(), "helloab");
        f.undo();
        eq("undo backspace", f.text(), "helloabc");
        f.selectAll(); f.insert("x");
        eq("replace selection", f.text(), "x");
        f.undo();
        eq("undo replace", f.text(), "helloabc");
        eq("caret restored at end", f.caret(), 8);
        f.redo();
        f.insert("y");
        check("redo gone after new edit", !f.redo());
        TextField g = new TextField();
        g.setText("one two");
        g.selectAll(); g.deleteSelection();
        g.undo();
        eq("undo cut", g.text(), "one two");
        g.setText("fresh");
        check("setText clears history", !g.undo());
        TextField h = new TextField();
        for (int i = 0; i < 300; i++) { h.insert("a"); h.left(false, false); h.right(false, false); }
        int steps = 0; while (h.undo()) steps++;
        check("history is bounded", steps <= 100);
    }

    static void layout() {
        ShellLayout l = new ShellLayout(10, 10, 640, 400, 2);
        check("maximize sits between minimize and close", l.minimizeButton().right() == l.maximizeButton().x() && l.maximizeButton().right() == l.closeButton().x());
        eq("maximize hit", l.hit(l.maximizeButton().x() + 2, l.maximizeButton().y() + 2, 0, false).part(), Part.MAXIMIZE);
        eq("minimize still hits", l.hit(l.minimizeButton().x() + 2, l.minimizeButton().y() + 2, 0, false).part(), Part.MINIMIZE);
        check("tabs do not run under the buttons", l.newTabButton().right() <= l.minimizeButton().x());
        check("zoom button left of globe", l.zoomButton().right() <= l.urlButton().x());
        check("title does not run under zoom button", l.title().right() <= l.zoomButton().x());
        check("zoom button inside toolbar", l.toolbar().contains(l.zoomButton().x(), l.zoomButton().y()));
        ShellLayout.Hit h = l.hit(l.zoomButton().x() + 2, l.zoomButton().y() + 2, 0, false);
        eq("zoom button hit", h.part(), Part.ZOOM_BUTTON);
        eq("globe still hits", l.hit(l.urlButton().x() + 2, l.urlButton().y() + 2, 0, false).part(), Part.URL_BUTTON);
        Part[] expect = {Part.ZOOM_OUT, Part.ZOOM_VALUE, Part.ZOOM_IN, Part.ZOOM_RESET};
        var cells = new ShellLayout.Rect[]{l.zoomOut(), l.zoomValue(), l.zoomIn(), l.zoomReset()};
        for (int i = 0; i < 4; i++) {
            eq("menu cell " + expect[i], l.hit(cells[i].x() + 1, cells[i].y() + 1, 0, false, true, false).part(), expect[i]);
            eq("menu closed -> page", l.hit(cells[i].x() + 1, cells[i].y() + 1, 0, false, false, false).part(), Part.CONTENT);
        }
        for (int i = 0; i + 1 < 4; i++) check("menu cells in order, no overlap", cells[i].right() <= cells[i + 1].x());
        check("reset right edge inside menu", l.zoomReset().right() <= l.zoomMenu().right());
        check("menu inside window", l.window().contains(l.zoomMenu().right() - 1, l.zoomMenu().bottom() - 1));
        eq("menu background", l.hit(l.zoomMenu().x() + 1, l.zoomMenu().y() + 1, 0, false, true, false).part(), Part.ZOOM_MENU);
        ShellLayout.Rect fb = l.findBar();
        eq("find field", l.hit(l.findField().x() + 1, l.findField().y() + 1, 0, false, false, true).part(), Part.FIND_FIELD);
        eq("find prev", l.hit(l.findPrevious().x() + 1, l.findPrevious().y() + 1, 0, false, false, true).part(), Part.FIND_PREVIOUS);
        eq("find next", l.hit(l.findNext().x() + 1, l.findNext().y() + 1, 0, false, false, true).part(), Part.FIND_NEXT);
        eq("find close", l.hit(l.findClose().x() + 1, l.findClose().y() + 1, 0, false, false, true).part(), Part.FIND_CLOSE);
        eq("find bar closed -> page", l.hit(fb.x() + 1, fb.y() + 1, 0, false, false, false).part(), Part.CONTENT);
        check("find field has room", l.findField().w() > 60);
        check("find bar inside content", l.content().contains(fb.x(), fb.y()) && fb.right() <= l.content().right());
        // old overloads unchanged: page area is the page
        eq("page", l.hit(l.content().x() + 50, l.content().y() + 50, 0, true).part(), Part.CONTENT);
        ShellLayout small = new ShellLayout(0, 0, ShellLayout.MIN_W, ShellLayout.MIN_H, 8);
        check("min-size window keeps the zoom menu in the window", small.zoomMenu().x() >= small.toolbar().x() && small.zoomMenu().right() <= small.window().right());
        check("min-size find field non-negative", small.findField().w() >= 0);
    }

    static void favicons() {
        long t = 1000;
        String wikiIco = "https://nucleartech.wiki/favicon.ico";
        FaviconStore st = new FaviconStore();
        FaviconStore.Lookup first = st.request(wikiIco, true, t);
        check("first request fetches", first.fetch());
        check("no icon yet -> nothing to draw", st.resolve(first.slot()) == null);
        st.failed(first.slot(), t);
        check("failed, no shared: nothing drawn", st.resolve(first.slot()) == null);
        check("no retry inside the cooldown", !st.request(wikiIco, true, t + 1000).fetch());
        FaviconStore.Lookup retry = st.request(wikiIco, true, t + FaviconStore.RETRY_MILLIS);
        check("retry after the cooldown", retry.fetch() && retry.slot() == first.slot());
        int[] px = new int[256]; px[0] = 0xFF112233;
        st.succeeded(retry.slot(), px, true);
        check("first good wiki icon becomes shared", st.hasShared());
        check("tab with that icon draws it", st.resolve(retry.slot()) == retry.slot());
        FaviconStore.Lookup other = st.request("https://nucleartech.wiki/images/x.png", true, t + 40000);
        check("a different declared icon is fetched", other.fetch());
        check("while it loads the shared icon is drawn", st.resolve(other.slot()) == retry.slot());
        st.failed(other.slot(), t + 41000);
        check("after it fails the shared icon is still drawn", st.resolve(other.slot()) == retry.slot());
        check("never retried once a shared icon exists", !st.request("https://nucleartech.wiki/images/x.png", true, t + 999999).fetch());
        FaviconStore.Lookup guess = st.request("https://nucleartech.wiki/other/favicon.ico", false, t + 50000);
        check("undeclared icon: no request at all", !guess.fetch());
        check("undeclared icon: shared slot returned", guess.slot() == retry.slot());
        check("no tab at all still gets the shared icon", st.resolve(null) == retry.slot());
        // a second good icon does not replace the shared one
        FaviconStore.Lookup second = st.request("https://nucleartech.wiki/y.png", true, t + 60000);
        st.succeeded(second.slot(), px, true);
        check("shared icon is the FIRST one", st.resolve(null) == retry.slot());
        // image-only hosts never become the shared icon
        FaviconStore st2 = new FaviconStore();
        FaviconStore.Lookup lib = st2.request("https://liberapay.com/favicon.ico", true, t);
        st2.succeeded(lib.slot(), px, false);
        check("liberapay icon is not the wiki icon", !st2.hasShared());
        // clearing (window closed) forgets everything, and late downloads are ignored
        FaviconStore st3 = new FaviconStore();
        FaviconStore.Lookup l3 = st3.request(wikiIco, true, t);
        var released = st3.clear();
        eq("clear returns slots to release", released.size(), 1);
        st3.succeeded(l3.slot(), px, true);
        check("late result after clear is ignored", !st3.hasShared());
        check("cleared store fetches again", st3.request(wikiIco, true, t).fetch());
        // icon URL discovery
        String html = "<html><head><link rel=\"stylesheet\" href=\"/a.css\"><link rel=\"icon\" href=\"/images/f.png\"></head>";
        eq("declared icon", FaviconSupport.declaredIconUrl(html, "https://nucleartech.wiki/wiki/Main_Page"), "https://nucleartech.wiki/images/f.png");
        eq("none declared", FaviconSupport.declaredIconUrl("<html></html>", "https://nucleartech.wiki/wiki/X"), null);
        eq("fallback guess", FaviconSupport.fallbackIconUrl("https://nucleartech.wiki/wiki/X"), wikiIco);
        eq("findIconUrl keeps old behaviour", FaviconSupport.findIconUrl("<html></html>", "https://nucleartech.wiki/wiki/X"), wikiIco);
    }
}
