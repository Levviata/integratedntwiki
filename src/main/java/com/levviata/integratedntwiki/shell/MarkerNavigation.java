package com.levviata.integratedntwiki.shell;

/**
 * The rules for "go to a marker, and once its page has loaded, scroll to the saved place" (Phase 8.5), kept free of CEF
 * and Minecraft so they can be tested. {@code BrowserSession} owns the tab and Chromium's callbacks and only carries out
 * what these methods decide.
 * <p>
 * The difficulty is that Chromium reports loads for the page that was showing before as well: asking a tab that is still
 * loading to go to a marker cancels that load, and its "cancelled" and "finished" callbacks can arrive after the request
 * was made. So a request starts <i>unarmed</i> and only becomes armed when a main-frame load starts after it; anything
 * that arrives before that belongs to the previous page and is ignored.
 */
public final class MarkerNavigation {
    private MarkerNavigation() {}

    /** A request that has not started loading within this long is dropped (it was superseded, or failed before it began). */
    public static final long EXPIRY_MILLIS = 20_000;

    /**
     * @param since when the request was made
     * @param armed true once the load it asked for has started
     */
    public record Pending(Marker marker, long since, boolean armed) {}

    /** What to do when a main-frame load fails. */
    public enum Failure { KEEP, DROP_SILENTLY, DROP_AND_REPORT }

    /** What to do when a main-frame load finishes. */
    public enum Finish { IGNORE, DROP_EXPIRED, REPORT_PAGE_FAILED, REPORT_HTTP_ERROR, RESTORE }

    /** A main-frame load started: the request is now watching that load (null: the request had expired). */
    public static Pending loadStarted(Pending p, long now) {
        if (p == null || p.armed()) return p;
        if (now - p.since() > EXPIRY_MILLIS) return null;
        return new Pending(p.marker(), p.since(), true);
    }

    /**
     * A main-frame load failed.
     *
     * @param aborted     the failure is Chromium's "cancelled" (a newer navigation replaced the load)
     * @param isMarkerUrl the failing address is the marker's page
     */
    public static Failure loadFailed(Pending p, boolean aborted, boolean isMarkerUrl) {
        if (p == null) return Failure.KEEP;
        // our own request cancels the page that was loading, and that cancel can arrive after the request was made:
        // only a cancel of the load that was already being watched means the marker's navigation was superseded
        if (aborted) return p.armed() ? Failure.DROP_SILENTLY : Failure.KEEP;
        return isMarkerUrl ? Failure.DROP_AND_REPORT : Failure.KEEP;
    }

    /** A main-frame load finished (successfully or not: Chromium reports both). */
    public static Finish loadFinished(Pending p, long now, boolean tabHasError, int httpStatus) {
        if (p == null) return Finish.IGNORE;
        if (!p.armed()) { // an earlier page finishing; the marker's own load has not started yet
            return now - p.since() > EXPIRY_MILLIS ? Finish.DROP_EXPIRED : Finish.IGNORE;
        }
        if (tabHasError) return Finish.REPORT_PAGE_FAILED;
        if (httpStatus >= 400) return Finish.REPORT_HTTP_ERROR; // e.g. the wiki page was deleted (404): there is no position to go to
        return Finish.RESTORE;
    }
}
