import com.levviata.integratedntwiki.browser.WikiUrls;
import com.levviata.integratedntwiki.browser.WikiUrls.Kind;

/**
 * Plain-Java checks for the navigation boundary (no test framework needed).
 * Run: javac -d out src/main/java/com/levviata/integratedntwiki/browser/WikiUrls.java tools/WikiUrlsSelfTest.java && java -cp out WikiUrlsSelfTest
 */
public class WikiUrlsSelfTest {
    static int failures, checks;

    static void check(String what, boolean actual, boolean expected) {
        checks++;
        if (actual != expected) {
            failures++;
            System.out.println("FAIL: " + what + " -> " + actual + ", expected " + expected);
        }
    }

    static void top(String url, boolean expected) {
        check("top-level " + url, WikiUrls.isTopLevelAllowed(url), expected);
    }

    static void sub(String url, Kind kind, boolean expected) {
        check(kind + " " + url, WikiUrls.isAllowed(url, kind), expected);
    }

    static void ext(String url, boolean expected) {
        check("external " + url, WikiUrls.isExternalOpenAllowed(url), expected);
    }

    public static void main(String[] args) {
        // allowed top-level
        top("https://nucleartech.wiki/", true);
        top("https://nucleartech.wiki", true);
        top("https://nucleartech.wiki/wiki/Main_Page", true);
        top("https://NUCLEARTECH.WIKI/", true);
        top("https://nucleartech.wiki:443/wiki/Steel?action=raw#x", true);
        top("https://nucleartech.wiki/wiki/Special:Search?search=a%20b&go=Go", true);

        // hostname-substring and userinfo bypasses
        top("https://nucleartech.wiki.evil.example/", false);
        top("https://evil.example/nucleartech.wiki", false);
        top("https://evil.example/?u=https://nucleartech.wiki/", false);
        top("https://nucleartech.wiki@evil.example/", false);
        top("https://nucleartech.wiki:443@evil.example/", false);
        top("https://nucleartech.wiki%2f@evil.example/", false);
        top("https://user:pw@nucleartech.wiki/", false);
        top("https://evilnucleartech.wiki/", false);
        top("https://xnucleartech.wiki/", false);
        top("https://sub.nucleartech.wiki/", false);
        top("https://www.nucleartech.wiki/", false);
        top("https://nucleartech.wiki./", false);
        top("https://nucleartech.wiki.:443/", false);

        // parser-differential tricks
        top("https://nucleartech.wiki\\@evil.example/", false);
        top("https://evil.example\\.nucleartech.wiki/", false);
        top("https:\\\\evil.example/", false);
        top("https://nucleartech.wiki/\t.evil", false);
        top("https://nucleartech.wiki/ x", false);
        top(" https://nucleartech.wiki/", false);
        top("https://nucleartech.wiki/\n", false);
        top("https://nucle\u0430rtech.wiki/", false); // Cyrillic a
        top("https://nucleartech.wiki\u3002evil.example/", false); // ideographic full stop
        top("https:nucleartech.wiki", false);
        top("https:///nucleartech.wiki/", false);
        top("https://nucleartech_wiki/", false);

        // ports
        top("https://nucleartech.wiki:8443/", false);
        top("https://nucleartech.wiki:80/", false);
        top("https://nucleartech.wiki:0/", false);

        // schemes and local destinations
        top("http://nucleartech.wiki/", false);
        top("file:///C:/Windows/win.ini", false);
        top("file://nucleartech.wiki/etc/passwd", false);
        top("ftp://nucleartech.wiki/", false);
        top("ws://nucleartech.wiki/", false);
        top("wss://nucleartech.wiki/", false);
        top("javascript:alert(1)", false);
        top("data:text/html,<h1>x</h1>", false);
        top("blob:https://nucleartech.wiki/1234", false);
        top("about:blank", false);
        top("chrome://version", false);
        top("view-source:https://nucleartech.wiki/", false);
        top("http://localhost:8080/", false);
        top("https://localhost/", false);
        top("https://127.0.0.1/", false);
        top("https://[::1]/", false);
        top("https://2130706433/", false);
        top("https://0x7f.1/", false);
        top("https://192.168.0.1/", false);
        top("https://169.254.169.254/", false);
        top("", false);
        top(null, false);
        top("not a url", false);
        top("//nucleartech.wiki/", false);
        top("/wiki/Main_Page", false);
        top("https://nucleartech.wiki/" + "a".repeat(9000), false);

        // subresources
        sub("https://nucleartech.wiki/w/load.php?modules=x", Kind.OTHER, true);
        sub("https://nucleartech.wiki/w/images/a.png", Kind.IMAGE, true);
        sub("https://liberapay.com/assets/widgets/donate.svg", Kind.IMAGE, true);
        sub("https://liberapay.com/assets/widgets/donate.svg", Kind.OTHER, false);
        sub("https://liberapay.com/", Kind.MAIN_FRAME, false);
        sub("https://liberapay.com/", Kind.SUB_FRAME, false);
        sub("https://u-group13.org/images/buttons/miku.gif", Kind.IMAGE, true);
        sub("https://u-group13.org/images/buttons/miku.gif", Kind.OTHER, false);
        sub("https://u-group13.org/", Kind.MAIN_FRAME, false);
        sub("https://evil.example/a.png", Kind.IMAGE, false);
        sub("https://upload.wikimedia.org/wikipedia/commons/b/b0/Broken_link.png?utm_source=commons.wikimedia.org", Kind.IMAGE, true);
        sub("https://upload.wikimedia.org/wikipedia/commons/b/b0/Broken_link.png", Kind.OTHER, false);
        sub("https://upload.wikimedia.org/", Kind.MAIN_FRAME, false);
        sub("https://thumb.wikimedia.org/wikipedia/commons/thumb/b/b0/Broken_link.png/60px-Broken_link.png?utm_source=commons.wikimedia.org", Kind.IMAGE, true);
        sub("https://thumb.wikimedia.org/wikipedia/commons/thumb/b/b0/Broken_link.png/60px-Broken_link.png", Kind.OTHER, false);
        sub("https://thumb.wikimedia.org/", Kind.MAIN_FRAME, false);
        sub("https://thumb.wikimedia.org.evil.example/a.png", Kind.IMAGE, false);
        sub("https://commons.wikimedia.org/w/index.php?title=MediaWiki:Filepage.css&action=raw&ctype=text/css", Kind.OTHER, false);
        sub("http://upload.wikimedia.org/a.png", Kind.IMAGE, false);
        sub("https://upload.wikimedia.org.evil.example/a.png", Kind.IMAGE, false);
        sub("https://liberapay.com.evil.example/a.png", Kind.IMAGE, false);
        sub("https://evil.example/liberapay.com", Kind.IMAGE, false);
        sub("http://liberapay.com/a.svg", Kind.IMAGE, false);
        sub("data:image/svg+xml,<svg xmlns='http://www.w3.org/2000/svg'/>", Kind.IMAGE, true);
        sub("data:text/html,<h1>x</h1>", Kind.SUB_FRAME, false);
        sub("data:text/html,<h1>x</h1>", Kind.MAIN_FRAME, false);
        sub("blob:https://nucleartech.wiki/8f2c", Kind.OTHER, true);
        sub("blob:https://evil.example/8f2c", Kind.OTHER, false);
        sub("about:blank", Kind.SUB_FRAME, true);
        sub("about:blank", Kind.OTHER, false);
        sub("https://nucleartech.wiki/wiki/Steel", Kind.SUB_FRAME, true);
        sub("https://evil.example/", Kind.SUB_FRAME, false);
        sub("file:///C:/x.png", Kind.IMAGE, false);
        sub("ftp://nucleartech.wiki/x.png", Kind.IMAGE, false);

        // external-open (a blocked link handed to the user's own browser)
        ext("https://github.com/HbmMods/Hbm-s-Nuclear-Tech-GIT", true);
        ext("http://example.com/page?x=1", true);
        ext("https://discord.gg/abc", true);
        ext("file:///C:/Windows/win.ini", false);
        ext("javascript:alert(1)", false);
        ext("mailto:a@b.c", false); // not a public domain (one-letter TLD)
        // mailto: (regression: these were all refused)
        ext("mailto:someone@example.com", true);
        ext("MAILTO:someone@example.com", true);
        ext("mailto:a@example.com,b@example.org", true);
        ext("mailto:someone@example.com?subject=Hello%20there&body=Line%201%0D%0ALine%202", true);
        ext("mailto:someone@example.com?subject=Caf%C3%A9&cc=c@example.com&bcc=d@example.com", true);
        ext("mailto:?to=someone@example.com&subject=Hi", true);
        ext("mailto:someone%40example.com", true);
        ext("mailto:someone@example.com?body=a|b^c", true); // raw characters Chromium may leave are re-encoded
        ext("mailto:someone@example.com?attach=C:/secret.txt", false); // unknown header
        ext("mailto:someone@example.com?attachment=x", false);
        ext("mailto:someone@example.com?subject=Hi%0D%0ABcc:evil@example.com", false); // header injection
        ext("mailto:someone@example.com?subject=%ZZ", false); // bad escape
        ext("mailto:someone@example.com?subject=%", false); // truncated escape
        ext("mailto:someone@example.com?subject=%C3", false); // invalid UTF-8
        ext("mailto:someone@localhost", false);
        ext("mailto:someone@10.0.0.1", false);
        ext("mailto:not an address", false);
        ext("mailto:someone@example.com#frag", false);
        ext("mailto:someone@example.com?subject", false);
        ext("mailto:someone@exa\u00e9mple.com", false);
        check("normalizeMailto encodes |", WikiUrls.normalizeMailto("mailto:someone@example.com?body=a|b").map(s -> !s.contains("|") && s.contains("%7C")).orElse(false), true);
        check("mailto is never a top-level page", WikiUrls.isTopLevelAllowed("mailto:someone@example.com"), false);
        check("mailto is not a subresource", WikiUrls.isAllowed("mailto:someone@example.com", Kind.IMAGE), false);
        ext("steam://run/1", false);
        ext("ms-msdt:/id", false);
        ext("http://localhost/", false);
        ext("http://127.0.0.1/", false);
        ext("http://[::1]/", false);
        ext("http://2130706433/", false);
        ext("http://0x7f.0.0.1/", false);
        ext("http://017700000001/", false);
        ext("http://10.0.0.1/", false);
        ext("http://192.168.1.1/", false);
        ext("http://intranet/", false);
        ext("http://router.local/", false);
        ext("http://printer.lan/", false);
        ext("http://foo.internal/", false);
        ext("http://user:pw@example.com/", false);
        ext("http://example.com\\@evil.example/", false);
        ext("http://example.com./", false);
        ext("http://exa mple.com/", false);

        System.out.println(checks + " checks, " + failures + " failures");
        if (failures > 0) System.exit(1);
    }
}
