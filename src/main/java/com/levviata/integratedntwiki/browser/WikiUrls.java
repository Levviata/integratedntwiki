package com.levviata.integratedntwiki.browser;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The navigation security boundary, as pure functions over URL strings (no Minecraft or CEF types).
 * <p>
 * Top-level navigation is strictly {@code https://nucleartech.wiki[:443]/...}. Subresources may additionally
 * come from the explicit allow-list below, which was derived from what the real wiki pages reference.
 * URLs are parsed with {@link URI} and compared by scheme/host/port; nothing here uses substring matching.
 * Anything that does not parse cleanly is rejected (fail closed), including every URL containing characters
 * that Chromium and Java could disagree on (backslashes, whitespace, control or non-ASCII characters).
 */
public final class WikiUrls {
    public enum Kind { MAIN_FRAME, SUB_FRAME, IMAGE, OTHER }

    public static final String WIKI_HOST = "nucleartech.wiki";
    public static final String HOME_URL = "https://" + WIKI_HOST + "/";

    /**
     * Extra origins and what they may supply (images only). Evidence: the Main Page embeds the Liberapay donate
     * button, and a u-group13.org 88x31 button (seen blocked in latest.log during Phase 2 testing).
     */
    private static final Set<String> IMAGE_ONLY_HOSTS = Set.of("liberapay.com", "u-group13.org");
    private static final Set<String> RESERVED_TLDS =
            Set.of("local", "localhost", "internal", "lan", "intranet", "corp", "home", "localdomain", "arpa");
    private static final Pattern LABEL = Pattern.compile("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?");
    private static final Pattern TLD = Pattern.compile("[a-z]{2,63}|xn--[a-z0-9-]{1,59}");
    private static final int MAX_LENGTH = 8192;

    private WikiUrls() {}

    /** Whether the integrated browser may load {@code url} as the given kind of resource. */
    public static boolean isAllowed(String url, Kind kind) {
        if (url == null) return false;
        boolean frame = kind == Kind.MAIN_FRAME || kind == Kind.SUB_FRAME;
        // data: URLs carry their content inline (CSS/SVG backgrounds); they never reach the network.
        if (!frame && url.regionMatches(true, 0, "data:", 0, 5)) return true;
        if (!wellFormed(url)) return false;
        if (kind == Kind.SUB_FRAME && url.equalsIgnoreCase("about:blank")) return true;
        if (!frame && url.regionMatches(true, 0, "blob:", 0, 5)) return isWikiPage(url.substring(5));
        return switch (kind) {
            case MAIN_FRAME, SUB_FRAME, OTHER -> isWikiPage(url);
            case IMAGE -> isWikiPage(url) || httpsHost(url).filter(IMAGE_ONLY_HOSTS::contains).isPresent();
        };
    }

    /** Top-level navigation rule: {@code https}, host exactly {@value #WIKI_HOST}, default port, no credentials. */
    public static boolean isTopLevelAllowed(String url) {
        return isAllowed(url, Kind.MAIN_FRAME);
    }

    /**
     * Whether a blocked link may be handed to the user's own browser: plain http(s) to a public domain name.
     * IP literals (any notation), single-label hosts and local/reserved suffixes are refused.
     */
    public static boolean isExternalOpenAllowed(String url) {
        if (!wellFormed(url)) return false;
        if (url.regionMatches(true, 0, "mailto:", 0, 7)) {
            try {
                URI mail = new URI(url);
                String target = mail.getSchemeSpecificPart();
                return target != null && !target.isBlank();
            } catch (URISyntaxException e) {
                return false;
            }
        }
        Optional<URI> uri = parse(url);
        if (uri.isEmpty()) return false;
        String scheme = uri.get().getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) return false;
        if (uri.get().getRawUserInfo() != null) return false;
        String host = uri.get().getHost();
        return host != null && isPublicDomain(host.toLowerCase(Locale.ROOT));
    }

    private static boolean isWikiPage(String url) {
        return httpsHost(url).filter(WIKI_HOST::equals).isPresent();
    }

    /** The lower-cased host of a strict https URL (default port, no credentials), if it is one. */
    private static Optional<String> httpsHost(String url) {
        return parse(url)
                .filter(u -> "https".equalsIgnoreCase(u.getScheme()))
                .filter(u -> u.getRawUserInfo() == null)
                .filter(u -> u.getPort() == -1 || u.getPort() == 443)
                .map(URI::getHost)
                .map(h -> h.toLowerCase(Locale.ROOT));
    }

    private static Optional<URI> parse(String url) {
        try {
            URI uri = new URI(url);
            return uri.isOpaque() || uri.getHost() == null ? Optional.empty() : Optional.of(uri);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    private static boolean wellFormed(String url) {
        if (url == null || url.isEmpty() || url.length() > MAX_LENGTH) return false;
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c <= 0x20 || c >= 0x7F || c == '\\') return false;
        }
        return true;
    }

    private static boolean isPublicDomain(String host) {
        if (host.length() > 253) return false;
        String[] labels = host.split("\\.", -1);
        if (labels.length < 2) return false;
        for (String label : labels) if (!LABEL.matcher(label).matches()) return false;
        String tld = labels[labels.length - 1];
        return TLD.matcher(tld).matches() && !RESERVED_TLDS.contains(tld);
    }
}
