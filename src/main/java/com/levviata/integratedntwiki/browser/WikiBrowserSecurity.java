package com.levviata.integratedntwiki.browser;

import com.levviata.integratedntwiki.WikiLog;
import com.levviata.integratedntwiki.browser.WikiUrls.Kind;
import org.cef.CefClient;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefLifeSpanHandlerAdapter;
import org.cef.handler.CefRequestHandlerAdapter;
import org.cef.handler.CefResourceRequestHandler;
import org.cef.handler.CefResourceRequestHandlerAdapter;
import org.cef.misc.BoolRef;
import org.cef.misc.StringRef;
import org.cef.network.CefRequest;
import org.cef.network.CefResponse;

/**
 * Enforces {@link WikiUrls} inside Chromium. Three independent layers all consult the same policy:
 * <ul>
 *   <li>navigations (including redirects and iframes): {@code onBeforeBrowse};</li>
 *   <li>every network request, by resource type, plus subresource redirects: the resource request handler;</li>
 *   <li>"open in a new tab" requests (middle-click, Ctrl/Shift-click on a link): {@code onOpenURLFromTab};</li>
 *   <li>popups / target=_blank: the life-span handler, which never creates a window. NOTE: the locked java-cef
 *       native cancels every popup of an off-screen browser itself, before Java is called, so this handler is
 *       only a safety net; it cannot see {@code target=_blank} links or {@code window.open}.</li>
 * </ul>
 * A blocked link the user actually clicked may be handed to their own browser; scripts and redirects never do that.
 */
public final class WikiBrowserSecurity {
    private WikiBrowserSecurity() {}

    /** Receives "open this wiki link in a new tab" requests; returns false if it cannot (the link then loads in place). */
    public interface NewTabHandler {
        boolean open(CefBrowser source, String url);
    }

    private static volatile NewTabHandler newTabHandler;

    public static void setNewTabHandler(NewTabHandler handler) {
        newTabHandler = handler;
    }

    /** Must be called before any browser is created. */
    public static void install(CefClient client) {
        client.addRequestHandler(new Navigation());
        client.addLifeSpanHandler(new Popups());
    }

    private static Kind kindOf(CefRequest request) {
        return switch (request.getResourceType()) {
            case RT_MAIN_FRAME -> Kind.MAIN_FRAME;
            case RT_SUB_FRAME -> Kind.SUB_FRAME;
            case RT_IMAGE, RT_FAVICON -> Kind.IMAGE;
            default -> Kind.OTHER;
        };
    }

    private static void blocked(String what, String url) {
        WikiLog.info("Blocked {}: {}", what, url);
    }

    private static final class Navigation extends CefRequestHandlerAdapter {
        private final CefResourceRequestHandler resources = new Resources();

        @Override
        public boolean onBeforeBrowse(CefBrowser browser, CefFrame frame, CefRequest request, boolean userGesture, boolean isRedirect) {
            String url = request.getURL();
            Kind kind = frame.isMain() ? Kind.MAIN_FRAME : Kind.SUB_FRAME;
            if (WikiUrls.isAllowed(url, kind)) return false;
            blocked("navigation", url);
            if (frame.isMain() && userGesture && !isRedirect) ExternalBrowser.open(url);
            return true; // cancel
        }

        /**
         * Chromium reports a link the user wants in a new tab (middle-click, Ctrl+click, Shift+click) here, not
         * through the popup handler. An allowed link opens in a new tab through {@link NewTabHandler} (or loads in
         * this browser when there is no tab strip or it is full); anything else goes to the user's own browser, as a plain click would.
         */
        @Override
        public boolean onOpenURLFromTab(CefBrowser browser, CefFrame frame, String targetUrl, boolean userGesture) {
            WikiLog.debug("Chromium asked to open a link in a new tab: {} (userGesture={})", targetUrl, userGesture);
            if (WikiUrls.isTopLevelAllowed(targetUrl)) {
                NewTabHandler handler = newTabHandler;
                if (handler == null || !handler.open(browser, targetUrl)) browser.loadURL(targetUrl);
            } else {
                blocked("new-tab link", targetUrl);
                if (userGesture) ExternalBrowser.open(targetUrl);
            }
            return true; // we handled it; Chromium must not also navigate
        }

        @Override
        public CefResourceRequestHandler getResourceRequestHandler(CefBrowser browser, CefFrame frame, CefRequest request,
                boolean isNavigation, boolean isDownload, String requestInitiator, BoolRef disableDefaultHandling) {
            return resources;
        }
    }

    private static final class Resources extends CefResourceRequestHandlerAdapter {
        @Override
        public boolean onBeforeResourceLoad(CefBrowser browser, CefFrame frame, CefRequest request) {
            if (WikiUrls.isAllowed(request.getURL(), kindOf(request))) return false;
            blocked("resource " + request.getResourceType(), request.getURL());
            return true; // cancel
        }

        /** Reports a page resource (an image, a script) that failed to load or answered an error, so a broken image can be told apart from a blocked one. */
        @Override
        public void onResourceLoadComplete(CefBrowser browser, CefFrame frame, CefRequest request, CefResponse response,
                org.cef.network.CefURLRequest.Status status, long receivedContentLength) {
            try {
                int http = response == null ? 0 : response.getStatus();
                if (status == org.cef.network.CefURLRequest.Status.UR_FAILED || http >= 400)
                    WikiLog.info("Resource failed: {} {} (status {}, http {}, error {})", request.getResourceType(), request.getURL(), status, http, response == null ? null : response.getError());
            } catch (RuntimeException e) {
                // diagnostics only
            }
        }

        @Override
        public void onResourceRedirect(CefBrowser browser, CefFrame frame, CefRequest request, CefResponse response, StringRef newUrl) {
            if (WikiUrls.isAllowed(newUrl.get(), kindOf(request))) return;
            blocked("redirect", newUrl.get());
            newUrl.set("about:blank"); // not allowed for this resource type, so the load fails
        }

        @Override
        public void onProtocolExecution(CefBrowser browser, CefFrame frame, CefRequest request, BoolRef allowOsExecution) {
            // Chromium never starts an OS handler itself. A mail or XMPP link the user clicked normally arrives in onBeforeBrowse (above) and
            // is handed over there; this is the fallback for a click that reaches here instead (link / explicit transitions only, never scripts).
            String url = request.getURL();
            CefRequest.TransitionType t = request.getTransitionType();
            boolean userAction = t == null || t.getSource() == CefRequest.TransitionType.TT_LINK.getSource()
                    || t.getSource() == CefRequest.TransitionType.TT_EXPLICIT.getSource();
            if (WikiUrls.isExternalProtocol(url) && userAction && ExternalBrowser.open(url)) return;
            blocked("external protocol", url);
            allowOsExecution.set(false);
        }
    }

    private static final class Popups extends CefLifeSpanHandlerAdapter {
        @Override
        public boolean onBeforePopup(CefBrowser browser, CefFrame frame, String targetUrl, String targetFrameName) {
            WikiLog.debug("Chromium popup request reached Java: {}", targetUrl);
            if (WikiUrls.isTopLevelAllowed(targetUrl)) {
                browser.loadURL(targetUrl); // Phase 8 will open this in a new tab instead
            } else {
                blocked("popup", targetUrl);
                ExternalBrowser.open(targetUrl);
            }
            return true; // never create a native popup window
        }
    }
}
