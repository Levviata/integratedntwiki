package com.levviata.integratedntwiki.mcef;

import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.callback.CefContextMenuParams;
import org.cef.callback.CefMenuModel;
import org.cef.handler.CefContextMenuHandlerAdapter;

/**
 * Phase 3 stand-in for Chromium's context menu.
 * <p>
 * An off-screen browser cannot draw Chromium's native menu, and with no handler installed CEF still tries to run
 * it (a modal OS menu positioned from the off-screen view's fake screen origin, invisible or off to the side). That
 * menu captures the next clicks and could activate one of its items, which is what made a right-click appear to
 * "open the link" later. Clearing the model cancels the native menu; the right-click itself still reaches the page
 * (JavaScript {@code contextmenu} handlers run). Phase 8 renders this same model in Minecraft instead of clearing it.
 */
final class BrowserContextMenu extends CefContextMenuHandlerAdapter {
    @Override
    public void onBeforeContextMenu(CefBrowser browser, CefFrame frame, CefContextMenuParams params, CefMenuModel model) {
        MCEF.LOGGER.info("Chromium context menu requested at {},{} (link={}, {} items): native menu suppressed until Phase 8",
                params.getXCoord(), params.getYCoord(), params.getLinkUrl(), model.getCount());
        model.clear();
    }
}
