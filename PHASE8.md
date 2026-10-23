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
| Copy/cut/paste/select all/plain paste in the page | **Copy and cut: superseded by Pass 2 below (they did not reach the OS clipboard in game).** Original note: **NC** (keys) + **MI** (menu). Ctrl+C/X/V/A, Ctrl+Shift+V are forwarded to Chromium untouched (no shortcut matches them), so Chromium uses the OS clipboard. G. The new context menu calls Chromium's `frame.cut/copy/paste` and `execCommand('selectAll')`. |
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

---

# Pass 2: clipboard bridge, tab context menu, page context menu

Status: **implemented; NOT built with Gradle and NOT run in game.** Everything in "Verified" means read and type-checked, not seen working.

## What was already there before this pass
- **No clipboard bridge existed in the code I was given.** The brief said one had been started; the project zip contains no such code (searched every source file for clipboard use). So it was written here from scratch rather than finished. If you have a newer copy with half a bridge in it, send it and I will merge instead.
- Address / find / zoom fields: `editKey` already did Ctrl+A/C/X/V, Shift/Ctrl+Insert and undo/redo against the OS clipboard through GLFW. On reading it, that code is correct, so the URL bar was **not** intentionally different and had no obvious bug of its own (see the diagnosis below).
- Page keys: Ctrl+C/X/V/A went to Chromium as plain key events, and the context-menu Copy had a text fallback (a hint that Chromium's own copy was already known to be unreliable).
- Tab shortcuts (Ctrl+T/W/R/Shift+T), reload, back, forward, `BrowserSession.closeTab/reopenClosedTab/moveTab`, the page context menu (Back/Forward/Reload/Select all, link, image, selection, editable items).
- Right-click on a tab did nothing. There was no tab menu and no pinning.

## Diagnosis (clipboard and URL bar)
One cause explains both reports, by reading the code: Chromium in an off-screen browser did not surface its selection on the OS clipboard, so **Ctrl+C in the page left the OS clipboard unchanged**. Then "paste into the URL bar" pasted the old contents, which looks like "I cannot copy text into the URL bar". The URL-bar paste path itself reads the OS clipboard directly and reads correctly. This is the most likely explanation but I could not reproduce it (no game here), so it is **a diagnosis, not a confirmed fact**. The URL bar was also hardened (below), and its paste now says so when the clipboard has no text, so a second cause would show up instead of failing silently.

## Clipboard fix (`mcef/ClipboardBridge`, `mcef/PageQuery`, `shell/PageKeys`)
- Ctrl+C, Ctrl+Insert (copy) and Ctrl+X, Shift+Delete (cut) in the page are no longer sent to Chromium as keys. The shell asks the page, in the focused frame (so iframes work), for its selected text and writes it to the **real OS clipboard** with GLFW. There is no internal-only clipboard.
- The page answers over `console.log`, which arrives in `onConsoleMessage` (this java-cef has no message router wired up). Each question carries a random one-time number and is accepted only from the browser that was asked, so a page cannot trigger actions by logging text.
- Selection behaviour is untouched: nothing is cleared. Works for mouse, keyboard, double/triple click and Select all, and for text selected inside input/textarea fields. Password fields are never copied. No selection means the clipboard is left alone.
- Cut copies the same way, then deletes the selection in editable fields only (a read-only page does nothing, as in Chrome).
- Safety net: if the page does not answer within 400 ms (script blocked, page navigating) Chromium's own `frame.copy()` / `frame.cut()` runs, so this is never worse than before, and a warning is logged.
- The context-menu Copy / Cut use the same path (Copy writes the selection Chromium reported when the menu opened). Paste is unchanged (`frame.paste()`).
- Paste with Ctrl+V in the page is **not** bridged: Chromium reads the OS clipboard itself, and what was copied is now on it.
- Limits: text only (no rich HTML or image copy; Chromium's own copy only runs as the fallback); copy events a page registers do not fire for bridged copies.

## URL bar (and find / zoom fields)
- `editKey` now goes through `ClipboardBridge.read/write` (same OS clipboard calls, with error handling), pastes the address trimmed, and shows "The clipboard holds no text to paste." instead of doing nothing silently. Added Shift+Delete = cut. Ctrl+C / X / V / A, Shift/Ctrl+Insert, undo/redo, caret, selection and typing are otherwise unchanged. The architecture (the shell owns the field, not Chromium) is kept.

## Tab context menu (right-click on a tab): its own menu
Opened by `openTabMenu`, drawn and run by the shell. The click never reaches Chromium, so the page menu cannot open from a tab, and a right-click on the page never reaches the tab code. The two use a separate `MenuKind` and target (the right-clicked tab, not necessarily the active one). Stale page-menu requests are discarded when a tab menu opens.

The brief says 10 actions but lists 11; all 11 are there:
| Item | Hint | Implementation |
|---|---|---|
| New tab | Ctrl+T | existing `openNewTab` (disabled at the tab limit) |
| Reload | Ctrl+R | `browser.reload()` on that tab |
| Reload all pages | | reloads every tab |
| Copy page URL | | that tab's address to the OS clipboard |
| Duplicate tab | | `BrowserSession.duplicateTab`: new tab right after it, same address and zoom, fresh history (as for reopened tabs); disabled at the limit or for an address `WikiUrls` refuses |
| Pin tab / Unpin tab | | new: `BrowserTab.pinned`; pinned tabs form a group at the left, show a gold line and no close button, and cannot be dragged out of their group |
| Close tab | Ctrl+W | existing `closeTabAt` (closing the last tab ends the session, as before) |
| Close other tabs | | pinned tabs stay (as Chrome); disabled when nothing would close |
| Close tabs to the right | | pinned tabs are never to the right; disabled when nothing would close |
| Close duplicate tabs | | one tab per address survives: a pinned one, else the right-clicked one, else the leftmost; tabs with no address yet are not duplicates |
| Reopen last closed tab | Ctrl+Shift+T | the same `reopenClosedTab` the shortcut now calls (extracted, not copied); disabled when none |
Bulk closes go through `closeMatching`: closed addresses are remembered for reopening (leftmost reopens first), the shown tab stays shown, and it never closes every tab.

## Page context menu (right-click on the page): separate
Plain page: **Back** (Alt+Left), **Forward** (Shift+Backspace), **Reload** (F5), **Enter / Exit full screen** (F11), **Copy address**, then Select all (kept from before). Link, image, selection and editable-field menus are as before, now with shortcut hints and the bridged Copy/Cut.
- Back/Reload and Alt+Left / F5 were already real shortcuts. **Full screen** calls Minecraft's own toggle (what F11 does; F11 itself is handled by Minecraft before this screen sees it) and saves the option.
- **Shift+Backspace was not a shortcut and is now one, with a guard.** Binding it blindly would turn Shift+Backspace in a search box into "Forward". The key still goes to the page; the page is then asked whether a text field has focus, and only if not does the browser go Forward. If the page does not answer, nothing happens.

## Files changed
New: `mcef/ClipboardBridge`, `mcef/PageQuery`, `shell/PageKeys`, `tools/Phase8SelfTest`. Changed: `mcef/ChromiumProofScreen`, `shell/BrowserSession`, `shell/BrowserTab`, `resources/.../lang/en_us.json` (the copy under `src/main/resources`; the stale one under `src/main/java/resources` was left alone), `PHASE8.md`. Not touched: `jcef_commit`, `WikiUrls`, `WikiBrowserSecurity`, `BrowserInput`, `MCEFBrowser`, rendering, `client/*`, `wiki/*`.

## What was verified, and what was not
- Run here: `Phase8SelfTest` (34 checks: the copy/cut/Forward chords, Num/Caps Lock bits, AltGr and Ctrl+Shift not matching, and that `Shortcuts` leaves those keys alone), `ShellSelfTest` (143) and `Phase6SelfTest` (233): 0 failures.
- Compiled here against the real java-cef sources, with small stand-ins for GLFW, slf4j and `Component`: `BrowserSession`, `BrowserTab`, `PageQuery`, `ClipboardBridge`, `PageKeys` have no errors. `ChromiumProofScreen` could not be compiled (it needs the Minecraft jars); I checked that no error remains in it except missing Minecraft symbols and stand-in artifacts. **The Minecraft calls I added there are unchecked: `minecraft.getWindow().toggleFullScreen()`, `.isFullscreen()` and `minecraft.options.fullscreen().set(..)`.** If the build rejects them, only `toggleFullScreen()` needs changing.
- **Not run in game, so not proven:** that the page really answers over the console channel in your JCEF build, that `glfwSetClipboardString` then lands on the Windows clipboard, and everything visual. Please run `gradlew build` first.

## Checklist to run in game (F9)
1. **Copy:** select wiki text, Ctrl+C, paste in another application. Also try double/triple click, Select all, text inside the wiki search box, Ctrl+X in that box. Log: `Copied N chars from the page to the OS clipboard`. If instead you see `The page did not answer the copy request`, the console channel is blocked and only the old Chromium copy ran: send me that log line.
2. **Paste in:** copy text elsewhere, click the URL bar, Ctrl+V; also Shift+Insert. With an image on the clipboard the status line should say there is no text.
3. **Copy out of the URL bar:** select address text, Ctrl+C, paste elsewhere; Ctrl+X; typing, Home/End, Shift+arrows, Ctrl+Z.
4. **Tab menu:** right-click a tab: only the tab menu opens (11 rows). Try each row, on a non-active tab too. Pin two tabs, drag a pinned tab (stays in its group), close others (pinned stay), open the same page twice and Close duplicates, Reopen last closed.
5. **Page menu:** right-click the page: Back/Forward/Reload/full screen/Copy address (paste the address in the URL bar); right-click a tab right after: only the tab menu. Press Shift+Backspace on a page (Forward) and inside the wiki search box (deletes a character, does not navigate).
6. **Regressions:** tab switching, creating and closing tabs, Ctrl+Shift+T, URL navigation, text selection, mouse buttons 4/5, Ctrl+wheel zoom, find (Ctrl+F), the H/JEI wiki screen, blocked URLs (Ctrl+Shift+F1..F9).

## Follow-up after in-game test of Pass 2 (items 1-3, 5, 6 passed; 4 failed)
- **Tab menu closed and the page menu opened (item 4):** real bug. Chromium opens its context menu on the right button's *release*, and releases are always forwarded to the page (so buttons never stick). The release of the right-click made on the tab reached Chromium, which asked for a page menu that replaced the tab menu. Fix: the right-click that opens a tab menu marks its release as swallowed (`swallowRightRelease`), and `pollContextMenu` ignores page-menu requests while a tab menu is open. Files: `ChromiumProofScreen`. Not re-run in game.
