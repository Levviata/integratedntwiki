package com.levviata.integratedntwiki.browser;

import com.levviata.integratedntwiki.IntegratedNTWiki;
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
 *   <li>popups / target=_blank: the life-span handler, which never creates a window.</li>
 * </ul>
 * A blocked link the user actually clicked may be handed to their own browser; scripts and redirects never do that.
 */
public final class WikiBrowserSecurity {
    private WikiBrowserSecurity() {}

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
        IntegratedNTWiki.LOGGER.info("Blocked {}: {}", what, url);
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

        @Override
        public void onResourceRedirect(CefBrowser browser, CefFrame frame, CefRequest request, CefResponse response, StringRef newUrl) {
            if (WikiUrls.isAllowed(newUrl.get(), kindOf(request))) return;
            blocked("redirect", newUrl.get());
            newUrl.set("about:blank"); // not allowed for this resource type, so the load fails
        }

        @Override
        public void onProtocolExecution(CefBrowser browser, CefFrame frame, CefRequest request, BoolRef allowOsExecution) {
            blocked("external protocol", request.getURL());
            allowOsExecution.set(false);
        }
    }

    private static final class Popups extends CefLifeSpanHandlerAdapter {
        @Override
        public boolean onBeforePopup(CefBrowser browser, CefFrame frame, String targetUrl, String targetFrameName) {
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
