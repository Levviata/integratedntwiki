package com.levviata.integratedntwiki.browser;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.config.WikiConfig;
import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Hands a link the integrated browser refused to the user's own browser. This opens the URL in a separate
 * program; it never loads anything in the integrated browser, so it cannot bypass the wiki-only restriction.
 * Only public http(s) URLs pass {@link WikiUrls#isExternalOpenAllowed}, and processes are started with an
 * argument array (never through a shell). A valid {@code mailto:} link ({@link WikiUrls#normalizeMailto}) goes to the user's
 * mail program through the OS (never to the configured web browser). A launch that fails is logged and reported through
 * {@link #takeFailure} so the window can tell the user.
 */
public final class ExternalBrowser {
    private static final long COOLDOWN_MILLIS = 1000;
    private static long lastOpen;
    private static volatile boolean failed;
    private static volatile boolean failedMail;

    private ExternalBrowser() {}

    /** @return true if the URL was accepted for opening (the launch itself happens in the background) */
    public static synchronized boolean open(String url) {
        long now = System.currentTimeMillis();
        if (now - lastOpen < COOLDOWN_MILLIS || !WikiUrls.isExternalOpenAllowed(url)) {
            WikiLog.info("External link not opened: {}", url);
            return false;
        }
        lastOpen = now;
        boolean mail = WikiUrls.isMailto(url);
        URI uri = URI.create(mail ? WikiUrls.normalizeMailto(url).orElseThrow() : url);
        Thread launcher = new Thread(() -> { if (mail) launchMail(uri); else launch(uri); }, "NTWiki-ExternalBrowser");
        launcher.setDaemon(true);
        launcher.start();
        return true;
    }

    /** The message to show for the last failed launch, or null: "mail" for the mail program, "browser" for the web browser. One-shot. */
    public static String takeFailure() {
        if (!failed) return null;
        failed = false;
        return failedMail ? "mail" : "browser";
    }

    private static void launchMail(URI uri) {
        String target = uri.toASCIIString();
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MAIL)) {
                Desktop.getDesktop().mail(uri);
            } else {
                new ProcessBuilder(osFallbackCommand(target)).start();
            }
            WikiLog.info("Opened a mail link in the user's mail program ({} characters)", target.length());
        } catch (IOException | RuntimeException e) {
            failedMail = true;
            failed = true;
            WikiLog.error("Could not open a mail link (no mail program registered?): {}", e.toString());
        }
    }

    private static void launch(URI uri) {
        String target = uri.toASCIIString();
        try {
            File configured = new File(WikiConfig.EXTERNAL_BROWSER_PATH.get().trim());
            if (!configured.getPath().isEmpty() && configured.isFile()) {
                new ProcessBuilder(configured.getPath(), target).start();
            } else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(uri);
            } else {
                new ProcessBuilder(osFallbackCommand(target)).start();
            }
            WikiLog.info("Opened external link in the user's browser: {}", target);
        } catch (IOException | RuntimeException e) {
            failedMail = false;
            failed = true;
            WikiLog.error("Could not open external link {}", target, e);
        }
    }

    private static List<String> osFallbackCommand(String url) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) return List.of("rundll32", "url.dll,FileProtocolHandler", url);
        if (os.contains("mac")) return List.of("open", url);
        return List.of("xdg-open", url);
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
