import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.shell.ScrollBar;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import com.levviata.integratedntwiki.shell.ShellScale;
import com.levviata.integratedntwiki.shell.TextField;
import com.levviata.integratedntwiki.shell.UrlBarState;

/**
 * Plain-Java checks for the pure shell pieces (scale maths, layout, text field, URL bar state, URL input).
 * Run: javac -d out src/main/java/com/levviata/integratedntwiki/browser/{UrlInput,WikiUrls}.java
 *        src/main/java/com/levviata/integratedntwiki/shell/{ShellScale,ShellLayout,ScrollBar,TextField,UrlBarState}.java tools/ShellSelfTest.java
 *      && java -cp out ShellSelfTest
 */
public class ShellSelfTest {
    static int checks, failures;

    static void check(String what, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + what);
        }
    }

    static void eq(String what, Object actual, Object expected) {
        checks++;
        if (!expected.equals(actual)) {
            failures++;
            System.out.println("FAIL: " + what + " -> " + actual + ", expected " + expected);
        }
    }

    static final TextField.Metrics SIX = s -> 6 * s.length(); // fixed-width font

    public static void main(String[] args) {
        scale();
        layout();
        textField();
        urlBarState();
        urlInput();
        System.out.println(checks + " checks, " + failures + " failures");
        if (failures > 0) System.exit(1);
    }

    static void scale() {
        eq("auto follows gui scale 3", ShellScale.unit(0, 3.0), 3);
        eq("auto never below 1", ShellScale.unit(0, 0.2), 1);
        eq("fixed 2", ShellScale.unit(2, 4.0), 2);
        eq("fixed capped", ShellScale.unit(99, 2.0), ShellScale.MAX_UNIT);
        eq("gui 3 -> unit 2: x", ShellScale.toShell(300, 3, 2), 450.0);
        eq("extent gui 640 @ scale 3, unit 2", ShellScale.extent(640, 3, 2), 960);
        eq("extent exact", ShellScale.extent(100, 2, 2), 100);
        eq("convert keeps physical size (unit 2 -> 1)", ShellScale.convert(500, 2, 1), 1000);
        eq("convert (unit 1 -> 4)", ShellScale.convert(1000, 1, 4), 250);
        eq("step up", ShellScale.step(2, 1), 3);
        eq("step floor", ShellScale.step(1, -1), 1);
        eq("step ceiling", ShellScale.step(ShellScale.MAX_UNIT, 1), ShellScale.MAX_UNIT);
        // a round trip through the unit change never grows or shrinks the window by more than rounding
        int w = 777;
        check("round trip", Math.abs(ShellScale.convert(ShellScale.convert(w, 3, 2), 2, 3) - w) <= 1);
    }

    static void layout() {
        for (boolean urlBar : new boolean[]{false, true}) {
            for (int tabs : new int[]{1, 3, 8}) {
                ShellLayout l = new ShellLayout(10, 10, ShellLayout.MIN_W, ShellLayout.MIN_H, tabs);
                Rect win = l.window();
                check("title inside window", win.contains(l.title().x(), l.title().y()) && l.title().right() <= win.right());
                check("url button right of title", l.urlButton().x() >= l.title().right());
                check("url button inside toolbar", l.urlButton().right() <= l.toolbar().right());
                check("title right of reload", l.title().x() >= l.reload().right());
                check("title has room at min size", l.title().w() > 120);
                check("url field inside toolbar", l.urlField().y() >= l.toolbar().y() && l.urlField().bottom() <= l.toolbar().bottom());
                Hit h = l.hit(l.urlButton().x() + 2, l.urlButton().y() + 2, 0, urlBar);
                eq("url button hit", h.part(), Part.URL_BUTTON);
                Hit f = l.hit(l.urlField().x() + 5, l.urlField().y() + 5, 0, urlBar);
                eq("field hit only while visible", f.part(), urlBar ? Part.URL_FIELD : Part.DRAG);
                eq("content hit", l.hit(l.content().x() + 5, l.content().y() + 5, 0, urlBar).part(), Part.CONTENT);
                eq("back hit", l.hit(l.back().x() + 2, l.back().y() + 2, 0, urlBar).part(), Part.BACK);
            }
        }
        ShellLayout l = new ShellLayout(0, 0, 400, 300, 2);
        eq("hover zone is the URL bar's own place", l.hoverZone(), l.title());
        ShellLayout.Rect hz = l.hoverZone(), fld = l.urlField();
        check("hover zone covers the field", hz.contains(fld.x(), fld.y()) && hz.contains(fld.right() - 1, fld.bottom() - 1));
        check("hover zone centre and both edges", hz.contains(hz.x() + hz.w() / 2, hz.y() + 5) && hz.contains(hz.x(), hz.y()) && hz.contains(hz.right() - 1, hz.bottom() - 1));
        check("hover zone excludes the top frame strip", !hz.contains(100, 0) && !hz.contains(100, l.tabBar().y()));
        check("hover zone excludes the marker/zoom/globe buttons", !hz.contains(l.markerButton().x() + 2, l.markerButton().y() + 2)
                && !hz.contains(l.zoomButton().x() + 2, l.zoomButton().y() + 2) && !hz.contains(l.urlButton().x() + 2, l.urlButton().y() + 2));
        check("hover zone excludes the page", !hz.contains(hz.x() + 5, l.content().y() + 2));
        ShellLayout big = new ShellLayout(37, 21, 900, 640, 3), small = new ShellLayout(37, 21, 320, 200, 1);
        eq("hover zone follows the window (resize)", big.hoverZone(), big.title());
        eq("hover zone follows the window (small)", small.hoverZone(), small.title());
        check("hover zone stays inside the window when small", small.window().contains(small.hoverZone().x(), small.hoverZone().y()) && small.hoverZone().right() <= small.window().right());
        eq("bare email -> mailto", UrlInput.toUrl("someone@example.com").orElse(""), "mailto:someone@example.com");
        eq("typed mailto kept", UrlInput.toUrl("mailto:someone@example.com?subject=Hi").orElse(""), "mailto:someone@example.com?subject=Hi");
        check("email with spaces is a search", UrlInput.toUrl("some one@example.com").map(u -> u.startsWith(UrlInput.SEARCH_URL)).orElse(false));
        check("normal host still https", UrlInput.toUrl("nucleartech.wiki/wiki/Steel").map(u -> u.startsWith("https://")).orElse(false));
        // moving from the revealed bar onto the field keeps it (the bar's rectangle is inside the zone)
        UrlBarState st = new UrlBarState();
        st.update(true, true, false, 0);
        check("hover reveals", st.visible());
        st.update(false, true, false, 5000);
        check("pointer over the bar keeps it open", st.visible());
        st.update(false, false, false, 6000);
        st.update(false, false, false, 6000 + UrlBarState.GRACE_MILLIS + 1);
        check("pointer away hides it after the grace period", !st.visible());
        eq("old 3-arg hit still works", l.hit(l.content().x() + 3, l.content().y() + 3, 0).part(), Part.CONTENT);
    }

    static void textField() {
        TextField t = new TextField();
        t.setText("hello world");
        eq("caret at end", t.caret(), 11);
        t.home(false);
        t.right(true, true);
        eq("shift+ctrl+right selects first word", t.selectedText(), "hello");
        t.insert("HI");
        eq("typing replaces selection", t.text(), "HI world");
        t.selectAll();
        eq("select all", t.selectedText(), "HI world");
        t.backspace(false);
        eq("backspace deletes selection", t.text(), "");
        t.insert("a\nb\r\tc\u0007");
        eq("control chars dropped", t.text(), "abc");
        t.setText("one two three");
        t.backspace(true);
        eq("ctrl+backspace deletes a word", t.text(), "one two ");
        t.home(false);
        t.delete(true);
        eq("ctrl+delete deletes a word", t.text(), " two ");
        t.setText("abcdef");
        t.home(false);
        t.right(false, false);
        t.right(false, false);
        t.left(true, false);
        eq("shift+left selection", t.selectedText(), "b");
        t.left(false, false);
        eq("left collapses selection to its start", t.caret(), 1);
        t.insert("x".repeat(3000));
        eq("length capped", t.text().length(), TextField.MAX_LENGTH);
        t.setText("x".repeat(3000));
        eq("setText capped", t.text().length(), TextField.MAX_LENGTH);

        // scrolling + hit testing with 6 px per character in a 60 px field (10 characters)
        t.setText("0123456789ABCDEFGHIJ");
        String view = t.view(SIX, 60);
        eq("caret at end keeps the tail visible", view, "ABCDEFGHIJ");
        eq("first index", t.first(), 10);
        t.home(false);
        view = t.view(SIX, 60);
        eq("home scrolls back", view, "0123456789");
        t.setCaretFromX(14, false, SIX); // 2.33 chars -> boundary 2
        eq("click maps to nearest boundary", t.caret(), 2);
        t.setCaretFromX(1000, true, SIX);
        eq("click past the end", t.caret(), 20);
        eq("drag extends the selection", t.selectedText(), "23456789ABCDEFGHIJ");
        t.setText("short");
        eq("short text fits", t.view(SIX, 60), "short");
        eq("short text no scroll", t.first(), 0);
    }

    static void urlBarState() {
        UrlBarState s = new UrlBarState();
        check("hidden by default", !s.visible());
        s.update(true, false, false, 0);
        check("hover strip reveals", s.visible() && !s.pinned());
        s.update(false, false, false, 100);
        check("still visible right after leaving (grace)", s.visible());
        s.update(false, true, false, 600);
        check("pointer over bar cancels the pending hide", s.visible());
        s.update(false, false, false, 700);
        s.update(false, false, false, 700 + UrlBarState.GRACE_MILLIS - 1);
        check("visible just before the grace ends", s.visible());
        s.update(false, false, false, 700 + UrlBarState.GRACE_MILLIS);
        check("hides after the grace", !s.visible());

        s.update(true, false, false, 2000);
        s.update(false, false, true, 2100);
        s.update(false, false, true, 99999);
        check("never hides while editing", s.visible());
        s.dismissTemporary();
        check("Enter/Esc ends a temporary reveal", !s.visible());

        check("toggle pins", s.toggle() && s.pinned() && s.visible());
        s.update(false, false, false, 1);
        s.update(false, false, false, 1_000_000);
        check("pinned never auto-hides", s.visible());
        s.dismissTemporary();
        check("Esc/Enter keeps a pinned bar", s.visible());
        check("toggle again hides", !s.toggle() && !s.visible());

        s.update(true, false, false, 5); // peeking
        check("toggle while peeking pins instead of hiding", s.toggle() && s.pinned() && s.visible());
        s.toggle();
        s.reveal();
        check("Ctrl+L reveals a hidden bar temporarily", s.visible() && !s.pinned());
        s.toggle();
        s.reveal();
        check("Ctrl+L leaves a pinned bar pinned", s.pinned());
    }

    static void urlInput() {
        eq("full wiki url", UrlInput.toUrl("https://nucleartech.wiki/wiki/Steel").get(), "https://nucleartech.wiki/wiki/Steel");
        eq("host without scheme", UrlInput.toUrl("nucleartech.wiki/wiki/Steel").get(), "https://nucleartech.wiki/wiki/Steel");
        eq("bare host", UrlInput.toUrl("NUCLEARTECH.WIKI").get(), "https://NUCLEARTECH.WIKI");
        eq("an IP is just search text (the wiki is searched for it, nothing connects to it)", UrlInput.toUrl("192.168.0.1").get(), UrlInput.SEARCH_URL + "192.168.0.1");
        eq("path only", UrlInput.toUrl("/wiki/Steel").get(), "https://nucleartech.wiki/wiki/Steel");
        eq("scheme-relative", UrlInput.toUrl("//nucleartech.wiki/").get(), "https://nucleartech.wiki/");
        eq("plain word searches", UrlInput.toUrl("Steel").get(), UrlInput.SEARCH_URL + "Steel");
        eq("words and punctuation are encoded", UrlInput.toUrl("Uranium Ingot & more").get(), UrlInput.SEARCH_URL + "Uranium+Ingot+%26+more");
        eq("namespace-looking title is a search, not a scheme", UrlInput.toUrl("Guide:Material_Safety").get(), UrlInput.SEARCH_URL + "Guide%3AMaterial_Safety");
        check("blank is nothing", UrlInput.toUrl("   ").isEmpty() && UrlInput.toUrl(null).isEmpty());
        eq("surrounding spaces trimmed", UrlInput.toUrl("  Steel  ").get(), UrlInput.SEARCH_URL + "Steel");

        // everything produced is still checked by the policy
        String[] hostile = {"https://example.com/", "example.com", "evil.example/nucleartech.wiki", "http://localhost:8080/",
                "file:///C:/Windows/win.ini", "javascript:alert(1)", "data:text/html,x", "ftp://nucleartech.wiki/",
                "https://nucleartech.wiki@example.com/", "https://nucleartech.wiki.example.com/", "nucleartech.wiki.example.com",
                "//example.com/", "mailto:a@b.c", "view-source:https://nucleartech.wiki/", "chrome://version"};
        for (String typed : hostile) {
            check("blocked: " + typed, UrlInput.toUrl(typed).map(u -> !WikiUrls.isTopLevelAllowed(u)).orElse(true));
        }
        String[] fine = {"Steel", "nucleartech.wiki", "https://nucleartech.wiki/wiki/Main_Page", "/wiki/Steel", "Guide:Material_Safety"};
        for (String typed : fine) {
            check("allowed: " + typed, UrlInput.toUrl(typed).map(WikiUrls::isTopLevelAllowed).orElse(false));
        }

        // crowded tab strip: tabs stop shrinking at TAB_MIN_W, the rest go to the tab list, the active tab stays in view
        ShellLayout few = new ShellLayout(0, 0, 400, 200, 3);
        check("few tabs: no overflow", !few.tabsOverflow() && few.visibleTabs() == 3 && few.firstVisibleTab() == 0);
        ShellLayout many = new ShellLayout(0, 0, 400, 200, 40).withActive(0);
        check("many tabs overflow", many.tabsOverflow() && many.visibleTabs() < 40 && many.visibleTabs() >= 1);
        check("tab width never below the minimum", many.tabWidth() >= ShellLayout.TAB_MIN_W);
        Rect lastShown = many.tab(many.visibleTabs() - 1);
        check("tab list button follows the last shown tab", many.tabListButton().x() > lastShown.right() - 1);
        check("new-tab button follows the list button", many.newTabButton().x() >= many.tabListButton().right());
        check("new-tab button ends before the window buttons", many.newTabButton().right() <= many.minimizeButton().x());
        check("a hidden tab is not hit", many.tab(39).w() == 0 && many.hit(many.tab(39).x(), many.tab(39).y(), 0).part() != Part.TAB);
        check("list button hit", many.hit(many.tabListButton().x() + 2, many.tabListButton().y() + 2, 0).part() == Part.TAB_LIST);
        ShellLayout far = new ShellLayout(0, 0, 400, 200, 40).withActive(39);
        check("active tab beyond the strip is scrolled into view", far.tabVisible(39) && far.firstVisibleTab() == 40 - far.visibleTabs());
        check("no list button without overflow", few.tabListButton().w() == 0);

        // scroll bars: thumb size and place, click on the track, grab and drag
        ScrollBar bar = new ScrollBar(100, 20, 100, 50, 10);
        check("scroll bar scrollable", bar.scrollable() && bar.max() == 40 && !new ScrollBar(0, 0, 100, 10, 10).scrollable());
        check("thumb length is the visible share", bar.thumbLength() == 20);
        check("thumb at the top / bottom", bar.thumbTop(0) == 20 && bar.thumbTop(40) == 20 + 100 - 20);
        check("hit area only on the bar", bar.contains(102, 50) && !bar.contains(99, 50) && !bar.contains(106, 50) && !bar.contains(102, 19));
        check("click on the track centres the thumb", bar.grab(110, 0) == 10 && bar.offsetAt(70, bar.grab(110, 0)) == 20);
        check("click at the very top / bottom clamps", bar.offsetAt(21, 10) == 0 && bar.offsetAt(500, 10) == 40);
        int g0 = bar.grab(25, 0); // pressed 5 below the top of the thumb
        check("grab keeps the pressed point", g0 == 5 && bar.offsetAt(25, g0) == 0 && bar.offsetAt(65, g0) == 20);
    }
}
