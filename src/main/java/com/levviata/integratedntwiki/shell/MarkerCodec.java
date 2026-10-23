package com.levviata.integratedntwiki.shell;

import com.levviata.integratedntwiki.browser.WikiUrls;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Turns a {@link Marker} into one line of text and back; also parses the {@code key=value&key=value} answers the page
 * gives (see {@link MarkerScripts}). Pure.
 * <p>
 * The line is query-string shaped: {@code v=1&i=<id>&n=<name>&u=<url>&c=<time>&a=<anchor>&h=<heading>&t=<text>&so=..&bo=..&r=..&y=..},
 * every value percent-encoded as UTF-8, so a line is plain ASCII with no quotes, backslashes or line breaks and is safe
 * inside a TOML string. Decoding is deliberately forgiving: unknown keys are ignored (a later version may add some),
 * optional keys that are missing or unreadable take defaults, numbers are clamped and text is cleaned. A line with no
 * readable version-1 marker, or whose address the browser may not open, is rejected ({@link #decode} returns empty) and
 * the caller skips it; one bad line never affects the others.
 */
public final class MarkerCodec {
    public static final int VERSION = 1;
    public static final int MAX_NAME = 80, MAX_ANCHOR = 200, MAX_HEADING = 100, MAX_TEXT = 120, MAX_URL = 4096, MAX_LINE = 12_000;
    private static final int MAX_OFFSET = 10_000_000;

    private MarkerCodec() {}

    // ---- one marker <-> one line

    public static String encode(Marker m) {
        StringBuilder sb = new StringBuilder(256);
        put(sb, "v", Integer.toString(VERSION));
        put(sb, "i", m.id());
        put(sb, "n", m.name());
        put(sb, "u", m.url());
        put(sb, "c", Long.toString(m.created()));
        encodePosition(sb, m.position());
        return sb.toString();
    }

    /** The position alone, in the same format (the page receives it when a marker is restored). */
    public static String encodePosition(Marker.Position p) {
        StringBuilder sb = new StringBuilder(160);
        encodePosition(sb, p);
        return sb.toString();
    }

    private static void encodePosition(StringBuilder sb, Marker.Position p) {
        put(sb, "a", p.anchor());
        put(sb, "h", p.heading());
        put(sb, "t", p.text());
        put(sb, "so", Integer.toString(p.sectionOffset()));
        put(sb, "bo", Integer.toString(p.blockOffset()));
        put(sb, "r", Double.toString(p.ratio()));
        put(sb, "y", Integer.toString(p.scrollY()));
    }

    private static void put(StringBuilder sb, String key, String value) {
        if (sb.length() > 0) sb.append('&');
        sb.append(key).append('=').append(URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8));
    }

    /** @param idIfMissing used when the line carries no readable id (the store makes ids unique afterwards) */
    public static Optional<Marker> decode(String line, String idIfMissing) {
        if (line == null || line.isBlank() || line.length() > MAX_LINE) return Optional.empty();
        Map<String, String> f = parseFields(line);
        if (!Integer.toString(VERSION).equals(f.get("v"))) return Optional.empty();
        String url = canonicalUrl(f.get("u"));
        if (url == null) return Optional.empty();
        Marker.Position pos = position(f);
        String id = cleanId(f.get("i"));
        if (id.isEmpty()) id = idIfMissing;
        String name = cleanText(f.get("n"), MAX_NAME);
        if (name.isEmpty()) name = MarkerNames.defaultName(url, pos.heading(), "");
        long created = parseLong(f.get("c"), 0, 0, Long.MAX_VALUE);
        return Optional.of(new Marker(id, name, url, created, pos));
    }

    /** The position keys of a field map (a stored line or the page's capture answer), cleaned and clamped. Never null. */
    public static Marker.Position position(Map<String, String> f) {
        return new Marker.Position(
                cleanText(f.get("a"), MAX_ANCHOR),
                cleanText(f.get("h"), MAX_HEADING),
                cleanText(f.get("t"), MAX_TEXT),
                (int) parseLong(f.get("so"), 0, -MAX_OFFSET, MAX_OFFSET),
                (int) parseLong(f.get("bo"), 0, -MAX_OFFSET, MAX_OFFSET),
                parseRatio(f.get("r")),
                (int) parseLong(f.get("y"), 0, 0, MAX_OFFSET));
    }

    // ---- key=value&key=value

    /**
     * Splits {@code key=value&key=value}, percent-decoding each value as UTF-8. A value with a broken escape is left
     * out (so the key reads as missing); a repeated key keeps its first value. Never null.
     */
    public static Map<String, String> parseFields(String text) {
        Map<String, String> out = new LinkedHashMap<>();
        if (text == null) return out;
        for (String part : text.split("&", -1)) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String key = part.substring(0, eq);
            if (out.containsKey(key)) continue;
            try {
                out.put(key, URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                // a broken escape: this one value is unreadable, the rest of the line still is
            }
        }
        return out;
    }

    // ---- cleaning

    /**
     * The page address a marker may point to: the address without its {@code #fragment}, or null when it is empty, too
     * long or not one the browser may open as a top-level page ({@link WikiUrls}). This is what keeps a hand-edited
     * or corrupted entry from ever making the browser load anything else.
     */
    public static String canonicalUrl(String url) {
        if (url == null) return null;
        String u = url.strip();
        int hash = u.indexOf('#');
        if (hash >= 0) u = u.substring(0, hash);
        if (u.isEmpty() || u.length() > MAX_URL || !WikiUrls.isTopLevelAllowed(u)) return null;
        return u;
    }

    /** Control characters become spaces, the result is trimmed and cut to {@code max} characters (never inside a surrogate pair). */
    public static String cleanText(String s, int max) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(Math.min(s.length(), max + 2));
        boolean space = true; // also trims the start
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean blank = Character.isISOControl(c) || Character.isWhitespace(c) || c == '\u00a0';
            if (blank) {
                if (!space) sb.append(' ');
                space = true;
            } else {
                sb.append(c);
                space = false;
            }
        }
        String out = sb.toString().stripTrailing();
        if (out.length() > max) {
            int end = max;
            if (Character.isHighSurrogate(out.charAt(end - 1))) end--;
            out = out.substring(0, end).stripTrailing();
        }
        return out;
    }

    private static String cleanId(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < 32; i++) {
            char c = s.charAt(i);
            if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) sb.append(c);
        }
        return sb.toString();
    }

    private static long parseLong(String s, long def, long min, long max) {
        if (s == null) return def;
        try {
            long v = Long.parseLong(s.strip());
            return Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            try { // a page may report a fractional pixel
                double d = Double.parseDouble(s.strip());
                if (Double.isNaN(d) || Double.isInfinite(d)) return def;
                return Math.max(min, Math.min(max, Math.round(d)));
            } catch (NumberFormatException e2) {
                return def;
            }
        }
    }

    private static double parseRatio(String s) {
        if (s == null) return 0;
        try {
            double d = Double.parseDouble(s.strip());
            if (Double.isNaN(d) || Double.isInfinite(d)) return 0;
            return Math.max(0, Math.min(1, d));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
