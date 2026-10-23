package com.levviata.integratedntwiki.shell;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collection;
import java.util.Locale;

/** Default marker names. Pure. */
public final class MarkerNames {
    private MarkerNames() {}

    /**
     * "Article" or "Article > Section". The article comes from the address (a MediaWiki {@code /wiki/Some_Title} or
     * {@code index.php?title=Some_Title}), which is the wiki's own name for the page and has no site suffix; the page
     * title is the fallback for any other address. The section is left out when it is just the article's own title.
     */
    public static String defaultName(String url, String heading, String pageTitle) {
        String article = articleFromUrl(url);
        if (article.isEmpty()) article = MarkerCodec.cleanText(pageTitle, MarkerCodec.MAX_NAME);
        if (article.isEmpty()) article = hostOf(url);
        String section = MarkerCodec.cleanText(heading, MarkerCodec.MAX_HEADING);
        String name = section.isEmpty() || section.equalsIgnoreCase(article) ? article : article + " > " + section;
        name = MarkerCodec.cleanText(name, MarkerCodec.MAX_NAME);
        return name.isEmpty() ? "Marker" : name;
    }

    static String articleFromUrl(String url) {
        if (url == null) return "";
        try {
            URI uri = new URI(url);
            String path = uri.getPath();
            if (path != null && path.regionMatches(true, 0, "/wiki/", 0, 6) && path.length() > 6) {
                return MarkerCodec.cleanText(path.substring(6).replace('_', ' '), MarkerCodec.MAX_NAME);
            }
            String query = uri.getQuery(); // already percent-decoded
            if (query != null) {
                for (String pair : query.split("&")) {
                    if (pair.regionMatches(true, 0, "title=", 0, 6) && pair.length() > 6) {
                        return MarkerCodec.cleanText(pair.substring(6).replace('_', ' '), MarkerCodec.MAX_NAME);
                    }
                }
            }
        } catch (URISyntaxException e) {
            // not an address we can read a title from: the caller falls back
        }
        return "";
    }

    private static String hostOf(String url) {
        try {
            String h = new URI(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (URISyntaxException | NullPointerException e) {
            return "";
        }
    }

    /** {@code base}, or "base (2)", "base (3)" ... the first one no existing name equals (ignoring case). */
    public static String unique(String base, Collection<String> existing) {
        String name = base;
        for (int n = 2; contains(existing, name); n++) {
            String suffix = " (" + n + ")";
            String stem = base.length() + suffix.length() > MarkerCodec.MAX_NAME ? base.substring(0, MarkerCodec.MAX_NAME - suffix.length()).stripTrailing() : base;
            name = stem + suffix;
        }
        return name;
    }

    private static boolean contains(Collection<String> names, String name) {
        for (String n : names) if (n.equalsIgnoreCase(name)) return true;
        return false;
    }
}
