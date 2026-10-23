# Phase 6: Chromium keyboard/mouse parity (status: written; pure logic unit-tested, type-checked against API stubs, NOT yet run in game)

Reference: `chromium_pc_keyboard_mouse_controls.xlsx`. One rule everywhere: **a key/button is handled by exactly one side**.
Browser shortcuts live in one table (`shell/Shortcuts`); a matching key is consumed by the screen and its release is swallowed too
(`consumedKeys`). `MCEFBrowser.browserControls` (the old MCEF hard-coded Ctrl+R / Alt+Arrows / Ctrl+wheel zoom) is now **off**, so nothing is handled twice.

## New this phase
- **Zoom**: magnifier button left of the globe -> menu `[-  100%  +  [Reset]]`. Real CEF zoom (`setZoomLevel`, level = log1.2(factor)), Chrome's preset steps (25..500%).
  Click the percentage to type a value (Enter applies, Esc cancels, 25-500 clamped). The shown % is read back from Chromium (`getZoomLevel`), not remembered.
  Per tab: Chromium keeps zoom per *site*, so each tab remembers its level and re-applies it when shown and after each page load. The button is underlined when the page is not 100%.
  Menu closes on: click elsewhere, Esc, zoom button, navigation actions, tab switch. While open it never takes the keyboard from the page (only while the % is being typed).
  Ctrl+wheel over the page and Ctrl+= / Ctrl+- / Ctrl+0 (+ keypad, + Ctrl+Shift variants) use the same code. Ctrl+wheel over the *shell* still resizes the shell (Phase 5).
- **Favicon**: `FaviconStore` (pure). The first icon fetched from nucleartech.wiki becomes the shared icon, drawn whenever a tab's own icon is missing/loading/failed.
  A page that declares no icon never triggers a `/favicon.ico` guess once the shared icon exists. Failures retry once after 1.5 s, then at most every 30 s while no shared icon exists; once it exists, no more retries, and further failures log at DEBUG only.
  Image-only hosts (liberapay, u-group13) never become the shared icon. Everything is released with `Favicons.releaseAll()` when the window closes (a late download after that is ignored).
- **Autoscroll**: Chromium runs the autoscroll; it announces it only through its cursor (`MIDDLE_PANNING` + 8 directions). Cause of the missing icon: `CefCursorType` maps all nine to GLFW id 0 -> default arrow.
  Now they are real GLFW cursors (`AutoscrollCursor` pixels via `glfwCreateCursor`), i.e. the OS cursor itself, so nothing is drawn under/over it.
  `BrowserInput.autoscrolling()` follows that cursor. While active, moves are forwarded even over the shell (no "mouse left" event). It is cancelled (Esc to the page, then a middle click if the cursor still says autoscrolling 250 ms later) on: Esc, a click on the shell, keyboard focus moving to a shell field/menu, tab switch, minimize/close, window focus loss, pointer leaving the game window with no button held. Clicks/keys inside the page cancel it in Chromium itself.
- **Find in page**: Ctrl+F opens a bar at the top right of the page (field, previous, next, close). Search as you type, Enter / Shift+Enter, Ctrl+G / Ctrl+Shift+G (opens the bar if closed), Esc closes (current match stays selected). Belongs to one tab; switching tabs closes it.
- **Maximize button** between minimize and close (same as double-clicking the empty tab strip; icon switches to "restore" while maximized).
- **Mouse**: Ctrl/Shift/Alt are now sent with every mouse event (live GLFW state, as **GLFW modifier bits**: that is what the native `GetCefModifiersGlfw` decodes; an earlier revision wrongly sent CEF flags, so Ctrl arrived as Alt and Ctrl+click did nothing) -> Ctrl+click = background tab, Ctrl+Shift+click = new tab and switch to it. Mouse 4/5 = Back/Forward. Double-click on the empty tab strip toggles maximize. Horizontal wheel works (sent as Shift+wheel). The wheel keeps GLFW bits too (the native code turns Shift+wheel into a horizontal delta).
- **Text**: Ctrl+Z, Ctrl+Y, Ctrl+Shift+Z (undo/redo, typing runs are one step) in the URL, find and zoom fields; Ctrl+Shift+V (plain paste). Shift+Space now scrolls up (Chromium reads the shift from the *text* event, which used to carry no modifiers).
- **Esc order**: autoscroll, zoom field/menu, find bar, URL bar (Phase 5 behaviour), in-page drag (cancel), page loading (Stop), else minimize (Phase 4 behaviour). One thing handles it.
- **F6 / Shift+F6** cycle page -> address bar (shown if hidden) -> find bar (if open).
- Tabs: Ctrl+T (also focuses the address bar), Ctrl+Shift+T (last 10 closed), Ctrl+W / Ctrl+F4, Ctrl+Shift+W (ends the session), Ctrl+Tab / Ctrl+PgDn, Ctrl+Shift+Tab / Ctrl+PgUp, Ctrl+1..8, Ctrl+9. Alt+Left/Right, Alt+Home, Ctrl+L / Alt+D, Ctrl+R / F5, Ctrl+Shift+R / Ctrl+F5.

## Excel matrix
Legend: **U** = pure logic unit-tested here (`tools/Phase6SelfTest.java`, 196 checks) and type-checked; **G** = must be confirmed in game (needs Chromium); **X** = not implemented, reason given.

| Control | Result |
|---|---|
| NEW_TAB, REOPEN_TAB, CLOSE_TAB, CLOSE_WINDOW (Ctrl+Shift+W), NEXT/PREVIOUS/1-8/LAST tab | implemented; key mapping U, behaviour G |
| NEW_WINDOW Ctrl+N, NEW_INCOGNITO Ctrl+Shift+N | X: the mod has one browser window and no profiles; wiki-only boundary. (Not consumed by anything else) |
| CLOSE_WINDOW Alt+F4 | left to the OS (closes Minecraft) on purpose |
| BACK/FORWARD (Alt+arrows, mouse 4/5), HOME, FOCUS_ADDRESS_BAR, F6 / Shift+F6, RELOAD, HARD_RELOAD | implemented; mapping U, behaviour G |
| STOP (Esc) | implemented as part of the Esc order above; G |
| SCROLL_* keys, PAGE_TOP/BOTTOM | forwarded to Chromium unchanged (it scrolls natively); Shift+Space fixed; G |
| Wheel, HORIZONTAL_SCROLL | implemented; G (horizontal direction sign is the first thing to check: if reversed, flip the `-scrollX` in `BrowserInput.mouseScrolled`) |
| FIND, NEXT/PREVIOUS_FIND_RESULT | implemented; G. No "3/12" counter: this java-cef has no `CefFindHandler` |
| COPY/CUT/PASTE/SELECT_ALL, DELETE_PREVIOUS_WORD, MOVE_WORD_*, UNDO/REDO, PASTE_PLAIN | page: Chromium (keys forwarded; G). Shell fields: implemented, U (undo/redo) |
| ZOOM_IN/OUT/RESET, Ctrl+wheel | implemented with real CEF zoom; maths U, behaviour G. Non-US layouts where "+" has its own key may not match (GLFW reports physical keys; keypad always works) |
| BOOKMARK_*, HISTORY, DOWNLOADS, CLEAR_DATA, SAVE, PRINT | X: no bookmark/history/download/print subsystem exists, and chrome:// pages are outside the wiki-only boundary. Keys go to the page (ignored) |
| DEVTOOLS, CONSOLE, INSPECT | X deliberately: DevTools is a second browser window that can navigate/fetch anywhere, bypassing `WikiUrls` |
| PRIMARY / AUXILIARY click | existing + modifiers fix; G |
| SECONDARY_CLICK context menu | X (unchanged, planned Phase 8): the native menu is suppressed, the right-click still reaches the page |
| OPEN_BACKGROUND_TAB (Ctrl+click), OPEN_TAB_AND_SWITCH (Ctrl+Shift+click) | implemented; G |
| OPEN_NEW_WINDOW (Shift+click) | X: single window; the java-cef native cancels popups before Java sees them |
| DOWNLOAD_LINK (Alt+click) | X: no `CefDownloadHandler` is installed, Chromium drops the download. Needs a download feature, not Phase 6 |
| DRAG_TAB_NEW_WINDOW, MOVE_TAB | X: single window |
| CANCEL_DRAG (Esc) | in-page drags implemented (G); tab drags n/a |
| BACK_HISTORY / FORWARD_HISTORY (right-click Back/Forward) | X: concrete limit, this java-cef exposes no navigation-entry list |
| TOGGLE_WINDOW_STATE | implemented; G |
| MOUSE_X1 / X2 | implemented; G |
| Autoscroll, favicon, zoom UI | see above; cursor image U (ASCII-checked), favicon policy U, rest G |

## What could not be done here
The sandbox has no Gradle, NeoForge/Minecraft jars, network or CEF natives, so the mod was **not built or run**. What was done: the pure classes were compiled and tested; every Minecraft-dependent file I touched was type-checked against hand-written API stubs (zero errors) - that proves my code is consistent with the signatures the existing code already uses, not that the real build passes. Please run `gradlew build` and the checklist below.

## In-game checklist (F9)
1. Zoom: click the magnifier, `-` `+` change the page, % updates, click % -> type `150` Enter, Reset -> 100%. Ctrl+wheel and Ctrl+= / - / 0 agree. Two tabs: set 150% in one, other stays 100% after switching. Click the page or press Esc: menu closes; typing in the page still works with the menu open.
2. Favicon: open several wiki pages and tabs; same icon everywhere; log has no repeated "No favicon" lines.
3. Autoscroll: middle-click empty page area -> badge cursor and *no arrow*; move below/above the origin to scroll, farther = faster. Click, Esc, alt-tab, moving the pointer out of the game window, opening the URL bar, switching tab: all stop it, normal arrow returns. Middle-click on a link still opens a background tab; select text and drag a link normally.
4. Ctrl+T/W/Tab/1..9/Shift+T, Alt+Left/Right/Home, mouse 4/5, F5, Ctrl+F5, F6/Shift+F6, Ctrl+F then type, Enter, Ctrl+G, Esc.
5. Ctrl+click and Ctrl+Shift+click a link. Double-click the empty tab strip. Shift+wheel and a tilt wheel scroll sideways. Shift+Space scrolls up.
6. Regressions: Phase 3/4/5 checklists (URL bar button/Alt+U/hover/Ctrl+L, Esc, editing, wiki-only blocking, minimize/close, shell scale).

## Tests
`bash -c 'cd <project>; javac -d out <pure sources> tools/ShellSelfTest.java tools/Phase6SelfTest.java; java -cp out ShellSelfTest; java -cp out Phase6SelfTest'`
(pure sources: browser/{UrlInput,WikiUrls}, shell/{ShellScale,ShellLayout,TextField,UrlBarState,FaviconSupport,FaviconStore,Zoom,Shortcuts}, mcef/AutoscrollCursor)

## Follow-ups after the first in-game test
- **Enter in the page** did nothing: GLFW sends no character for Enter and Chromium submits forms / follows links on the text event. Enter now also sends `\r` as a text event.
- **Ctrl+click / Ctrl+Shift+click**: fixed, see the modifier note above.
- **Ctrl+Shift+T**: the key mapping is tested and the code path is the same as Ctrl+T, so I could not find the cause by reading. It now logs `Closed tab remembered for reopening` / `Reopen closed tab: N remembered...` and shows "No closed tab to reopen" / the tab-limit message on screen. If it still fails, send the two log lines. (Note: closing the *last* tab ends the session and forgets closed tabs.)
- **Maximized window**: pull it by the tab strip / toolbar (after 4 units of movement) and it returns to its previous size under the pointer, keeping the pointer's horizontal proportion (`WindowRestore`).
- **Config `maxTabs`** (default 8, range 1-24): new tabs / links stop at the limit with an on-screen message; tabs already open when it is lowered stay. Ctrl+1..N only exist for N <= maxTabs; Ctrl+9 (last tab) only when maxTabs >= 9; a disabled Ctrl+digit goes to the page. Tabs narrow down to 16 units (icon hidden under 28); in a minimum-size window more than ~12 tabs will overflow.
