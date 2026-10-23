# Phase 8: browser functionality audit (status: audited by reading the code; 4 gaps fixed; NOT built or run in game)

## How to read this
Every feature was traced to the class that owns it. "Verified" below means **verified by reading the code and by the pure-logic
tests**; anything that needs Chromium running is marked **G** (must be confirmed in game). Nothing here was run in game.

## Environment limits (explicit)
- No Gradle, NeoForge/Minecraft jars, network or CEF natives: **the mod was not built and Chromium was never started**.
- A JDK compiler is available (`jdk.compiler`). Done: the three pure test suites pass (ShellSelfTest 143, Phase6SelfTest 233,
  WikiUrlsSelfTest 108, 0 failures), and every changed file was parsed and resolved against the real `java-cef` sources.
  The only unresolved symbols are Minecraft/LWJGL ones that already existed (GLFW, Component, Screen, font ...), so new code that
  touches only those could not be type-checked. Please run `gradlew build` first.

## Architecture map (who owns what)
| Concern | Owner |
|---|---|
| JCEF init, cache/profile | `mcef/CefUtil` (`cache_path` = `<mcef libraries>/../cache`), `mcef/MCEF`, `mcef/MCEFClient` |
| Tabs, closed-tab list, load/title/address handlers | `shell/BrowserSession`, `shell/BrowserTab` |
| Keyboard table / routing | `shell/Shortcuts`, `ChromiumProofScreen.keyPressed/runShortcut`, `mcef/BrowserInput` |
| Mouse | `ChromiumProofScreen.mouse*`, `mcef/BrowserInput` |
| History | Chromium (`browser.goBack/goForward`, `onLoadingStateChange`) |
| Zoom | `shell/Zoom`, `BrowserTab.setZoomLevel` (real CEF zoom) |
| Find | `ChromiumProofScreen` find bar -> `browser.find(...)` |
| Context menu | `mcef/BrowserContextMenu` (+ screen drawing, new) |
| URL restrictions | `browser/WikiUrls`, `browser/WikiBrowserSecurity` (not touched) |
| NTM integration | `client/*`, `wiki/*` (H key legacy screen; not touched) |

## Result per feature
Legend: AV = Already implemented, verified (code reading) · AC = corrected · PC = partially implemented, completed · MI = missing, implemented · NC = requires no changes · KI = known issue, fixed · KL = known limitation

### Tabs
| Feature | Result |
|---|---|
| Create | **NC**. `openTab` / `openNewTab`, `maxTabs` limit, message when full. G |
| Close | **NC**. X, middle-click on tab, Ctrl+W/F4; neighbour selected, closing the last ends the session. G |
| Switch | **NC**. click, Ctrl+Tab/PgUp/PgDn/1..9. Hidden tabs are blurred and autoscroll cancelled. G |
| Reload | **NC**. button, F5/Ctrl+R, Ctrl+F5/Ctrl+Shift+R (`reload`/`reloadIgnoreCache`). G |
| Independent state | **NC**. one `MCEFBrowser` + `BrowserInput` + title/url/loading/zoom/error per `BrowserTab`. |
| Titles, favicons, loading state | **NC**. `onTitleChange`, `FaviconStore`/`Favicons`, `onLoadingStateChange` (reload->stop, bar, tab accent). G |
| Reordering | **MI**. Missing (Phase 6 listed MOVE_TAB as X). Now: press selects the tab (like Chrome) and dragging it sideways moves it (`Drag.TAB` in `ChromiumProofScreen`, `BrowserSession.moveTab`). The active tab stays the same tab; closed-tab list and `findTab` are unaffected (they hold objects/URLs, not indices). G |
| Reopen closed tabs / **`Shift+T`** | **KI**. Cause found by reading: the closed-tab list was an instance field cleared by `dispose()`. Closing the last tab (or the window button / Ctrl+Shift+W) ends the session, so the next window had nothing to reopen ("No closed tab to reopen"). Fix: the list is now `static` (addresses only, max 10) and `dispose()` also remembers the tabs still open, tab 1 first. Files: `BrowserSession`. Note: the shortcut is **Ctrl+Shift+T** (as in Chromium). Plain Shift+T is just the letter T and is typed into the page; it was never bound and was deliberately not made a shortcut. If it still fails with several tabs open, the log lines `Closed tab remembered...` / `Reopen closed tab: N remembered...` from Phase 6 will say where. The key mapping itself is unit-tested (Phase6SelfTest). G |
| Middle-click | **NC**. On a tab: close. On a wiki link: background tab (`onOpenURLFromTab`); Ctrl+Shift+click: tab and switch. Autoscroll on empty page. G |
| Shortcuts | **NC**. Table in `Shortcuts` (unit-tested). Not changed. |

### History
| Feature | Result |
|---|---|
| Back / Forward / per-tab stack / navigate-after-Back / redirects | **NC**. No Minecraft-side history exists: `goBack`/`goForward` are Chromium's, buttons follow `canGoBack/Forward` from `onLoadingStateChange`, each tab is its own `CefBrowser`, so stacks are separate by construction. Redirects are followed by Chromium and every hop is checked by `WikiBrowserSecurity` (`onBeforeBrowse`, `onResourceRedirect`); the address follows via `onAddressChange`. Mouse 4/5 and Alt+Left/Right use the same calls. G |
| Closing/reopening tabs | **KL**. A reopened tab starts a fresh history at the closed tab's last address; this java-cef exposes no navigation-entry list to restore (same limit as Phase 6). |

### Clipboard
| Feature | Result |
|---|---|
| Copy/cut/paste/select all/plain paste in the page | **NC** (keys) + **MI** (menu). Ctrl+C/X/V/A, Ctrl+Shift+V are forwarded to Chromium untouched (no shortcut matches them), so Chromium uses the OS clipboard. G. The new context menu calls Chromium's `frame.cut/copy/paste` and `execCommand('selectAll')`. |
| Address/find/zoom fields | **NC**. Shell fields use the OS clipboard (`glfwGet/SetClipboardString`), Ctrl+A/C/X/V, Shift/Ctrl+Insert, undo/redo (unit-tested). |
| "Paste without formatting" in the menu | **KL**. No Chromium call for it in this java-cef; Ctrl+Shift+V still works through Chromium. |

### Zoom
**NC**. Real CEF zoom (`setZoomLevel`), per-tab level re-applied on show and on load end, % read back from Chromium; Ctrl+= / - / 0, keypad, Ctrl+wheel, magnifier menu. The old MCEF hard-coded zoom is off. Maths unit-tested; behaviour G.

### Find in page
| Feature | Result |
|---|---|
| Ctrl+F, search text, next/previous, Esc | **NC**. Connected to Chromium: `browser.find(text, forward, matchCase, findNext)` and `stopFinding`; Enter/Shift+Enter/Ctrl+G/Ctrl+Shift+G; Esc closes and keeps the match selected. G |
| Highlighted matches | **NC**. Drawn by Chromium itself. G |
| **Match count** | **KL**. This java-cef has no `CefFindHandler` (verified: no find-result API in `java-cef/java`), so the "3/12" counter cannot come from Chromium and was not faked. Needs a java-cef/native change. |

### Context menus
**MI**. Before: the native menu was cancelled and nothing was shown. Now `BrowserContextMenu` still cancels the native OS menu (it cannot be shown for an off-screen browser) but records what Chromium says the menu is about; the screen draws a Minecraft menu: link (open in new tab, copy link address), image (open in new tab, copy image address), selection/editable field (cut, copy, paste), plain page (back, forward, reload) and select all. Items run through Chromium/the tab, "open" items are disabled when `WikiUrls` would refuse the address. The right-click still reaches the page; the menu closes on any key, wheel, click elsewhere, or tab switch; while it is open page mouse-move is paused. Files: `BrowserContextMenu`, `ChromiumProofScreen`, lang. G. Limits: no spellcheck, no "save image as", DevTools/"Inspect" deliberately absent (bypasses `WikiUrls`).

### Cookies / local storage
**NC**. `CefUtil` sets a persistent `cache_path`; all tabs share the one Chromium profile (as tabs in one Chrome window do), so cookies, localStorage, IndexedDB and the HTTP cache are Chromium's own and survive navigation, tabs and restarts. There is no Minecraft-side storage. Isolation from the user's real browser is by construction (separate profile directory). `WikiCookies` belongs to the legacy H-key screen, not this browser. G.

### Error pages
**PC, completed**. Before: no `onLoadError` handler (Chromium's own error page would show, and its look and retry link are outside the shell). Now `BrowserSession` records a main-frame load failure on the tab (cleared when the next load starts) and the screen draws "This page can't be loaded", Chromium's error text and the address over the page area; F5 / reload retries. Cancelled loads (`ERR_ABORTED`) and loads our own URL policy blocked (`ERR_BLOCKED_BY_CLIENT`) are not reported. No new networking, no `data:` page (which `WikiUrls` forbids), no URL-policy change. The client cannot crash on it (plain state + drawing). Files: `BrowserSession`, `BrowserTab`, `ChromiumProofScreen`, lang. G. Limit: sub-resource failures (e.g. one image) are not an error page, as in Chrome.

### URL restrictions / NTM / rendering
Not touched: `WikiUrls`, `WikiBrowserSecurity`, `client/*`, `wiki/*`, `BrowserInput`, `MCEFBrowser`, rendering. New "open in new tab" menu items go through `isTopLevelAllowed` and `session.openTab` (which uses `MCEF.createBrowser`, which refuses non-wiki URLs).

## Files changed
`shell/BrowserSession.java`, `shell/BrowserTab.java`, `mcef/BrowserContextMenu.java`, `mcef/ChromiumProofScreen.java`, `resources/.../lang/en_us.json`, `PHASE8.md`.

## Checklist to run in game (F9)
1. Ctrl+T, open two pages, Ctrl+W, **Ctrl+Shift+T** -> tab returns. Close the only tab (window closes), F9 again, Ctrl+Shift+T -> reopens it.
2. Drag a tab left/right: it moves, stays selected; middle-click closes; Ctrl+Tab order follows the new order.
3. A -> B -> C, Back, Back, Forward, open D after Back (Forward disabled); same in a second tab (independent).
4. Right-click: plain page (Back/Forward/Reload/Select all), a link (open in new tab / copy address; paste in the URL bar), selected text (Copy), the wiki search box (Cut/Copy/Paste), an image. Esc/click elsewhere closes it; left-click selection and scrolling still work afterwards.
5. Ctrl+C in page then paste in another app and back; Ctrl+A, Ctrl+X/V in the search box; address bar clipboard.
6. Zoom, Find (Ctrl+F, Enter, Ctrl+G, Esc) regression from Phase 6.
7. Disconnect the network, open a wiki page: error text appears, no crash; reconnect, F5 loads it.
8. Cookies: change a wiki preference that uses storage, restart the game, it persists.
9. Regressions: Phase 3-6 checklists, blocked URLs (Ctrl+Shift+F1..F9), H-key legacy screen.

## Follow-up after in-game test (checklist items 1-3, 5-9 passed; 4 partly)
- **Right-click flakiness (item 4)**: a real bug in the new menu, not your mouse. While a context menu was open, the next right-click was swallowed only to close the menu, so the page never got it and no new menu opened (that is the "several right clicks" effect). Now a right-click while the menu is open closes it and goes on to the page, which opens the new menu at once; left-click outside still just closes it. Untested in game. If it still drops clicks, the next suspect is rapid right-clicks being counted as a double-click (`ClickCounter`) before they reach Chromium; send the log lines `Chromium context menu requested` for the missed clicks.
- **Error page context (item 7)**: the error now explains why in plain words (offline, DNS, timeout, connection refused/reset, secure-connection problem, redirect loop, other), shows the address, the technical Chromium code for reports, and the retry hint. Mapping is the pure `shell/LoadErrors` (checked with a quick test: 8/8); texts are in `en_us.json` (`integratedntwiki.error.why.*`). Files: `LoadErrors`, `BrowserSession`, `ChromiumProofScreen`, lang.
