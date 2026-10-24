package com.levviata.integratedntwiki.browser;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.browser.ExternalLaunch.DesktopSupport;
import com.levviata.integratedntwiki.browser.ExternalLaunch.Kind;
import com.levviata.integratedntwiki.browser.ExternalLaunch.Plan;
import com.levviata.integratedntwiki.config.WikiConfig;
import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Hands a link the integrated browser refused to the user's own programs. This opens the URL in a separate
 * program; it never loads anything in the integrated browser, so it cannot bypass the wiki-only restriction.
 * Only links that pass {@link WikiUrls#isExternalOpenAllowed} are handed over (public http(s) URLs, validated {@code mailto:} and
 * {@code xmpp:} links), and processes are started with an argument array (never through a shell).
 * <p>
 * Where each link goes is decided by {@link ExternalLaunch}: web links and mail links both honour the {@code externalBrowserPath}
 * setting (a mail link is handed to that browser, which opens its own mail handler); an {@code xmpp:} link goes to the system's
 * protocol handler. A launch that fails is logged and reported through {@link #takeFailure} so the window can tell the user.
 */
public final class ExternalBrowser {
    private static final long COOLDOWN_MILLIS = 1000;
    private static long lastOpen;
    private static final AtomicReference<String> failure = new AtomicReference<>();
    private static volatile String warnedPath = "";

    private ExternalBrowser() {}

    /** @return true if the URL was accepted for opening (the launch itself happens in the background) */
    public static synchronized boolean open(String url) {
        long now = System.currentTimeMillis();
        if (now - lastOpen < COOLDOWN_MILLIS || !WikiUrls.isExternalOpenAllowed(url)) {
            // a mail or XMPP address is personal: never written to the log
            WikiLog.info("External link not opened: {}", WikiUrls.isExternalProtocol(url) ? "(" + url.length() + " characters)" : url);
            return false;
        }
        lastOpen = now;
        Kind kind = ExternalLaunch.kindOf(url);
        String target = switch (kind) {
            case MAIL -> WikiUrls.normalizeMailto(url).orElseThrow();
            case XMPP -> WikiUrls.normalizeXmpp(url).orElseThrow();
            case WEB -> url;
        };
        URI uri = URI.create(target);
        String configured = configuredPath(); // read here: the config belongs to the thread that called us, not to the launcher
        Thread launcher = new Thread(() -> launch(kind, target, uri, configured), "NTWiki-ExternalBrowser");
        launcher.setDaemon(true);
        launcher.start();
        return true;
    }

    /**
     * The message to show for the last failed launch, or null: "mail" (the mail link), "xmpp" (the XMPP link) or "browser"
     * (a web link). The window shows {@code integratedntwiki.external.<result>Failed}. One-shot.
     */
    public static String takeFailure() {
        return failure.getAndSet(null);
    }

    /** The {@code externalBrowserPath} setting, or "" when it cannot be read (the system default is used then). */
    private static String configuredPath() {
        try {
            return WikiConfig.EXTERNAL_BROWSER_PATH.get();
        } catch (RuntimeException e) {
            WikiLog.warn("The externalBrowserPath setting could not be read ({}); using the system default for external links", e.toString());
            return "";
        }
    }

    private static void launch(Kind kind, String target, URI uri, String configured) {
        Optional<String> browser = ExternalLaunch.configuredBrowser(configured, path -> new File(path).isFile());
        if (browser.isEmpty() && configured != null && !configured.isBlank() && !configured.equals(warnedPath) && kind != Kind.XMPP) {
            warnedPath = configured;
            WikiLog.warn("externalBrowserPath does not name an existing file ({}); using the system default for external links", configured);
        }
        Plan plan = ExternalLaunch.plan(kind, target, browser, desktopSupport(), System.getProperty("os.name", ""));
        try {
            switch (plan.route()) {
                case CONFIGURED_BROWSER, OS_COMMAND -> new ProcessBuilder(plan.command()).start();
                case DESKTOP_MAIL -> Desktop.getDesktop().mail(uri);
                case DESKTOP_BROWSE -> Desktop.getDesktop().browse(uri);
            }
            WikiLog.info("Opened a {} link ({}, {} characters)", kind, plan.route(), target.length());
        } catch (IOException | RuntimeException e) {
            failure.set(switch (kind) { case MAIL -> "mail"; case XMPP -> "xmpp"; case WEB -> "browser"; });
            WikiLog.error("Could not open a {} link ({}); is a program registered for it? {}", kind, plan.route(), e.toString());
        }
    }

    private static DesktopSupport desktopSupport() {
        try {
            if (!Desktop.isDesktopSupported()) return DesktopSupport.NONE;
            Desktop desktop = Desktop.getDesktop();
            return new DesktopSupport(desktop.isSupported(Desktop.Action.BROWSE), desktop.isSupported(Desktop.Action.MAIL));
        } catch (RuntimeException | LinkageError e) { // headless, or no AWT in this runtime: the OS command is used instead
            return DesktopSupport.NONE;
        }
    }

    /** Default for the config: Microsoft Edge where it is installed in its standard location (Windows), else system default. */
    public static String defaultBrowserPath() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return "";
        for (String base : new String[]{"ProgramFiles(x86)", "ProgramFiles"}) {
            String dir = System.getenv(base);
            if (dir == null) continue;
            File edge = new File(dir, "Microsoft\\Edge\\Application\\msedge.exe");
            if (edge.isFile()) return edge.getPath();
        }
        return "";
    }
}
