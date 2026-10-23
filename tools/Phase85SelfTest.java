import com.levviata.integratedntwiki.shell.Marker;
import com.levviata.integratedntwiki.shell.MarkerCodec;
import com.levviata.integratedntwiki.shell.MarkerNames;
import com.levviata.integratedntwiki.shell.MarkerNavigation;
import com.levviata.integratedntwiki.shell.MarkerNavigation.Failure;
import com.levviata.integratedntwiki.shell.MarkerNavigation.Finish;
import com.levviata.integratedntwiki.shell.MarkerNavigation.Pending;
import com.levviata.integratedntwiki.shell.MarkerStore;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Hit;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.ShellLayout.Rect;
import com.levviata.integratedntwiki.shell.Shortcuts;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Phase 8.5 self-test: the marker model, codec, store (persistence rules) and the layout / shortcut additions.
 * Pure Java, no Minecraft. The in-page scripts are tested separately in a real Chromium (tools/marker_scripts_test.js).
 * Run: javac the shell/browser sources it uses, then java Phase85SelfTest.
 */
public class Phase85SelfTest {
    static int checks, failures;

    static void check(String what, boolean ok) { checks++; if (!ok) { failures++; System.out.println("FAIL: " + what); } }
    static void eq(String what, Object a, Object b) {
        checks++;
        if (!java.util.Objects.equals(a, b)) { failures++; System.out.println("FAIL: " + what + "  -> " + a + " != " + b); }
    }

    static final String WIKI = "https://nucleartech.wiki/wiki/Uranium";

    static Marker.Position pos(String anchor, String text, int so, int bo, double r, int y) {
        return new Marker.Position(anchor, "Heading " + anchor, text, so, bo, r, y);
    }

    /** A config stand-in: the lines it holds survive "restarts" (new MarkerStore objects on the same backend). */
    static class Mem implements MarkerStore.Backend {
        List<String> lines = new ArrayList<>();
        boolean failLoad, failSave;
        int saves;
        public List<String> load() { if (failLoad) throw new IllegalStateException("config not loaded"); return new ArrayList<>(lines); }
        public void save(List<String> l) { if (failSave) throw new IllegalStateException("disk full"); lines = new ArrayList<>(l); saves++; }
    }

    public static void main(String[] a) {
        codec();
        names();
        store();
        persistence();
        corruption();
        navigation();
        layout();
        shortcuts();
        System.out.println(checks + " checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------ codec
    static void codec() {
        Marker m = new Marker("ab12cd34", "Uranium > Production & \"Use\" = 100% ü 日本 😀", WIKI + "?a=1&b=2", 1700000000000L,
                new Marker.Position("Prod_(1)", "Production", "The text; with & odd = chars + 100% ünïcode 😀", 123, -16, 0.4375, 987));
        String line = MarkerCodec.encode(m);
        check("line is plain ASCII with no quote, backslash or line break", line.chars().allMatch(c -> c > 31 && c < 127 && c != '"' && c != '\\' && c != '\''));
        Optional<Marker> back = MarkerCodec.decode(line, "zzzz");
        check("round trip decodes", back.isPresent());
        eq("round trip is exact", back.get(), m);

        eq("an unknown key is ignored (a later version may add some)", MarkerCodec.decode(line + "&future=1", "x").get(), m);
        Marker noOptional = MarkerCodec.decode("v=1&u=" + enc(WIKI), "newid").get();
        eq("only version and address are required: id", noOptional.id(), "newid");
        eq("default name from the address", noOptional.name(), "Uranium");
        eq("default position is the top", noOptional.position(), new Marker.Position("", "", "", 0, 0, 0, 0));
        check("wrong version rejected", MarkerCodec.decode("v=2&u=" + enc(WIKI), "x").isEmpty());
        check("missing version rejected", MarkerCodec.decode("u=" + enc(WIKI), "x").isEmpty());
        check("missing address rejected", MarkerCodec.decode("v=1&n=Nothing", "x").isEmpty());
        for (String bad : new String[]{"javascript:alert(1)", "file:///etc/passwd", "https://evil.example/wiki/X", "data:text/html,hi", "http://nucleartech.wiki.evil.com/", "", "   ", "not a url"}) {
            check("address the browser may not open is rejected: " + bad, MarkerCodec.decode("v=1&u=" + enc(bad), "x").isEmpty());
        }
        check("a broken escape in the address rejects the line", MarkerCodec.decode("v=1&u=https%3A%2F%2Fnucleartech.wiki%2%", "x").isEmpty());
        Marker brokenName = MarkerCodec.decode("v=1&n=%zz&u=" + enc(WIKI), "x").get();
        eq("a broken escape in an optional field only loses that field", brokenName.name(), "Uranium");
        eq("fragment is not kept", MarkerCodec.decode("v=1&u=" + enc(WIKI + "#History"), "x").get().url(), WIKI);
        check("garbage lines", MarkerCodec.decode("", "x").isEmpty() && MarkerCodec.decode(null, "x").isEmpty() && MarkerCodec.decode("&&&===", "x").isEmpty() && MarkerCodec.decode("hello world", "x").isEmpty());
        check("an absurdly long line is rejected", MarkerCodec.decode("v=1&n=" + "a".repeat(MarkerCodec.MAX_LINE) + "&u=" + enc(WIKI), "x").isEmpty());

        Marker clamp = MarkerCodec.decode("v=1&u=" + enc(WIKI) + "&so=99999999999&bo=-99999999999&r=7.5&y=-5", "x").get();
        eq("offset clamped", clamp.position().sectionOffset(), 10_000_000);
        eq("negative offset clamped", clamp.position().blockOffset(), -10_000_000);
        eq("ratio clamped to 1", clamp.position().ratio(), 1.0);
        eq("scroll never negative", clamp.position().scrollY(), 0);
        eq("NaN ratio is 0", MarkerCodec.decode("v=1&u=" + enc(WIKI) + "&r=NaN", "x").get().position().ratio(), 0.0);
        eq("Infinity ratio is 0", MarkerCodec.decode("v=1&u=" + enc(WIKI) + "&r=Infinity", "x").get().position().ratio(), 0.0);
        eq("text number garbage is 0", MarkerCodec.decode("v=1&u=" + enc(WIKI) + "&so=abc", "x").get().position().sectionOffset(), 0);
        eq("a fractional pixel from the page is rounded", MarkerCodec.decode("v=1&u=" + enc(WIKI) + "&so=12.6", "x").get().position().sectionOffset(), 13);

        eq("control characters become spaces and are trimmed", MarkerCodec.cleanText("  a\n\tb\u0000c  ", 80), "a b c");
        eq("name cut to the limit", MarkerCodec.cleanText("x".repeat(500), MarkerCodec.MAX_NAME).length(), MarkerCodec.MAX_NAME);
        String emoji = "a".repeat(MarkerCodec.MAX_NAME - 1) + "😀";
        String cut = MarkerCodec.cleanText(emoji, MarkerCodec.MAX_NAME);
        check("never cut inside a surrogate pair", !Character.isHighSurrogate(cut.charAt(cut.length() - 1)));
        eq("null text is empty", MarkerCodec.cleanText(null, 5), "");

        Map<String, String> f = MarkerCodec.parseFields("a=1&a=2&b=%41%20c&c=d+e&novalue&=x&d=");
        eq("first value of a repeated key wins", f.get("a"), "1");
        eq("percent decoding", f.get("b"), "A c");
        eq("plus is a space (the Java side encodes spaces as +)", f.get("c"), "d e");
        eq("empty value kept", f.get("d"), "");
        check("no key, no value are skipped", !f.containsKey("novalue") && !f.containsKey(""));
        // what the page produces (encodeURIComponent: %20, never +) reads the same
        eq("page-style encoding", MarkerCodec.parseFields("t=Hello%20World%2C%20100%25").get("t"), "Hello World, 100%");
    }

    static String enc(String s) { return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8); }

    // ------------------------------------------------------------------ names
    static void names() {
        eq("article from /wiki/ path", MarkerNames.defaultName("https://nucleartech.wiki/wiki/Steel_(alloy)", "", "ignored"), "Steel (alloy)");
        eq("with a section", MarkerNames.defaultName("https://nucleartech.wiki/wiki/Uranium", "Production", ""), "Uranium > Production");
        eq("section equal to the article title is dropped", MarkerNames.defaultName("https://nucleartech.wiki/wiki/Uranium", "uranium", ""), "Uranium");
        eq("percent-escapes in the path are decoded", MarkerNames.defaultName("https://nucleartech.wiki/wiki/%C3%9Cranium", "", ""), "Üranium");
        eq("index.php?title=", MarkerNames.defaultName("https://nucleartech.wiki/index.php?title=Lead_Ingot&action=view", "", ""), "Lead Ingot");
        eq("other address falls back to the page title", MarkerNames.defaultName("https://nucleartech.wiki/", "", "Main Page - Wiki"), "Main Page - Wiki");
        eq("then to the host", MarkerNames.defaultName("https://nucleartech.wiki/", "", ""), "nucleartech.wiki");
        eq("never empty", MarkerNames.defaultName("", "", ""), "Marker");
        eq("long names are cut", MarkerNames.defaultName(WIKI, "x".repeat(500), "").length() <= MarkerCodec.MAX_NAME, true);
        eq("unique: free name", MarkerNames.unique("A", List.of("B")), "A");
        eq("unique: second", MarkerNames.unique("A", List.of("a")), "A (2)");
        eq("unique: third", MarkerNames.unique("A", List.of("A", "A (2)")), "A (3)");
        check("unique keeps within the limit", MarkerNames.unique("x".repeat(MarkerCodec.MAX_NAME), List.of("x".repeat(MarkerCodec.MAX_NAME))).length() <= MarkerCodec.MAX_NAME);
    }

    // ------------------------------------------------------------------ store
    static void store() {
        Mem mem = new Mem();
        MarkerStore s = new MarkerStore(mem);
        eq("empty store", s.size(), 0);
        MarkerStore.AddResult r1 = s.add(WIKI + "#frag", pos("Prod", "First paragraph", 100, 10, 0.2, 500), "Uranium - Wiki", 1000);
        eq("added", r1.status(), MarkerStore.Status.ADDED);
        check("saved", r1.saved());
        eq("address stored without the fragment", r1.marker().url(), WIKI);
        eq("default name has article and section", r1.marker().name(), "Uranium > Heading Prod");
        eq("the write reached the backend", mem.lines.size(), 1);

        // multiple markers on one page, at different places
        MarkerStore.AddResult r2 = s.add(WIKI, pos("Prod", "Second paragraph", 400, 0, 0.5, 800), "", 2000);
        MarkerStore.AddResult r3 = s.add(WIKI, pos("Uses", "Third paragraph", 50, -16, 0.9, 2000), "", 3000);
        eq("second place on the page is added", r2.status(), MarkerStore.Status.ADDED);
        eq("third place on the page is added", r3.status(), MarkerStore.Status.ADDED);
        eq("three markers", s.size(), 3);
        check("ids are unique", s.all().stream().map(Marker::id).distinct().count() == 3);

        // duplicates: the same block, the same section
        MarkerStore.AddResult d1 = s.add(WIKI, pos("Prod", "First paragraph", 130, 40, 0.21, 530), "", 4000);
        eq("same block, nearby: duplicate", d1.status(), MarkerStore.Status.DUPLICATE);
        eq("the existing marker is returned", d1.marker().id(), r1.marker().id());
        eq("a duplicate is not stored", s.size(), 3);
        eq("same block but far apart inside a very long block: a different place", s.add(WIKI, pos("Prod", "First paragraph", 400, 300, 0.3, 800), "", 4500).status(), MarkerStore.Status.ADDED);
        eq("same text in another section: a different place", s.add(WIKI, pos("Other", "First paragraph", 100, 10, 0.2, 500), "", 5000).status(), MarkerStore.Status.ADDED);
        eq("same text on another page: a different place", s.add("https://nucleartech.wiki/wiki/Lead", pos("Prod", "First paragraph", 100, 10, 0.2, 500), "", 6000).status(), MarkerStore.Status.ADDED);
        eq("no text, same section, within a few pixels of an existing marker: duplicate", s.add(WIKI, pos("Prod", "", 410, 0, 0.5, 800), "", 7000).status(), MarkerStore.Status.DUPLICATE);
        eq("no text, same section, somewhere else: a different place", s.add(WIKI, pos("Prod", "", 900, 0, 0.6, 1300), "", 7050).status(), MarkerStore.Status.ADDED);
        eq("and a second one at that spot is a duplicate", s.add(WIKI, pos("Prod", "", 920, 0, 0.6, 1320), "", 7100).status(), MarkerStore.Status.DUPLICATE);
        eq("no anchor: the absolute spot decides", s.add(WIKI, pos("", "", 0, 0, 0.1, 300), "", 8000).status(), MarkerStore.Status.ADDED);
        eq("no anchor, nearby: duplicate", s.add(WIKI, pos("", "", 0, 0, 0.1, 310), "", 8100).status(), MarkerStore.Status.DUPLICATE);

        eq("an address the browser may not open is not added", s.add("javascript:alert(1)", Marker.Position.TOP, "", 1).status(), MarkerStore.Status.NO_ADDRESS);
        eq("null address", s.add(null, Marker.Position.TOP, "", 1).status(), MarkerStore.Status.NO_ADDRESS);

        // default names are unique even for equal defaults
        Mem m2 = new Mem();
        MarkerStore s2 = new MarkerStore(m2);
        s2.add(WIKI, pos("", "t1", 0, 0, 0.1, 100), "", 1);
        s2.add(WIKI, pos("", "t2", 0, 0, 0.5, 900), "", 2);
        eq("second default name is made unique", s2.all().get(1).name(), "Uranium > Heading (2)");

        // ordering: this page first top to bottom, then others in creation order
        MarkerStore s3 = new MarkerStore(new Mem());
        s3.add("https://nucleartech.wiki/wiki/Lead", pos("", "L", 0, 0, 0.5, 500), "", 1);
        s3.add(WIKI, pos("", "low", 0, 0, 0.9, 900), "", 2);
        s3.add(WIKI, pos("", "high", 0, 0, 0.1, 100), "", 3);
        s3.add("https://nucleartech.wiki/wiki/Iron", pos("", "I", 0, 0, 0.5, 500), "", 4);
        List<String> order = new ArrayList<>();
        for (Marker m : s3.ordered(WIKI + "#x")) order.add(m.position().text());
        eq("ordered(): this page top-to-bottom, then the rest in creation order", order, List.of("high", "low", "L", "I"));
        eq("ordered(null) is creation order", s3.ordered(null).get(0).position().text(), "L");
        eq("countFor", s3.countFor(WIKI), 2);
        eq("countFor ignores the fragment", s3.countFor(WIKI + "#a"), 2);
        eq("countFor an unrelated address", s3.countFor("https://example.org/"), 0);
        eq("countFor null", s3.countFor(null), 0);

        // rename and delete
        String id = s3.all().get(1).id();
        check("rename", s3.rename(id, "  My   spot\n "));
        eq("renamed and cleaned", s3.find(id).name(), "My spot");
        check("blank rename rejected", !s3.rename(id, "   "));
        check("rename of an unknown id rejected", !s3.rename("nope", "x"));
        eq("name unchanged after a rejected rename", s3.find(id).name(), "My spot");
        check("delete", s3.delete(id));
        check("deleting again is a no-op", !s3.delete(id));
        eq("marker gone", s3.find(id), null);
        eq("three left", s3.size(), 3);

        // the limit
        MarkerStore full = new MarkerStore(new Mem());
        for (int i = 0; i < MarkerStore.MAX_MARKERS; i++) full.add(WIKI, pos("", "t" + i, 0, 0, 0, i * 1000), "", i);
        eq("full", full.size(), MarkerStore.MAX_MARKERS);
        eq("over the limit", full.add(WIKI, pos("", "one more", 0, 0, 0, 999999), "", 1).status(), MarkerStore.Status.FULL);
        eq("still full, nothing lost", full.size(), MarkerStore.MAX_MARKERS);
    }

    // ------------------------------------------------------------------ persistence
    static void persistence() {
        Mem mem = new Mem();
        MarkerStore s = new MarkerStore(mem);
        Marker keep = s.add(WIKI, pos("Prod", "Para one", 100, 5, 0.25, 640), "", 111).marker();
        Marker gone = s.add(WIKI, pos("Uses", "Para two", 100, 5, 0.75, 1900), "", 222).marker();
        s.rename(keep.id(), "Renamed one");
        s.delete(gone.id());
        // "restart Minecraft": a brand-new store over the same saved lines
        MarkerStore restarted = new MarkerStore(mem);
        eq("survives a restart: count", restarted.size(), 1);
        Marker loaded = restarted.find(keep.id());
        check("survives a restart: same id", loaded != null);
        eq("survives a restart: name change", loaded.name(), "Renamed one");
        eq("survives a restart: address", loaded.url(), WIKI);
        eq("survives a restart: the whole position", loaded.position(), keep.position());
        eq("survives a restart: creation time", loaded.created(), 111L);
        eq("the deleted one stays deleted", restarted.find(gone.id()), null);
        // closing the tab / browser has no effect on markers: the store never knew about tabs.
        // refresh() picks up an edit made to the config by hand, and an edit made elsewhere
        Mem edited = new Mem();
        edited.lines.add(MarkerCodec.encode(new Marker("e1", "Hand made", WIKI, 5, Marker.Position.TOP)));
        MarkerStore live = new MarkerStore(edited);
        eq("loaded", live.size(), 1);
        edited.lines.add(MarkerCodec.encode(new Marker("e2", "Second", "https://nucleartech.wiki/wiki/Lead", 6, Marker.Position.TOP)));
        check("refresh succeeds", live.refresh());
        eq("refresh shows the new line", live.size(), 2);
        edited.lines.clear();
        live.refresh();
        eq("refresh shows the deletion", live.size(), 0);

        // an unreadable config: nothing is ever overwritten
        Mem locked = new Mem();
        locked.lines.add(MarkerCodec.encode(new Marker("k1", "Precious", WIKI, 5, Marker.Position.TOP)));
        locked.failLoad = true;
        MarkerStore blind = new MarkerStore(locked);
        eq("unreadable: size is 0, no crash", blind.size(), 0);
        check("unreadable: not loaded", !blind.isLoaded());
        eq("unreadable: add refused", blind.add(WIKI, pos("", "x", 0, 0, 0, 10), "", 1).status(), MarkerStore.Status.UNAVAILABLE);
        check("unreadable: rename refused", !blind.rename("k1", "x"));
        check("unreadable: delete refused", !blind.delete("k1"));
        eq("unreadable: nothing was written over the saved markers", locked.saves, 0);
        eq("unreadable: the saved line is untouched", locked.lines.size(), 1);
        locked.failLoad = false;
        eq("once readable the saved marker is there", blind.size(), 1);
        check("and now loaded", blind.isLoaded());

        // a failing write is reported, the marker is kept for the session
        Mem noDisk = new Mem();
        MarkerStore ns = new MarkerStore(noDisk);
        ns.size();
        noDisk.failSave = true;
        MarkerStore.AddResult r = ns.add(WIKI, pos("", "x", 0, 0, 0, 10), "", 1);
        eq("write failure: still added", r.status(), MarkerStore.Status.ADDED);
        check("write failure: reported as not saved", !r.saved());
        check("write failure: lastSaveFailed", ns.lastSaveFailed());
        eq("write failure: kept in memory", ns.size(), 1);
        noDisk.failSave = false;
        ns.rename(r.marker().id(), "again");
        check("a later successful write clears the flag", !ns.lastSaveFailed());
        eq("and the config now holds it", noDisk.lines.size(), 1);
    }

    // ------------------------------------------------------------------ corrupted / missing data
    static void corruption() {
        Mem mem = new Mem();
        String good = MarkerCodec.encode(new Marker("g1", "Good", WIKI, 1, pos("A", "t", 1, 2, 0.3, 4)));
        mem.lines.addAll(List.of("", "garbage", "v=1", "v=1&u=javascript%3Aalert%281%29", "v=9&u=" + enc(WIKI), good, "v=1&u=%zz", null == null ? "&&&" : "",
                good.replace("g1", "g1"), // a repeated id
                "v=1&i=g2&n=" + enc("x".repeat(500)) + "&u=" + enc("https://nucleartech.wiki/wiki/Lead")));
        MarkerStore s = new MarkerStore(mem);
        eq("only readable lines are kept", s.size(), 3);
        eq("unreadable lines are counted", s.skippedAtLoad(), 7);
        check("a repeated id is made unique", s.all().stream().map(Marker::id).distinct().count() == 3);
        check("an over-long name is cut", s.all().stream().allMatch(m -> m.name().length() <= MarkerCodec.MAX_NAME));
        check("markers still work after loading a damaged config", s.add(WIKI, pos("Z", "new", 0, 0, 0.9, 900), "", 5).status() == MarkerStore.Status.ADDED);
        eq("the damaged lines are dropped on the next save (the readable ones are all rewritten)", mem.lines.size(), 4);
        MarkerStore again = new MarkerStore(mem);
        eq("and the rewritten config is clean", again.skippedAtLoad(), 0);
        MarkerStore nullLines = new MarkerStore(new MarkerStore.Backend() {
            public List<String> load() { return null; }
            public void save(List<String> l) { }
        });
        eq("a backend that returns nothing is an empty list", nullLines.size(), 0);
        // more lines than the limit: the excess is skipped, not a crash
        Mem many = new Mem();
        for (int i = 0; i < MarkerStore.MAX_MARKERS + 25; i++) many.lines.add(MarkerCodec.encode(new Marker("m" + i, "M" + i, WIKI, i, pos("", "t" + i, 0, 0, 0, i))));
        MarkerStore capped = new MarkerStore(many);
        eq("at most the limit is loaded", capped.size(), MarkerStore.MAX_MARKERS);
        eq("and the rest counted as skipped", capped.skippedAtLoad(), 25);
        // positions that cannot be represented exactly any more are the page script's job (marker_scripts_test.js); here: a marker with no position still opens the page
        Marker bare = MarkerCodec.decode("v=1&u=" + enc(WIKI), "b").get();
        eq("a marker without any position data points at the top of the page", bare.position(), Marker.Position.TOP);
    }


    // ------------------------------------------------------------------ navigation state machine
    static void navigation() {
        Marker m = new Marker("n1", "N", WIKI, 1, Marker.Position.TOP);
        long t0 = 1_000_000;
        Pending fresh = new Pending(m, t0, false);

        // the normal case: request, load starts, load finishes OK -> restore
        Pending armed = MarkerNavigation.loadStarted(fresh, t0 + 50);
        check("a load starting arms the request", armed != null && armed.armed());
        eq("the armed request keeps its marker and time", armed.marker(), m);
        eq("a finished, healthy load restores", MarkerNavigation.loadFinished(armed, t0 + 900, false, 200), Finish.RESTORE);
        eq("a redirect status (3xx) is not an error", MarkerNavigation.loadFinished(armed, t0 + 900, false, 304), Finish.RESTORE);
        eq("status 0 (unknown) restores", MarkerNavigation.loadFinished(armed, t0 + 900, false, 0), Finish.RESTORE);
        eq("a 404 page is reported, not restored", MarkerNavigation.loadFinished(armed, t0 + 900, false, 404), Finish.REPORT_HTTP_ERROR);
        eq("a 500 page is reported", MarkerNavigation.loadFinished(armed, t0 + 900, false, 500), Finish.REPORT_HTTP_ERROR);
        eq("a load error is reported (the shell shows its own error page)", MarkerNavigation.loadFinished(armed, t0 + 900, true, 200), Finish.REPORT_PAGE_FAILED);
        eq("an armed request never expires on its own load", MarkerNavigation.loadFinished(armed, t0 + 10 * MarkerNavigation.EXPIRY_MILLIS, false, 200), Finish.RESTORE);

        // the race: the tab was still loading another page. Its "finished"/"cancelled" callbacks arrive AFTER the request.
        eq("the previous page finishing does not restore on the wrong page", MarkerNavigation.loadFinished(fresh, t0 + 10, false, 200), Finish.IGNORE);
        eq("the previous page being cancelled does not drop the request", MarkerNavigation.loadFailed(fresh, true, false), Failure.KEEP);
        eq("the previous page failing for another address does not drop it", MarkerNavigation.loadFailed(fresh, false, false), Failure.KEEP);
        // ... and the request's own load then goes through normally
        Pending after = MarkerNavigation.loadStarted(fresh, t0 + 20);
        eq("then the marker's own load restores", MarkerNavigation.loadFinished(after, t0 + 700, false, 200), Finish.RESTORE);

        // the marker's own navigation is superseded (the user typed another address / pressed Stop)
        eq("a cancel of the watched load drops the request silently", MarkerNavigation.loadFailed(armed, true, true), Failure.DROP_SILENTLY);
        eq("a cancel of the watched load drops it whatever the address", MarkerNavigation.loadFailed(armed, true, false), Failure.DROP_SILENTLY);
        // the marker's page cannot be loaded
        eq("the marker's page failing is reported", MarkerNavigation.loadFailed(armed, false, true), Failure.DROP_AND_REPORT);
        eq("... even before its load started (DNS errors can come alone)", MarkerNavigation.loadFailed(fresh, false, true), Failure.DROP_AND_REPORT);
        eq("a failure of some other address is not the marker's", MarkerNavigation.loadFailed(armed, false, false), Failure.KEEP);

        // expiry: a request that never started loading must not fire on a much later, unrelated load
        long late = t0 + MarkerNavigation.EXPIRY_MILLIS + 1;
        eq("an old unarmed request is not armed by an unrelated later load", MarkerNavigation.loadStarted(fresh, late), null);
        eq("an old unarmed request is dropped when something finishes", MarkerNavigation.loadFinished(fresh, late, false, 200), Finish.DROP_EXPIRED);
        eq("a request at exactly the limit is still alive", MarkerNavigation.loadStarted(fresh, t0 + MarkerNavigation.EXPIRY_MILLIS) != null, true);

        // nothing pending: nothing happens
        eq("no request: loadStarted", MarkerNavigation.loadStarted(null, t0), null);
        eq("no request: loadFailed", MarkerNavigation.loadFailed(null, false, true), Failure.KEEP);
        eq("no request: loadFinished", MarkerNavigation.loadFinished(null, t0, false, 200), Finish.IGNORE);
        eq("arming twice changes nothing", MarkerNavigation.loadStarted(armed, t0 + 5), armed);

        // a whole sequence, as Chromium delivers it when the user opens a marker while another page is loading
        Pending p = fresh;                                                              // request made
        eq("seq: old page cancelled", MarkerNavigation.loadFailed(p, true, false), Failure.KEEP);
        eq("seq: old page 'finished'", MarkerNavigation.loadFinished(p, t0 + 5, false, 0), Finish.IGNORE);
        p = MarkerNavigation.loadStarted(p, t0 + 10);                                   // marker page starts
        eq("seq: marker page finished", MarkerNavigation.loadFinished(p, t0 + 800, false, 200), Finish.RESTORE);
    }

    // ------------------------------------------------------------------ layout
    static void layout() {
        for (int tabs : new int[]{1, 3, 12}) {
            for (int[] size : new int[][]{{ShellLayout.MIN_W, ShellLayout.MIN_H}, {400, 300}, {900, 600}}) {
                ShellLayout l = new ShellLayout(10, 20, size[0], size[1], tabs);
                String at = " (" + size[0] + "x" + size[1] + ", " + tabs + " tabs)";
                Rect mb = l.markerButton(), zb = l.zoomButton(), t = l.title(), tb = l.toolbar();
                check("marker button inside the toolbar" + at, mb.x() >= tb.x() && mb.right() <= tb.right() && mb.y() >= tb.y() && mb.bottom() <= tb.bottom());
                check("marker button does not overlap the zoom button" + at, mb.right() <= zb.x());
                check("title does not overlap the marker button" + at, t.right() <= mb.x());
                check("title keeps room at every size" + at, t.w() > 100);
                check("marker button does not overlap reload" + at, mb.x() > l.reload().right());
                for (int count : new int[]{0, 1, 5, 8, 50}) {
                    int rows = l.markerRows(count);
                    check("rows at least one, at most the maximum" + at + " count " + count, rows >= 1 && rows <= ShellLayout.MARKER_MAX_ROWS);
                    check("rows never more than there are markers (except the empty line)" + at, rows <= Math.max(1, count));
                    Rect p = l.markerPanel(rows);
                    check("panel inside the window" + at + " count " + count, p.x() >= l.window().x() && p.right() <= l.window().right() && p.bottom() <= l.window().bottom());
                    check("panel starts below the toolbar" + at, p.y() >= tb.bottom());
                    check("add button inside the panel header" + at, l.markerAdd(rows).x() >= p.x() && l.markerAdd(rows).right() <= p.right() && l.markerAdd(rows).bottom() <= p.y() + ShellLayout.MARKER_HEADER);
                    for (int i = 0; i < rows; i++) {
                        Rect row = l.markerRow(rows, i), del = l.markerDelete(rows, i);
                        check("row " + i + " inside the panel" + at, row.x() >= p.x() && row.right() <= p.right() && row.bottom() <= p.bottom());
                        check("delete cell inside its row" + at, del.x() >= row.x() && del.right() <= row.right() && del.y() == row.y());
                        eq("hit on a row's name" + at, l.hit(row.x() + 3, row.y() + 3, 0, false, false, false, rows), new Hit(Part.MARKER_ROW, i));
                        eq("hit on a row's delete cell" + at, l.hit(del.x() + 3, del.y() + 3, 0, false, false, false, rows), new Hit(Part.MARKER_DELETE, i));
                    }
                    Rect add = l.markerAdd(rows);
                    eq("hit on the add button" + at, l.hit(add.x() + 3, add.y() + 3, 0, false, false, false, rows).part(), Part.MARKER_ADD);
                    eq("hit on the panel header (not a control)" + at, l.hit(p.x() + 3, p.y() + 3, 0, false, false, false, rows).part(), Part.MARKER_PANEL);
                    eq("with the panel closed the same spot is the page" + at, l.hit(p.x() + 3, p.bottom() - 2, 0, false, false, false, 0).part(), Part.CONTENT);
                    eq("the panel is drawn over the zoom menu and takes its clicks" + at, l.hit(p.x() + 3, p.y() + 3, 0, false, true, true, rows).part(), Part.MARKER_PANEL);
                }
                eq("the marker button is hit" + at, l.hit(mb.x() + 2, mb.y() + 2, 0, false, false, false).part(), Part.MARKER_BUTTON);
                eq("the zoom button is still hit" + at, l.hit(zb.x() + 2, zb.y() + 2, 0, false, false, false).part(), Part.ZOOM_BUTTON);
            }
        }
        // the old hit() overload is unchanged: no marker part can come from it
        ShellLayout l = new ShellLayout(0, 0, 400, 300, 2);
        for (int y = 0; y < 300; y += 7) for (int x = 0; x < 400; x += 7) {
            Part p = l.hit(x, y, 0, false, false, false).part();
            check("old overload never returns a marker panel part", p != Part.MARKER_PANEL && p != Part.MARKER_ADD && p != Part.MARKER_ROW && p != Part.MARKER_DELETE);
        }
        // a window too narrow for the panel's width: the panel shrinks to the toolbar
        ShellLayout narrow = new ShellLayout(0, 0, ShellLayout.MIN_W, ShellLayout.MIN_H, 1);
        check("the panel is never wider than the toolbar", narrow.markerPanel(3).w() <= narrow.toolbar().w());
    }

    // ------------------------------------------------------------------ shortcuts
    static void shortcuts() {
        int ctrl = Shortcuts.MOD_CONTROL, shift = Shortcuts.MOD_SHIFT;
        Shortcuts.Match d = Shortcuts.match(68, ctrl, 8);
        check("Ctrl+D adds a marker", d != null && d.action() == Shortcuts.Action.ADD_MARKER);
        Shortcuts.Match o = Shortcuts.match(79, ctrl | shift, 8);
        check("Ctrl+Shift+O shows the markers", o != null && o.action() == Shortcuts.Action.TOGGLE_MARKERS);
        check("plain D is not a shortcut (it is typed into the page)", Shortcuts.match(68, 0, 8) == null);
        check("Ctrl+Shift+D is not claimed", Shortcuts.match(68, ctrl | shift, 8) == null);
        check("Ctrl+O alone is not claimed", Shortcuts.match(79, ctrl, 8) == null);
        check("Alt+D is still the address bar", Shortcuts.match(68, Shortcuts.MOD_ALT, 8).action() == Shortcuts.Action.FOCUS_ADDRESS_BAR);
        check("Ctrl+F still finds", Shortcuts.match(70, ctrl, 8).action() == Shortcuts.Action.FIND);
    }
}
