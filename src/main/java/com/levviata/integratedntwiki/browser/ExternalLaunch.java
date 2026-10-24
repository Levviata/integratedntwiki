package com.levviata.integratedntwiki.browser;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Decides which program receives a link that left the integrated browser, and with what command. Pure (no AWT, no Minecraft, no
 * file system of its own: the caller says what exists), so every route can be tested.
 * <p>
 * Routing, by what the link is:
 * <ul>
 *   <li><b>web (http/https):</b> the configured external browser ({@code externalBrowserPath}) when it names an existing file,
 *       otherwise the system default browser;</li>
 *   <li><b>{@code mailto:}:</b> the <i>same</i> configured browser, with the mail link as its argument, so the browser the user chose is
 *       the one that opens (it then uses its own mail-link handler, e.g. a web mail service registered in it, or hands the link to the
 *       system's mail program). Without a usable configured browser it goes to the system's mail handler, as before;</li>
 *   <li><b>{@code xmpp:}:</b> the system's protocol handler (the user's XMPP client). It is never given to a web browser: a browser
 *       has no XMPP handler of its own and would only show an error.</li>
 * </ul>
 * A configured path that is empty, unreadable, not a file or contains control characters is treated as "not set" (the caller logs it
 * once); it never stops a link from opening.
 */
public final class ExternalLaunch {
    public enum Kind { WEB, MAIL, XMPP }

    /** How the link is started. */
    public enum Route {
        /** {@code <configured browser> <url>} as a process. */
        CONFIGURED_BROWSER,
        /** {@code java.awt.Desktop#mail}. */
        DESKTOP_MAIL,
        /** {@code java.awt.Desktop#browse} (for xmpp: the OS looks up the registered protocol handler). */
        DESKTOP_BROWSE,
        /** The OS's own "open this" command, as a process (no shell). */
        OS_COMMAND
    }

    /** @param command the process to start for {@link Route#CONFIGURED_BROWSER} and {@link Route#OS_COMMAND}; empty otherwise */
    public record Plan(Route route, List<String> command) {}

    /** What {@code java.awt.Desktop} can do on this machine. */
    public record DesktopSupport(boolean browse, boolean mail) {
        public static final DesktopSupport NONE = new DesktopSupport(false, false);
    }

    private ExternalLaunch() {}

    /** The kind of an external link: {@code mailto:}, {@code xmpp:} or (anything else) a web address. */
    public static Kind kindOf(String url) {
        if (WikiUrls.isMailto(url)) return Kind.MAIL;
        if (WikiUrls.isXmpp(url)) return Kind.XMPP;
        return Kind.WEB;
    }

    /**
     * The configured browser program, or empty when the setting is empty or does not name a usable file. Surrounding quotes (a path
     * pasted from the file manager) are removed; the file must exist and the text must have no control characters.
     */
    public static Optional<String> configuredBrowser(String configured, Predicate<String> isFile) {
        if (configured == null) return Optional.empty();
        String path = configured.strip();
        if (path.length() >= 2 && path.charAt(0) == '"' && path.charAt(path.length() - 1) == '"') path = path.substring(1, path.length() - 1).strip();
        if (path.isEmpty()) return Optional.empty();
        for (int i = 0; i < path.length(); i++) if (path.charAt(i) < 0x20 || path.charAt(i) == 0x7F) return Optional.empty();
        return isFile.test(path) ? Optional.of(path) : Optional.empty();
    }

    /**
     * @param target  the link to hand over, already validated and normalised ({@code WikiUrls.normalizeMailto / normalizeXmpp}, or an http(s) address)
     * @param browser the result of {@link #configuredBrowser}
     */
    public static Plan plan(Kind kind, String target, Optional<String> browser, DesktopSupport desktop, String osName) {
        switch (kind) {
            case WEB -> {
                if (browser.isPresent()) return new Plan(Route.CONFIGURED_BROWSER, List.of(browser.get(), target));
                if (desktop.browse()) return new Plan(Route.DESKTOP_BROWSE, List.of());
            }
            case MAIL -> {
                if (browser.isPresent()) return new Plan(Route.CONFIGURED_BROWSER, List.of(browser.get(), target));
                if (desktop.mail()) return new Plan(Route.DESKTOP_MAIL, List.of());
            }
            case XMPP -> {
                if (desktop.browse()) return new Plan(Route.DESKTOP_BROWSE, List.of());
            }
        }
        return new Plan(Route.OS_COMMAND, osCommand(target, osName));
    }

    /** The OS's "open this address" command, as an argument list (never through a shell). */
    public static List<String> osCommand(String url, String osName) {
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        if (os.contains("win")) return List.of("rundll32", "url.dll,FileProtocolHandler", url);
        if (os.contains("mac")) return List.of("open", url);
        return List.of("xdg-open", url);
    }
}
