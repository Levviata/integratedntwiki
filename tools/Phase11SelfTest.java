import com.levviata.integratedntwiki.browser.ExternalLaunch;
import com.levviata.integratedntwiki.browser.ExternalLaunch.DesktopSupport;
import com.levviata.integratedntwiki.browser.ExternalLaunch.Kind;
import com.levviata.integratedntwiki.browser.ExternalLaunch.Route;
import com.levviata.integratedntwiki.browser.UrlInput;
import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.shell.ControlList;
import com.levviata.integratedntwiki.shell.FaviconStore;
import com.levviata.integratedntwiki.shell.ShellLayout;
import com.levviata.integratedntwiki.shell.ShellLayout.Part;
import com.levviata.integratedntwiki.shell.Shortcuts;
import com.levviata.integratedntwiki.shell.desktop.Box;
import com.levviata.integratedntwiki.shell.desktop.DesktopSessionState;
import java.util.List;
import java.util.Optional;

/** Pure checks for phase 11: xmpp: links, config-aware external dispatch, controls key map, desktop session state, favicon seeding. */
public class Phase11SelfTest {
    static int pass, fail;
    static void check(String name, boolean ok) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + name); } }

    static final String XMPP = "xmpp:uffr_7894@macaw.me";

    public static void main(String[] a) {
        uris();
        dispatch();
        controls();
        layout();
        session();
        favicon();
        System.out.println("phase 11: " + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }

    static void uris() {
        check("xmpp is xmpp", WikiUrls.isXmpp(XMPP));
        check("xmpp is not mailto", !WikiUrls.isMailto(XMPP));
        check("mailto is not xmpp", !WikiUrls.isXmpp("mailto:a@b.com"));
        check("xmpp external protocol", WikiUrls.isExternalProtocol(XMPP) && WikiUrls.isExternalProtocol("mailto:a@b.com"));
        check("web is not external protocol", !WikiUrls.isExternalProtocol("https://nucleartech.wiki/"));
        check("scheme case-insensitive", WikiUrls.isXmpp("XMPP:uffr_7894@macaw.me"));
        check("full uri preserved", WikiUrls.normalizeXmpp(XMPP).equals(Optional.of(XMPP)));
        check("uri parses", WikiUrls.normalizeXmpp(XMPP).map(u -> java.net.URI.create(u).getSchemeSpecificPart()).equals(Optional.of("uffr_7894@macaw.me")));
        check("resource kept", WikiUrls.normalizeXmpp("xmpp:room@conference.macaw.me/nick").isPresent());
        check("message action + body kept", WikiUrls.normalizeXmpp("xmpp:uffr_7894@macaw.me?message;body=Hello%20there").equals(Optional.of("xmpp:uffr_7894@macaw.me?message;body=Hello%20there")));
        check("join action", WikiUrls.normalizeXmpp("xmpp:room@conference.macaw.me?join").isPresent());
        check("empty rejected", WikiUrls.normalizeXmpp("xmpp:").isEmpty());
        check("authority form rejected", WikiUrls.normalizeXmpp("xmpp://me@macaw.me/you@macaw.me").isEmpty());
        check("no local part rejected", WikiUrls.normalizeXmpp("xmpp:macaw.me").isEmpty());
        check("ip literal rejected", WikiUrls.normalizeXmpp("xmpp:a@127.0.0.1").isEmpty());
        check("localhost rejected", WikiUrls.normalizeXmpp("xmpp:a@localhost").isEmpty());
        check("crlf rejected", WikiUrls.normalizeXmpp("xmpp:a@macaw.me\r\nBcc: x").isEmpty());
        check("space rejected", WikiUrls.normalizeXmpp("xmpp:a b@macaw.me").isEmpty());
        check("fragment rejected", WikiUrls.normalizeXmpp("xmpp:a@macaw.me#x").isEmpty());
        check("unknown action rejected", WikiUrls.normalizeXmpp("xmpp:a@macaw.me?evil").isEmpty());
        check("unknown key rejected", WikiUrls.normalizeXmpp("xmpp:a@macaw.me?message;cmd=calc").isEmpty());
        check("non-ascii rejected", WikiUrls.normalizeXmpp("xmpp:\u00e9@macaw.me").isEmpty());
        check("not a tab target", !WikiUrls.isTopLevelAllowed(XMPP));
        check("external open allowed", WikiUrls.isExternalOpenAllowed(XMPP));
        check("external open still refuses javascript", !WikiUrls.isExternalOpenAllowed("javascript:alert(1)"));
        check("address bar keeps xmpp", UrlInput.toUrl(XMPP).equals(Optional.of(XMPP)));
        check("bare address is mail", UrlInput.toUrl("someone@example.com").equals(Optional.of("mailto:someone@example.com")));
        check("bare xmpp-looking address stays mail", UrlInput.toUrl("uffr_7894@macaw.me").equals(Optional.of("mailto:uffr_7894@macaw.me")));
    }

    static void dispatch() {
        check("kind web", ExternalLaunch.kindOf("https://x.org/") == Kind.WEB);
        check("kind mail", ExternalLaunch.kindOf("mailto:a@b.com") == Kind.MAIL);
        check("kind xmpp", ExternalLaunch.kindOf(XMPP) == Kind.XMPP);
        java.util.function.Predicate<String> exists = p -> p.equals("C:\\Browsers\\fx.exe");
        check("configured: plain", ExternalLaunch.configuredBrowser("C:\\Browsers\\fx.exe", exists).isPresent());
        check("configured: quoted", ExternalLaunch.configuredBrowser("  \"C:\\Browsers\\fx.exe\" ", exists).equals(Optional.of("C:\\Browsers\\fx.exe")));
        check("configured: missing file", ExternalLaunch.configuredBrowser("C:\\Nope\\x.exe", exists).isEmpty());
        check("configured: empty", ExternalLaunch.configuredBrowser("", exists).isEmpty() && ExternalLaunch.configuredBrowser(null, exists).isEmpty());
        check("configured: embedded newline", ExternalLaunch.configuredBrowser("C:\\Browsers\\f\nx.exe", p -> true).isEmpty());
        Optional<String> fx = Optional.of("C:\\Browsers\\fx.exe");
        DesktopSupport both = new DesktopSupport(true, true);
        var mailCfg = ExternalLaunch.plan(Kind.MAIL, "mailto:a@b.com", fx, both, "Windows 11");
        check("mail + configured browser -> that browser", mailCfg.route() == Route.CONFIGURED_BROWSER && mailCfg.command().equals(List.of("C:\\Browsers\\fx.exe", "mailto:a@b.com")));
        var mailNone = ExternalLaunch.plan(Kind.MAIL, "mailto:a@b.com", Optional.empty(), both, "Windows 11");
        check("mail without browser -> desktop mail", mailNone.route() == Route.DESKTOP_MAIL);
        var mailNoDesktop = ExternalLaunch.plan(Kind.MAIL, "mailto:a@b.com", Optional.empty(), DesktopSupport.NONE, "Windows 11");
        check("mail without anything -> OS command", mailNoDesktop.route() == Route.OS_COMMAND && mailNoDesktop.command().get(0).equals("rundll32"));
        var webCfg = ExternalLaunch.plan(Kind.WEB, "https://nucleartech.wiki/", fx, both, "Linux");
        check("web + configured -> configured", webCfg.route() == Route.CONFIGURED_BROWSER);
        check("web default -> desktop browse", ExternalLaunch.plan(Kind.WEB, "https://x.org/", Optional.empty(), both, "Linux").route() == Route.DESKTOP_BROWSE);
        var xmppCfg = ExternalLaunch.plan(Kind.XMPP, XMPP, fx, both, "Windows 11");
        check("xmpp never goes to the web browser", xmppCfg.route() == Route.DESKTOP_BROWSE);
        var xmppNo = ExternalLaunch.plan(Kind.XMPP, XMPP, fx, DesktopSupport.NONE, "Linux");
        check("xmpp without desktop -> xdg-open", xmppNo.route() == Route.OS_COMMAND && xmppNo.command().equals(List.of("xdg-open", XMPP)));
        check("os command mac", ExternalLaunch.osCommand(XMPP, "Mac OS X").equals(List.of("open", XMPP)));
        check("os command windows keeps whole uri as one argument", ExternalLaunch.osCommand(XMPP, "Windows 10").equals(List.of("rundll32", "url.dll,FileProtocolHandler", XMPP)));
    }

    static void controls() {
        var bindings = Shortcuts.bindings(24);
        boolean roundTrip = true;
        for (var b : bindings) {
            Shortcuts.Match m = Shortcuts.match(b.key(), b.modifiers(), 24);
            roundTrip &= m != null && m.action() == b.action() && m.tab() == b.tab();
        }
        check("every listed chord matches its action", roundTrip && !bindings.isEmpty());
        var described = Shortcuts.describe(24);
        java.util.Set<Shortcuts.Action> seen = new java.util.HashSet<>();
        for (var d : described) seen.add(d.action());
        check("every action of the table is listed", seen.containsAll(java.util.EnumSet.allOf(Shortcuts.Action.class)));
        check("close tab text", described.stream().anyMatch(d -> d.action() == Shortcuts.Action.CLOSE_TAB && d.keys().contains("Ctrl+W")));
        check("tab range text", described.stream().anyMatch(d -> d.action() == Shortcuts.Action.SELECT_TAB && d.keys().startsWith("Ctrl+1 to 8")));
        check("fewer tabs -> shorter range", Shortcuts.describe(3).stream().anyMatch(d -> d.action() == Shortcuts.Action.SELECT_TAB && d.keys().startsWith("Ctrl+1 to 3")));
        check("chord name order", Shortcuts.chordName(Shortcuts.MOD_CONTROL | Shortcuts.MOD_SHIFT, 'T').equals("Ctrl+Shift+T"));
        check("key names", Shortcuts.keyName(290).equals("F1") && Shortcuts.keyName(262).equals("Right") && Shortcuts.keyName('Q').equals("Q"));

        var labels = new ControlList.Labels("Controls", "Mod keys", "Browser", "Mouse", "Not bound", "conflicts with", "Anywhere", "In browser", "none");
        var game = List.of(
                new ControlList.Entry("key.integratedntwiki.openWiki", "Open wiki", "H", false, List.of()),
                new ControlList.Entry("key.integratedntwiki.toggleUrlBar", "URL bar", "Alt + U", false, List.of()),
                new ControlList.Entry("key.integratedntwiki.openControlList", "Controls", "K", false, List.of("Some other key")),
                new ControlList.Entry("key.integratedntwiki.chromiumTest", "Window", "", true, List.of()));
        var lines = ControlList.build(game, described, labels);
        check("first line is the mod keys heading", lines.get(0).type() == ControlList.Type.HEADING && lines.get(0).left().equals("Mod keys"));
        check("plain row", lines.get(1).left().equals("Open wiki") && lines.get(1).right().equals("H") && lines.get(1).note().equals("Anywhere") && !lines.get(1).warn());
        check("browser-only context", lines.get(2).note().equals("In browser"));
        check("conflict shown and flagged", lines.get(3).warn() && lines.get(3).note().equals("conflicts with Some other key"));
        check("unbound shown and flagged", lines.get(4).warn() && lines.get(4).right().equals("Not bound"));
        check("browser section follows", lines.get(5).type() == ControlList.Type.HEADING && lines.get(5).left().equals("Browser"));
        check("mouse section last", lines.stream().anyMatch(l -> l.type() == ControlList.Type.HEADING && l.left().equals("Mouse")));
        check("browser rows come from the table", lines.stream().anyMatch(l -> l.left().equals("New tab") && l.right().equals("Ctrl+T")));
        check("empty game list says so", ControlList.build(List.of(), described, labels).get(1).type() == ControlList.Type.EMPTY);
        check("action name", ControlList.actionName(Shortcuts.Action.FOCUS_ADDRESS_BAR).equals("Focus address bar"));
        check("scroll clamps", ControlList.clampScroll(99, 30, 10) == 20 && ControlList.clampScroll(-4, 30, 10) == 0 && ControlList.clampScroll(5, 4, 10) == 0);
    }

    static void layout() {
        ShellLayout l = new ShellLayout(10, 10, 700, 500, 3);
        var k = l.keysButton();
        check("keys button left of marker", k.right() <= l.markerButton().x() && k.y() == l.markerButton().y());
        check("title stops before keys button", l.title().right() <= k.x());
        check("keys button hit", l.hit(k.x() + 2, k.y() + 2, 0).part() == Part.KEYS_BUTTON);
        var p = l.keysPanel();
        check("panel inside content", p.x() >= l.content().x() && p.right() <= l.content().right() && p.y() >= l.content().y() && p.bottom() <= l.content().bottom());
        int px = p.x() + p.w() / 2, py = p.y() + p.h() / 2;
        check("closed: content", l.hit(px, py, 0).part() == Part.CONTENT);
        check("open: panel takes the click", l.hit(px, py, 0, false, false, false, 0, true).part() == Part.KEYS_PANEL);
        var c = l.keysClose();
        check("open: close cell", l.hit(c.x() + 1, c.y() + 1, 0, false, false, false, 0, true).part() == Part.KEYS_CLOSE);
        check("open: toolbar stays live", l.hit(k.x() + 2, k.y() + 2, 0, false, false, false, 0, true).part() == Part.KEYS_BUTTON);
        check("open: tab bar stays live", l.hit(l.tab(1).x() + 2, l.tab(1).y() + 2, 0, false, false, false, 0, true).part() == Part.TAB);
        check("rows fit", l.keysRows() >= 1 && l.keysRows() * ShellLayout.KEYS_ROW <= l.keysBody().h() + ShellLayout.KEYS_ROW);
        ShellLayout tiny = new ShellLayout(0, 0, ShellLayout.MIN_W, ShellLayout.MIN_H, 1);
        check("smallest window: panel not negative", tiny.keysPanel().w() >= 0 && tiny.keysPanel().h() >= 0 && tiny.keysRows() >= 1);
    }

    static void session() {
        Box b = new Box(120, -40, 1280, 720);
        var s = DesktopSessionState.of(b, "https://nucleartech.wiki/w/index.php?title=A").orElseThrow();
        String text = s.encode();
        check("encode format", text.startsWith("120,-40,1280,720|https://nucleartech.wiki/"));
        var back = DesktopSessionState.decode(text, WikiUrls::isTopLevelAllowed).orElseThrow();
        check("round trip bounds", back.bounds().equals(b));
        check("round trip url", back.url().equals(s.url()));
        check("a bar inside the url survives when the policy allows it", DesktopSessionState.decode("0,0,800,600|http://x/a|b", u -> true).map(x -> x.url().equals("http://x/a|b")).orElse(false));
        check("the policy still drops it when it does not", DesktopSessionState.decode("0,0,800,600|http://x/a|b", WikiUrls::isTopLevelAllowed).map(x -> x.url().isEmpty()).orElse(false));
        check("empty string -> nothing", DesktopSessionState.decode("", u -> true).isEmpty() && DesktopSessionState.decode(null, u -> true).isEmpty());
        check("garbage -> nothing", DesktopSessionState.decode("hello", u -> true).isEmpty() && DesktopSessionState.decode("1,2,3|x", u -> true).isEmpty() && DesktopSessionState.decode("a,b,c,d|x", u -> true).isEmpty());
        check("tiny window -> nothing", DesktopSessionState.decode("0,0,10,10|", u -> true).isEmpty());
        check("huge window -> nothing", DesktopSessionState.decode("0,0,99999,500|", u -> true).isEmpty());
        check("disallowed page dropped, place kept", DesktopSessionState.decode("0,0,800,600|javascript:alert(1)", WikiUrls::isTopLevelAllowed).map(x -> x.url().isEmpty() && x.bounds().w() == 800).orElse(false));
        check("no page is fine", DesktopSessionState.decode("0,0,800,600", u -> true).map(x -> x.url().isEmpty()).orElse(false));
        check("no bounds -> nothing to save", DesktopSessionState.of(null, "https://nucleartech.wiki/").isEmpty());
        check("bad bounds -> nothing to save", DesktopSessionState.of(new Box(0, 0, 5, 5), "x").isEmpty());
        check("page-only state encodes with an empty place", DesktopSessionState.withPage(null, "https://nucleartech.wiki/wiki/A").map(x -> x.encode().equals("|https://nucleartech.wiki/wiki/A")).orElse(false));
        check("page-only state round-trips", DesktopSessionState.decode("|https://nucleartech.wiki/wiki/A", WikiUrls::isTopLevelAllowed).map(x -> x.bounds() == null && x.url().endsWith("/wiki/A")).orElse(false));
        check("page-only state with a disallowed page -> nothing", DesktopSessionState.decode("|javascript:alert(1)", WikiUrls::isTopLevelAllowed).isEmpty());
        check("no place and no page -> nothing to save", DesktopSessionState.withPage(null, "").isEmpty() && DesktopSessionState.withPage(null, null).isEmpty());
        check("a bad place is dropped, the page kept", DesktopSessionState.withPage(new Box(0, 0, 5, 5), "https://nucleartech.wiki/").map(x -> x.bounds() == null).orElse(false));
        check("the place is kept with the page", DesktopSessionState.withPage(b, "https://nucleartech.wiki/").map(x -> x.encode().startsWith("120,-40,1280,720|")).orElse(false));
        check("null url saved as empty", DesktopSessionState.of(b, null).map(x -> x.encode().endsWith("|")).orElse(false));
    }

    static void favicon() {
        FaviconStore store = new FaviconStore();
        check("not seeded", !store.hasShared());
        int[] pixels = new int[256];
        pixels[0] = 0xFF112233;
        var slot = store.seedShared("wiki", pixels);
        check("seeded", store.hasShared() && slot.pixels() == pixels);
        var lookup = store.request("https://nucleartech.wiki/favicon.ico", false, 0);
        check("guessed icon url is not fetched once seeded", !lookup.fetch() && lookup.slot() == slot);
        check("resolve falls back to the seed", store.resolve(null) == slot);
    }
}
