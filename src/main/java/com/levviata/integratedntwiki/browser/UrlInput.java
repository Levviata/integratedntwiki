package com.levviata.integratedntwiki.browser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Turns what the user typed into the URL bar into a URL. The result is only a candidate: the caller must still pass it
 * through {@link WikiUrls#isTopLevelAllowed}, so nothing typed here can leave nucleartech.wiki.
 */
public final class UrlInput {
    /** MediaWiki search: jumps straight to an exact article, otherwise lists title and text matches. */
    public static final String SEARCH_URL = "https://nucleartech.wiki/w/index.php?title=Special%3ASearch&go=Go&search=";

    private static final Pattern WIKI_HOST = Pattern.compile("(?i)nucleartech\\.wiki(?=[/:?#]|$).*", Pattern.DOTALL);
    private static final Pattern LOOKS_LIKE_HOST = Pattern.compile("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}(:\\d+)?([/?#]\\S*)?");
    private static final Pattern OPAQUE_SCHEME = Pattern.compile("(?i)(javascript|data|file|mailto|xmpp|about|blob|view-source|chrome|ftp):.*", Pattern.DOTALL);

    /**
     * A bare address such as {@code someone@example.com}: no scheme, no spaces; it opens the mail program rather than a wiki search.
     * A bare address is always an e-mail address: an XMPP address needs its {@code xmpp:} prefix (the two look the same).
     */
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+'!#$&*/=^`{|}~-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");

    private UrlInput() {}


    /** An article title as the last part of a /wiki/ address: spaces become underscores, everything else is percent-encoded. */
    public static String encodeTitle(String title) {
        return URLEncoder.encode(title.trim().replace(' ', '_'), StandardCharsets.UTF_8).replace("+", "%20");
    }
    public static Optional<String> toUrl(String typed) {
        String text = typed == null ? "" : typed.strip();
        if (text.isEmpty()) return Optional.empty();
        if (text.contains("://") || OPAQUE_SCHEME.matcher(text).matches()) return Optional.of(text); // the policy decides
        if (EMAIL.matcher(text).matches()) return Optional.of("mailto:" + text);
        if (text.startsWith("//")) return Optional.of("https:" + text);
        if (WIKI_HOST.matcher(text).matches() || LOOKS_LIKE_HOST.matcher(text).matches()) return Optional.of("https://" + text);
        if (text.startsWith("/wiki/") || text.startsWith("/w/")) return Optional.of("https://" + WikiUrls.WIKI_HOST + text);
        return Optional.of(SEARCH_URL + URLEncoder.encode(text, StandardCharsets.UTF_8));
    }
}
