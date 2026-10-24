package com.levviata.integratedntwiki.shell.desktop;

import java.util.Optional;
import java.util.function.Predicate;

/**
 * What the desktop window remembers between runs: where it was (desktop pixels) and the page it showed. Stored as one config
 * string {@code "x,y,w,h|url"}. Pure. Cookies, logins and tab lists are NOT part of it (those belong to Chromium's profile and
 * the in-memory session); a reopened window starts one tab on the remembered page, at the remembered place.
 */
public record DesktopSessionState(Box bounds, String url) {
    public static final int MIN_SIDE = 100, MAX_SIDE = 32768;

    /** The state to store, or empty when there is nothing worth keeping (no bounds yet). A missing or unusable url is kept as "". */
    public static Optional<DesktopSessionState> of(Box bounds, String url) {
        if (bounds == null || !sane(bounds)) return Optional.empty();
        return Optional.of(new DesktopSessionState(bounds, url == null ? "" : url));
    }

    public String encode() {
        return bounds.x() + "," + bounds.y() + "," + bounds.w() + "," + bounds.h() + "|" + url;
    }

    /**
     * @param allowedUrl the address policy (the browser's top-level check): a stored page that fails it is dropped, so a hand-edited
     *                   config cannot open anything the address bar would refuse
     * @return the stored state, or empty for "", a malformed string, or bounds that make no window
     */
    public static Optional<DesktopSessionState> decode(String text, Predicate<String> allowedUrl) {
        if (text == null || text.isBlank()) return Optional.empty();
        int bar = text.indexOf('|');
        String box = bar < 0 ? text : text.substring(0, bar);
        String url = bar < 0 ? "" : text.substring(bar + 1).trim();
        String[] parts = box.trim().split(",");
        if (parts.length != 4) return Optional.empty();
        try {
            Box b = new Box(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()));
            if (!sane(b)) return Optional.empty();
            return Optional.of(new DesktopSessionState(b, !url.isEmpty() && allowedUrl.test(url) ? url : ""));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean sane(Box b) {
        return b.w() >= MIN_SIDE && b.h() >= MIN_SIDE && b.w() <= MAX_SIDE && b.h() <= MAX_SIDE
                && Math.abs((long) b.x()) <= 1_000_000 && Math.abs((long) b.y()) <= 1_000_000;
    }
}
