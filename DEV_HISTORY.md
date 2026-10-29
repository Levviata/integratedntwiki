# Development History

The record of how the mod was built, phase by phase (Phases 1 to 11, including 8.5). It replaces the separate `PHASE1.md` to `PHASE11.md` files (including `PHASE8.5.md`).

**How to read it.** Each phase keeps its original text, which was written in an authoring environment with no game, no Gradle and sometimes no network, so many "NOT run in game" / "unbuilt" sentences are historical. On 2026-10-28 every phase got a corrected status line and an "Update" note listing what changed since. Those notes win over the old body text. Current state, in short:

- All ten targets build with Gradle and were tested in game by the owner. GitHub Actions CI is currently not running (a GitHub payment failure), so CI is not a signal until that is fixed.
- A PS5 (DualSense) controller was tried in the browser window on NeoForge 26.2 and worked well; the controller is untested on the other targets, and Xbox and Switch 2 pads are untested everywhere.
- Cookie logins persist across restarts in the same instance.
- The `-Djava.awt.headless=false` argument is no longer needed for the desktop window.
- **Not yet tested:** the desktop browser staying above a fullscreen game (Windows), and the desktop window and Chromium closing when the client stops.

For the current feature list see `README.md` and `changelog.txt`; for targets, `PORTING_MATRIX.md`; for known bugs, `BUGS.md`.

## Contents
- Phase 1: Chromium inside Minecraft 26.2 (status: VERIFIED; shipped since 1.0.0, tested on all ten targets)
- Phase 2: wiki-only navigation boundary (status: VERIFIED in game (latest.log: all 8 hostile URLs blocked, external link opened in own browser); still the policy in 1.2.0 on every target)
- Phase 3: raw browser input and focus ownership (status: VERIFIED in game; the ownership rules still hold on all targets)
- Phase 4: browser shell (status: TESTED in game on all targets; the notes below were rewritten where 1.2.0 changed them)
- Phase 5: URL bar (status: TESTED in game on all targets; behaviour below unchanged in 1.2.0)
- Phase 6: Chromium keyboard/mouse parity (status: TESTED in game on all targets; per-item results of the "G" checklist were not recorded)
- Phase 7: controller support (status: implemented on NeoForge 26.2 and ported to the other targets; tested in game on NeoForge 26.2 with a PS5 (DualSense) controller, which worked well; Xbox and Switch 2 pads still untested)
- Phase 8: browser functionality audit (status: audited by reading the code; gaps fixed; later confirmed in game, see the follow-up sections; tested on all targets)
- Phase 8.5: Wiki browser marker system (status: shipped in 1.1.0 and tested in game on all targets)
- Phase 9: NTM integration and search (status: implemented, shipped and tested in game on all targets; H / Ctrl+H / Alt+H / Ctrl+Alt+H open the wiki)
- Phase 10: desktop shell, F9 overlay, snapping (status: implemented, shipped in 1.1.0 and tested in game on all targets; the 1.2.0 desktop additions below are partly untested)
- Phase 11: bug fixes, controls key map, desktop session (status: shipped in 1.1.0 and tested in game on all targets)

---

# Phase 1: Chromium inside Minecraft 26.2 (status: VERIFIED; shipped since 1.0.0, tested on all ten targets)

> **Update (1.2.0):** the one-time setup below is historical. `java-cef` is now a git submodule (CinemaMod/java-cef) and the MCEF 26.2 port is a submodule too (`Levviata/MCEF-26.2`, at `src/main/java/com/levviata/integratedntwiki/mcef`). The pinned java-cef commit lives in `gradle.properties` as `jcef_commit`. Clone with `--recurse-submodules`. The `ChromiumProofScreen` / F9 proof screen grew into the full browser window (Phases 3-11).

## One-time setup (historical: superseded by the submodules, see the update above)
1. In a full clone of CinemaMod/mcef at tag `2.1.6-1.21.4` run `git submodule status common/java-cef`; the hash it prints is the pinned java-cef commit.
2. `git clone https://github.com/CinemaMod/java-cef java-cef && git -C java-cef checkout <that hash>` (inside this project folder, so `java-cef/java/org/cef/CefApp.java` exists).
3. Put the same hash in `gradle.properties` as `jcef_commit=<hash>` (it selects which natives are downloaded from mcef-download.cinemamod.com).
4. `./gradlew runClient`, join a world, press **F9**.

## What the test does
F9 opens `ChromiumProofScreen`: downloads/extracts natives (progress shown), initializes CEF, creates one off-screen browser,
loads https://nucleartech.wiki/, draws it in the screen, forwards mouse/wheel/keys/chars. Esc closes it (browser closed in `removed()`).
Check latest.log: every open logs "Chromium browser created, live browsers: 1" and every close "...closed, live browsers: 0".

## Checklist to run (open/close twice, resize the window, click a link, type in the wiki search box, scroll, quit with it open)
After the run, confirm no `jcef_helper` process remains.

## Changes from MCEF 2.1.6
| MCEF | Here |
|---|---|
| 4 mixins (ClientPackSource, Minecraft.setScreen, GameRenderer.render, Minecraft.close) | none; lazy `MCEF.prepare()/initialize()`, pump from the screen, shutdown hook + Windows helper cleanup in `MCEF.shutdown()` |
| raw OpenGL texture upload (`MCEFRenderer`) | `NativeImage` + `DynamicTexture` registered in `TextureManager` |
| `getWindow().getWindow()` | `GLFW.glfwGetCurrentContext()` |
| `--disable-web-security`, widevine, autoplay switches | removed (Chromium isolation stays on) |
| `mod://` scheme, downloader menu screen, settings file, popup layer | not ported (popups return in the input phase) |

---

# Phase 2: wiki-only navigation boundary (status: VERIFIED in game (latest.log: all 8 hostile URLs blocked, external link opened in own browser); still the policy in 1.2.0 on every target)

> **Changes since:** images from `thumb.wikimedia.org` are now allowed (Commons thumbnails such as Broken_link.png on Category:Fluids were blocked). `xmpp:` links are handed to the OS and `mailto:` links respect the configured external browser path (1.1.0). Failed or error-answered page resources are logged, which tells a broken image from a blocked one.

## Policy (`browser/WikiUrls.java`, pure Java)
- Top-level: `https`, host exactly `nucleartech.wiki`, port default/443, no credentials. Parsed with `java.net.URI`; no substring checks.
- Fail closed: backslashes, whitespace, control or non-ASCII characters, opaque/unparseable URLs, trailing-dot hosts, IP literals.
- Subresources: wiki origin, plus `liberapay.com` for **images only** (the real Main Page embeds its donate button; every other
  external host in the saved wiki is a plain link). `data:` for non-frame resources, `blob:` only from the wiki, `about:blank` only for iframes.
- External open: http(s) to a public domain name only (no IP literals in any notation, no single-label or .local/.lan/.internal hosts).

## Enforcement (`browser/WikiBrowserSecurity.java`, installed in `MCEF.initialize` before any browser exists)
1. `onBeforeBrowse`: every navigation and redirect, main frame and iframes.
2. Resource request handler: every request by resource type, subresource redirects, OS protocol handlers (`mailto:`, `steam:` ...) denied.
3. Life-span handler: popups / `target=_blank` never create a window; allowed ones load in the same browser (tabs arrive in Phase 8).
4. `MCEF.createBrowser` refuses a non-wiki start URL.
A blocked link the user *clicked* goes to their own browser (`ExternalBrowser`); scripts and redirects never do.
Config `externalBrowserPath`: defaults to Edge if installed in its standard place (Windows), else the system default browser.

## Verify
Unit: `javac -d out src/main/java/com/levviata/integratedntwiki/browser/WikiUrls.java tools/WikiUrlsSelfTest.java && java -cp out WikiUrlsSelfTest` (105 checks).
In game (F9 screen), Ctrl+Shift+F1 .. F9 load: 1 wiki page (must load), 2 example.com, 3 file://, 4 localhost, 5 nucleartech.wiki.example.com,
6 example.com/nucleartech.wiki, 7 nucleartech.wiki@example.com, 8 ftp://, 9 data: (2-9 must be blocked; latest.log shows "Blocked navigation: ...").
Then click a GitHub/Discord link on the Main Page: it must open in your own browser and the page must stay put.

---

# Phase 3: raw browser input and focus ownership (status: VERIFIED in game; the ownership rules still hold on all targets)

> **Superseded limits:** everything under "Known limits" was handled later. Modifier keys during mouse clicks are forwarded (Phase 6), MCEF's built-in shortcuts are off and replaced by the `Shortcuts` table (Phase 6), mouse 4/5 are Back/Forward (Phase 6), right-click menus are drawn (Phase 8). Item 9 of the test ("nothing happens") no longer applies.

All routing lives in `mcef/BrowserInput.java`; `ChromiumProofScreen` only places the view and owns Esc, the resize grip and the test hooks.

## Ownership rules
- Keyboard: `Owner.BROWSER` -> key presses, releases and text go to Chromium only (never to Minecraft); `Owner.MINECRAFT` -> nothing is
  consumed by the browser. Clicking inside the page gives the browser ownership; clicking outside it hands it back to Minecraft.
- Mouse: inside the view -> Chromium; the resize grip and anything outside -> Minecraft. Releases and drags are always forwarded so
  buttons never stay stuck and selections/scrollbar thumbs keep following the pointer outside the view.
- Esc closes the screen (always, for now: it becomes minimize / Chromium's Esc in Phases 4 and 6).
- The whole window losing OS focus (alt-tab) blurs Chromium; regaining it restores focus if the browser owns the keyboard.

## Fixes over Phase 1
- Wheel now carries the real Ctrl/Shift/Alt state (was always 0).
- Mouse buttons 3/4 (back/forward) are no longer sent into native code; Phase 6 maps them to Back/Forward from the Excel.
- Text is sent as code points without modifiers (AltGr on a Spanish/German layout is Ctrl+Alt and would otherwise be eaten as a shortcut).
- Boundary test hooks moved to Ctrl+Shift+F1..F9 so Ctrl+digit stays free for Chromium's tab shortcuts.

## Known limits (verified from the code, to be handled later)
- Modifier keys held during mouse clicks (Shift+click to extend a selection, Ctrl+click) are not forwarded: MCEF's mouse events only carry
  button flags (its own TODO). Needs the fork's `CefMouseEvent` flag encoding; handled in Phase 6 where the Excel needs it.
- MCEF's built-in shortcuts stay on (Ctrl+R reload, Ctrl+=/-/0 zoom, Ctrl+wheel zoom, Alt+Left/Right history); Phase 6 reviews them against the Excel.
- Right-click reaches the page (JS `contextmenu`), but no menu is drawn until Phase 8. Select-box dropdown popups are not composited yet.

## Test (F9)
1. Click the wiki search box and type text with capitals, digits, accents/AltGr characters: it must appear; `h` must not open the wiki.
2. While typing: no gameplay key (inventory, F1, F3, hotbar digits...) may react.
3. Click a link; click a button; drag-select text; double-click a word; scroll with the wheel; drag the page scrollbar thumb.
4. Right-click and middle-click on page content (no crash; middle-click on a wiki link loads it in the same view).
5. Ctrl+wheel zooms; Shift+wheel scrolls horizontally where the page allows it.
6. Hold the mouse button, drag outside the view, release outside: selection continues, no stuck button.
7. Click outside the page: typing no longer reaches it. Click the page again: it does.
8. Alt-tab away and back while the caret is in the search box: typing works again without re-clicking.
9. Mouse back/forward buttons: nothing happens (by design for now).

---

# Phase 4: browser shell (status: TESTED in game on all targets; the notes below were rewritten where 1.2.0 changed them)

> **Changes since the first write-up (1.1.0 / 1.2.0):**
> - **Tabs:** `maxTabs` is configurable, 1-48, default 24 (was a fixed 8). When tabs do not fit they get compact, and an all-tabs list button (chevron) opens a list of every tab, in both shells. Tabs can be dragged, pinned, duplicated and reopened (Phases 6/8).
> - **Resize:** every edge and corner resizes (opposite edge stays put, minimum size held), through a grab strip on the window rim set by `resizeGrabSize` (default 8 screen pixels, range 2-32). The "3 px frame, right/bottom/corner" text below is historical.
> - **Shell scale:** the Minecraft window and the desktop window share one `shellScale` (0 follows the GUI scale); `desktopShellScale` was removed.
> - **Done since "deliberate limits":** URL bar (Phase 5), keyboard tab shortcuts and double-click maximize (Phase 6), tab context menu (Phase 8), tooltips (Phase 11 / MCEF tooltips merge), bundled wiki favicon so it is not fetched on every page.
> - **Scroll bars** in menus, markers and the key map can be clicked and dragged; menus paint over the URL field.

The Minecraft-drawn window around the Chromium view. Chromium still renders and owns everything inside the page;
the shell owns only its own pixels. Opened with the existing F9 test key (`ChromiumProofScreen` keeps its name: the legacy
`WikiScreen` still serves the H key until Phase 9, so renaming now would only collide).

## Structure (`shell/` package)
- `ShellLayout`: pure geometry + hit-testing (unit-tested). Tab bar (tabs, +, minimize, close), toolbar (back, forward, reload/stop, title),
  content, 3 px frame (right/bottom/corner resize; everything else that is not a control moves the window).
- `BrowserSession`: tabs + window rectangle, outlives the screen. Esc / minimize close only the screen (tabs stay);
  the close button (or closing the last tab) disposes every browser and icon texture.
- `BrowserTab`: one `MCEFBrowser` + its `BrowserInput` + title/url/loading/back/forward state (set from Chromium callbacks).
- `Favicons` / `FaviconSupport`: icon discovery (`<link rel=icon>` read with `getSource`, else `/favicon.ico`) and decoding (PNG/GIF/JPEG/ICO).
- `Icons`: pixel-art glyphs drawn with fills.

## Behaviour
- Move: drag the empty tab bar, the title area or the left/top frame. Resize: drag the right/bottom frame or the corner (min 300x180, kept on screen).
- Tabs: click to switch, X or middle-click to close, + for a new tab. Max 8. Middle/Ctrl-click on a wiki link opens it in a background tab
  (`onOpenURLFromTab` -> `WikiBrowserSecurity.NewTabHandler`); when the strip is full it loads in place. Non-wiki links still go to your browser.
- Loading: reload button becomes stop (X), a sliding bar under the toolbar, an accent line under loading tabs.
- Buttons fire on release over the same control. Clicking anything that is not the page gives the keyboard back to Minecraft (Phase 3 rule);
  switching to / opening a tab gives it to the new page.
- Pointer leaving the page sends Chromium a mouse-exit (hover clears) and shows the arrow over the shell; re-entering restores the page cursor.
  A drag that leaves the page keeps following the pointer (Phase 3 behaviour unchanged).
- Background tabs keep running but their frames are not uploaded (`MCEFBrowser.setHidden`); showing one forces a full repaint.

## Deliberate limits (later phases)
- No URL bar (Phase 5), no tab reordering / context menu / tooltips (Phases 8 / 11), keyboard tab shortcuts and double-click-to-maximize (Phase 6).
- The favicon is downloaded by Java, not Chromium (this java-cef has no favicon callback): only URLs `WikiUrls` allows for images, no cookies, redirects re-checked, 1 MiB cap.
- java-cef gives no disposition, so every new-tab link opens in the background (Ctrl+Shift+click "switch to it" needs Phase 6 modifier tracking).
- While the window is minimized nothing pumps Chromium, so pages are frozen until it is reopened.
- Texts are translatable (`integratedntwiki.browser.newTab`); the rest of the shell is icon-only. Full i18n pass: Phase 11.

## Test (F9)
1. F9: a window with one tab opens; title and favicon appear after the page loads; the progress bar shows while loading.
2. Drag the empty tab bar / title area: the window moves and stays on screen. Drag the right edge, bottom edge and corner: it resizes, the page re-lays out. It cannot get smaller than 300x180.
3. Click a wiki link, then Back (enabled), Forward, Reload; while loading the reload button shows an X that stops it.
4. Middle-click a wiki link: a new tab appears in the background. + opens a new tab. Click tabs to switch; X and middle-click close; open 9 tabs: the ninth loads in place.
5. Minimize button and Esc return to the game; F9 restores the same tabs and pages. Close (X) or closing the last tab ends the session: latest.log shows "Chromium browser closed" for each tab; F9 starts fresh.
6. Regression (Phase 3): typing, double/triple-click, drag outside, Ctrl/Shift+wheel, click outside the page stops typing, alt-tab, right-click shows no menu.

## Addendum: shell scale (setting `shellScale`)
The shell (tab bar, toolbar, buttons, frame) is laid out in *shell units* of N physical pixels, independent of the page. Setting
`shellScale` (Mods > IntegratedNTWiki > Config): **0 = follow Minecraft's GUI scale** (the previous behaviour), **1..8 = fixed pixels per unit**.
Whole pixels per unit keep the 1-unit borders and pixel-art icons crisp; the Chromium page is unaffected, so every unit the shell
gives up goes to the wiki. Example: at GUI scale 3 the shell is 3 px per unit; `shellScale=2` makes it two thirds the size.
- **Live change:** Ctrl+scroll over the window frame, tab bar or toolbar (not the page, where Ctrl+scroll zooms the page): up = bigger, down = smaller. It is saved to the config.
- The window keeps its physical size and position when the unit changes (including when the GUI scale changes with the setting on auto).
- Everything that used GUI units (mouse, layout, drag/resize, minimum window size 300x180 *shell units*) is now in shell units; the content size in pixels is exactly `content units * unit`.
- The old scissor around the page was replaced by clamping the drawn region to the content rectangle (no dependence on how scissor interacts with the pose scale).
Unit-tested: `tools/ShellSelfTest.java`.

---

# Phase 5: URL bar (status: TESTED in game on all targets; behaviour below unchanged in 1.2.0)

Hidden by default. When visible it replaces the page title in the toolbar (no layout shift, the page is never resized).

## Three ways to show it
1. **Button**: the globe at the right end of the toolbar toggles it. *Pins* the bar open (accent line under the globe) and focuses the field with the address selected. Clicking again hides it.
2. **Keybind** `Toggle wiki URL bar` (Controls > Integrated NT Wiki; default **Alt+U**, rebindable): same as the button.
3. **Top-edge hover**: moving the pointer into the 3-unit strip along the very top of the browser window (above the tabs; it is flush with the screen edge if the window is) reveals it temporarily.
   Also **Ctrl+L / Alt+D** (the Excel's FOCUS_ADDRESS_BAR): reveal if hidden, focus, select the address.

## When it hides
- *Pinned* (button/keybind): only when you toggle it off. It survives minimizing (the session keeps it).
- *Temporary* (hover / Ctrl+L): never while you are editing or the pointer is over the bar; otherwise 0.9 s after the pointer left, so moving towards it can't make it vanish. It also ends on Enter/Esc and when the window is minimized.
- Clicking the globe while the bar is only peeking pins it instead of hiding it.

## Editing
Shows the current tab's address (follows navigation and tab switches while not editing). Mouse: first click selects all, later clicks place the caret, drag selects, double-click selects all.
Keys: Left/Right/Home/End (+Shift to select, +Ctrl by word), Backspace/Delete (+Ctrl by word), Ctrl+A, Ctrl+C/X/V (OS clipboard), Ctrl/Shift+Insert, Enter, Esc.
Enter: typed text becomes a URL (`browser/UrlInput`): full URL, `nucleartech.wiki/...`, `/wiki/...`, or anything else = wiki search (`Special:Search`, which jumps to an exact article, else lists title and text matches).
The result must pass `WikiUrls.isTopLevelAllowed`; otherwise nothing loads, the field stays open and a red message appears bottom-left (`integratedntwiki.urlbar.blocked`).
Esc: first reverts unsent edits, second returns to the page (a pinned bar stays). While the field is focused no key reaches the page (Phase 3 ownership); the shell shortcuts above still work.

## Not in this phase
Chromium's F6 / Shift+F6 pane cycling and other Excel shortcuts (Phase 6), autocomplete/suggestions, tooltips and a full localization pass (Phase 11).

## Test (F9)
1. URL bar hidden at start. Globe: opens, field focused, address selected; type a word + Enter: wiki search/article loads, bar stays (pinned). Globe again: hides.
2. Alt+U does the same as the globe; rebind it in Controls and check the new key works.
3. Hover the thin top edge of the window: bar appears; move away: it stays ~1 s then hides; move to the toolbar/bar: it stays. Click into it while peeking and type: it stays while focused.
4. Ctrl+L and Alt+D from the page: field opens with address selected; Esc once reverts edits, Esc again returns to the page and (if temporary) hides it.
5. Editing: select with mouse drag and Shift+arrows, Ctrl+A, Ctrl+C then Ctrl+V in another app and back, Ctrl+X, Ctrl+Backspace, long URL scrolls with the caret, text typed with AltGr works.
6. Enter on `example.com`, `file:///C:/x`, `javascript:alert(1)`, `nucleartech.wiki.example.com`: nothing loads, red message, field stays editable.
7. Switch tabs / click links with the field closed and open: the address follows the tab.
8. Shell scale: set `shellScale` to 1, 2, 3 (and 0) in the config, and Ctrl+scroll over the toolbar: the shell resizes, the wiki gets the freed space, the window keeps its place, buttons/tabs/URL bar/drag/resize all hit correctly, text stays crisp.
9. Regressions: Phase 3/4 checklists (typing, double click, tabs, minimize/restore, close).

---

# Phase 6: Chromium keyboard/mouse parity (status: TESTED in game on all targets; per-item results of the "G" checklist were not recorded)

> **Changes since:** `maxTabs` now has range 1-48 and default 24 (the "default 8, range 1-24" in the follow-ups is historical); with the limit above 9, Ctrl+9 (last tab) is available. The "What could not be done here" paragraph describes the original authoring sandbox only: the mod is built by Gradle for all ten targets (GitHub Actions built them too, but is currently not running because of a payment failure). Page cursors now follow the player's own OS cursors on the legacy targets (see the COMPAT files); the autoscroll cursor description below predates that and was not re-checked.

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

---

# Phase 7: controller support (status: implemented on NeoForge 26.2 and ported to the other targets; tested in game on NeoForge 26.2 with a PS5 (DualSense) controller, which worked well; Xbox and Switch 2 pads still untested)

> **Update (1.2.0):** the owner tried a PlayStation 5 controller in the browser window on NeoForge 26.2 and it worked well, so level 4 (physical hardware) is done for the DualSense. Xbox, Switch 2 and an unknown pad are still open, as are the per-control items of the hardware checklist, whose individual results were not recorded. Unless a section below says so, "NOT run in game" / "unbuilt" statements in this file date from the original authoring sandbox: every target now builds with Gradle and all targets were tested in game (controller testing itself was only done with the PS5 pad, on NeoForge 26.2).

Target: NeoForge 26.2 (the authoritative, protected target). The other loaders and Minecraft versions are **not** updated, see "Other targets".

## Verification levels (never mixed)

| Level | What it is | State |
|---|---|---|
| 1. Automated | `tools/Phase7Pad*SelfTest.java`, run by `tools/run-selftests.sh`. Pure JDK, no game, no device. | **Done**: spec 1203 checks, mapper 77, dispatch 392, all passing. |
| 2. Simulated end-to-end | The opt-in keyboard diagnostics (`controllerDiagnostics`): the keyboard drives the real in-game pipeline and browser window. | **Implemented, not run in game.** Procedure below. |
| 3. Virtual device | A virtual gamepad on Windows seen by GLFW as a real one. | **Not done.** Investigation and procedure below. |
| 4. Physical hardware | A real DualSense / Xbox / Switch 2 controller. | **Partly done**: a PS5 (DualSense) pad works in the browser window. Xbox and Switch 2 not done. Checklist below. |

A passing level 1 or 2 says the mapping logic does what the specification and the binding table say. It says nothing about whether GLFW
reports a given real controller the way this code assumes. Those assumptions are listed under "Unverified hardware assumptions".

## Reconnaissance (state before Phase 7)

| Question | Answer |
|---|---|
| Existing controller code | None. No `gamepad`, `joystick`, `controller` or GLFW joystick use in `src/` (the word only appeared in docs). |
| Input architecture | Keyboard: `client/WikiKeys` (mod keys) and `ChromiumProofScreen.keyPressed` -> `Shortcuts.match` -> `runShortcut`. Mouse: `ChromiumProofScreen.mouseClicked/Released/Dragged/Scrolled/Moved`. Both are plain `Screen` input methods called by Minecraft. |
| Active browser surface | `mcef/ChromiumProofScreen` (in the game window, also as an overlay). The desktop (Swing) window path `DesktopShellWindow` is not wired to the game and is out of scope. |
| Frame hook | `WikiEvents.onFrame(RenderFrameEvent.Pre)`; this is where the controller layer is stepped. |
| Config pattern | `config/WikiConfig` (`ModConfigSpec`), labels and `.tooltip` keys in `en_us.json`, checked by `TooltipsSelfTest`. |
| Build/tests | `build.gradle` (Java 25); the CI-run pure tests are `tools/*SelfTest.java` through `tools/run-selftests.sh`. |

## Design

One pipeline, used by real and simulated input alike:

`GLFW gamepad state` (or `SimulatedPad`) -> `PadSnapshot` -> `PadMapper` -> `PadDispatcher` + `PadBindings` -> `PadTarget` -> `ChromiumProofScreen`

- **Logical action, physical position and printed label are separate.** `PadControl` is the logical input (the sheet's "Logical / Generic Input" column).
  `PadRawGamepad` maps GLFW's position-based slots to logical inputs. `PadProfile` holds what each platform *prints* on a control (the sheet's cells,
  verbatim, plus aliases such as the short `LS`/`RS` of the second sheet).
- **`PadMapper`** (pure, time passed in): press / release / repeat edges, radial dead zone with rescaling, trigger hysteresis (press 0.55, release 0.35),
  D-pad arbitration (opposites cancel, a diagonal fires only the first direction, the next is promoted on release), and a *latch*: a control that is held when
  input starts (window opened or focused, controller changed) is ignored until it is let go, so it cannot click by accident.
- **`PadBindings`** is the only table that says what a logical input does. No second implementation exists for any platform.
- **`ScreenPadTarget`** (game glue) calls the same public `Screen` methods the mouse and keyboard reach: `mouseMoved/Clicked/Released/Dragged/Scrolled`, `keyPressed/Released`.
  The window cannot tell a controller from a mouse, so nothing is handled twice. It acts only when a browser window is the current screen **and** the game window has OS focus.
- **`GlfwPadSource`** (game glue, the only code touching hardware) polls `glfwGetGamepadState`. Nothing is polled while no browser window is open.
- **`PadIdentity`** says which platform a pad is, with the evidence level: product id > vendor id > XInput driver > name > none (generic). A model is only named
  when the product id matched; a name match is reported as a guess.

## Mapping inventory (generated from the code; "Source" per binding below)

The sheet's "Typical Web / Game Action" column is generic wording ("Confirm", "Camera / aim"), not a browser operation. Each binding therefore records
where it comes from: **SHEET** (the sheet's wording says it directly), **DERIVED** (a browser operation chosen to fit the wording), **NONE** (nothing to bind).
Every one of the 24 logical inputs of the sheet appears; none is dropped. Changing a binding is one line in `PadBindings`.

| Logical input | DualSense | Xbox | Switch 2 | Browser operation | Source | Reached by gamepad API |
|---|---|---|---|---|---|---|
| Left Stick | Left Stick | Left Stick | Left Stick | Move the pointer | SHEET | yes |
| Left Stick Click | L3 | LS Click / L3 | L3 | Fast pointer (while held) | DERIVED | yes |
| Right Stick | Right Stick | Right Stick | Right Stick | Scroll the page | DERIVED | yes |
| Right Stick Click | R3 | RS Click / R3 | R3 | Reset zoom | DERIVED | yes |
| D-Pad Up | D-Pad ↑ | D-Pad ↑ | D-Pad ↑ | Scroll up | DERIVED | yes |
| D-Pad Down | D-Pad ↓ | D-Pad ↓ | D-Pad ↓ | Scroll down | DERIVED | yes |
| D-Pad Left | D-Pad ← | D-Pad ← | D-Pad ← | Back | DERIVED | yes |
| D-Pad Right | D-Pad → | D-Pad → | D-Pad → | Forward | DERIVED | yes |
| Primary / Confirm | × Cross | A | B | Left click | SHEET | yes |
| Cancel / Back | ○ Circle | B | A | Escape (cancel; minimizes when nothing is left) | SHEET | yes |
| Secondary | □ Square | X | Y | Right click | DERIVED | yes |
| Alternate | △ Triangle | Y | X | Middle click | DERIVED | yes |
| Left Shoulder | L1 | LB | L | Previous tab | DERIVED | yes |
| Left Trigger | L2 | LT | ZL | Zoom out | DERIVED | yes |
| Right Shoulder | R1 | RB | R | Next tab | DERIVED | yes |
| Right Trigger | R2 | RT | ZR | Zoom in | DERIVED | yes |
| Main Menu / Pause | Options | Menu | + | Show / hide the controls key map | DERIVED | yes |
| Secondary Menu / Back | Create | View | − | Focus the address bar | DERIVED | yes |
| System / Guide | PS | Xbox button | HOME | None | NONE | yes |
| Capture / Share | Create | Share | Capture | None | NONE | **no** |
| Touch Surface | Touchpad | — | Touchscreen / mouse-capable Joy-Con 2 | None | NONE | **no** |
| Mute | Mute button | — | — | None | NONE | **no** |
| GameChat | — | — | C | None | NONE | **no** |
| Joy-Con Side Buttons | — | — | SL / SR | None | NONE | **no** |

Platform coverage against the sheet (the tests check each cell verbatim): DualSense 22 inputs present / 2 absent per the sheet (GameChat, Joy-Con side buttons);
Xbox 20 / 4 (Touch Surface, Mute, GameChat, Joy-Con side buttons); Switch 2 23 / 1 (Mute); Generic 23 logical inputs plus the four face positions
(Face Bottom / Right / Left / Top), and none of the hardware-specific extras.

Inputs the **gamepad API cannot report** (bound to nothing, listed so they are not silently omitted): Capture / Share, Touch Surface (touchpad), Mute,
GameChat, Joy-Con SL/SR. The pipeline accepts them (the simulated pad can press them and they log as "ignored: no browser operation"), but GLFW has no
slot for them, so a physical press cannot reach the mod. System / Guide *is* reported by GLFW's layout (the Guide slot) but is bound to nothing, as the sheet says it is usually handled outside the game.

### Ambiguities in the specification, and what was decided

- The sheet names no browser operations (above). The binding table is a proposal; review it.
- **PS5 "Create" is listed twice** (Secondary Menu / Back and Capture / Share) although it is one physical button. The pad has one `Create`, resolved to Secondary Menu / Back (`PadProfile.canonical`); the test checks one press gives exactly one event.
- Sheet 2 omits the hardware-specific rows and abbreviates (`LS`, `RS`, `D-Pad`, `Menu`, `−`). They are aliases of the same logical inputs and are tested as such.
- Cells such as "LS Click / L3" are two spellings of one control; "Touchscreen / mouse-capable Joy-Con 2" is a description, not a label.
- "Xbox" / "Xbox button" and "Menu" / "View" / "Share" follow the sheet's cells; Xbox *Share* maps to Capture, *View* to Secondary Menu.

## Unverified hardware assumptions (these are the real risks)

1. GLFW reports buttons by **position** (A = bottom face button for every pad). On a Switch 2 pad the bottom button is printed **B**; if the driver / mapping reports by printed label instead, Primary and Cancel come out swapped. The setting `controllerSwapNintendoFace` exists for that; nothing here confirms which is true.
2. A Switch 2 Pro Controller or Joy-Con 2 may have **no gamepad mapping** in the GLFW version in use, in which case it is simply not seen as a gamepad (the diagnostics say so). `config/integratedntwiki/gamecontrollerdb.txt` (SDL mapping format) is loaded if present, to teach GLFW a device. Not tried.
3. The Switch 2 product ids (0x2069 Pro, 0x2066 / 0x2067 Joy-Con 2) come from memory of SDL's sources and were **not checked** against hardware or a primary source. A wrong id degrades identification to "vendor only" (the platform profile is still chosen by vendor, the model is not named) or "name".
4. DualSense *Create* is assumed to arrive in GLFW's Back slot, the touchpad click and Mute are not in the layout.
5. Xbox *Guide* availability depends on the driver (XInput's public API hides it).
6. Switch 2 triggers (ZL / ZR) are treated as analog 0..1 like the others; the Switch 2 hardware may report them as digital. A digital trigger just goes 0 -> 1, which the thresholds handle.
7. Moving the real cursor (`glfwSetCursorPos`) is skipped on Wayland, where the pointer still drives the window but the system cursor does not follow.

## Settings (Mods > IntegratedNTWiki > Config)

`controllerEnabled` (on; the master switch: off disables the whole controller layer, diagnostics included, and hides the controller section of the Alt+K controls list), `controllerDeadzone` (0.20), `controllerPointerSpeed` (900 GUI units/s), `controllerScrollSpeed` (14 notches/s),
`controllerSwapNintendoFace` (off), `controllerDiagnostics` (off). Thresholds and repeat timing are fixed at `PadSettings.defaults()`.

## Automated tests (level 1)

Run from the repository root: `bash tools/run-selftests.sh` (all suites) or compile and run one `tools/Phase7Pad*SelfTest.java` with the pure sources.
`tools/controller-spec/controller_controls.xlsx` is the specification; `python3 tools/controller-spec/gen_pad_spec.py` exports it to the CSV snapshots the tests read
and `--check` verifies they still match the workbook (needs `openpyxl`). A change to the workbook is a CSV diff and a failing test until the code follows.

- `Phase7PadSpecSelfTest`: **one section per platform**, each judged on its own column. For every row of the sheet: the platform's printed label resolves to the logical input
  (whole cell and each part), an input the sheet marks "—" is absent from the profile, and the control runs the operation the binding says through the real pipeline
  (the chord is looked up in the real `Shortcuts` table; a mouse button goes down and up exactly once; unbound inputs reach nothing and log as ignored); holding does not press again.
  Generic: logical names and the four face positions. Sheet 2: every platform's abbreviations resolve to the same logical input.
- `Phase7PadMapperSelfTest`: press/hold/release/repeat timing (first repeat after the delay, interval, no burst after a stall), dead zone (edge, continuity, rescale, cap at 1, drift),
  stick directions, trigger thresholds and hysteresis, D-pad arbitration, held-at-start latching, `reset`, `releaseAll`, multi-button combos.
- `Phase7PadDispatchSelfTest`: focus gating (no input without a browser window; the held mouse button is released once; no click on return), pointer and scroll directions and speed, the fast
  modifier, duplicate prevention (PS5 Create, D-pad diagonal, held shoulder), the same logical action from three platforms' different labels, controller identification with its evidence levels,
  the raw GLFW layout (including the Nintendo swap and trigger axis conversion), the diagnostics keyboard layout, the simulated pad's refusals, the log.

## Simulated end-to-end (level 2): the keyboard diagnostics

Turn on `controllerDiagnostics`, open the browser window (F9). The keyboard now plays the controller; typing into the page is off while it is on; Ctrl/Alt chords still work.

| Key | Simulated | Key | Simulated |
|---|---|---|---|
| Z X C V | Primary / Cancel / Secondary / Alternate | W A S D | Left stick |
| Q E | Left / Right shoulder | I J K L | Right stick |
| 1 2 | Left / Right trigger | Arrow keys | D-Pad |
| 3 4 | Left / Right stick click | Enter / Backspace / Home | Main menu / Secondary menu / System |
| Tab / T / M / G / B | Capture / Touch surface / Mute / GameChat / Joy-Con side | **H** (held) | half stick deflection / half trigger travel |
| **P** | next simulated controller type (DualSense, Xbox, Switch 2, Generic) | | |

The overlay shows: simulated type and what a real pad reports, context (browser window open / focused), stick and trigger values, what is held, the last key, and the last seven
events: kind, control as that platform prints it, raw value, browser operation, **ACCEPTED / IGNORED / BLOCKED** and why. A key whose control the selected type lacks is consumed and noted ("has no ...").
Unbound inputs show IGNORED, an input while no browser window is open is BLOCKED (nothing is sent). This is the **same** `PadService` a real controller feeds. Not run in game yet.

## Virtual gamepads on Windows (level 3): investigation

Status: **researched, not set up or run.** Nothing below was installed or exercised by the author. The ViGEmBus facts were checked against its README; the other rows are general knowledge and were **not** checked.

| Tool | What it does | Can validate | Cannot validate |
|---|---|---|---|
| **ViGEmBus + a client library** (e.g. the Python `vgamepad` package) | A kernel driver that creates a virtual **Xbox 360** or **DualShock 4** USB gamepad that Windows and games see as real. ViGEmBus's README states the project is **retired** (repository archived Nov 2023); it still works where installed but is unmaintained. | That GLFW enumerates a pad, that button/axis slots arrive where `PadRawGamepad` expects, deflections, triggers, hot-plug, the whole real path `GlfwPadSource` -> game. A virtual DS4 exercises the PlayStation-vendor identification path *as a DualShock 4*. | **Not a DualSense, not a Switch 2 pad.** DualSense-only inputs (Create, touchpad click, Mute), Switch 2 identification and its label-vs-position question cannot be tested this way. A virtual Xbox pad says nothing about either. |
| **DS4Windows** / **Steam Input** | Translate a real controller into a virtual Xbox 360 / DS4 (Steam can also expose its own virtual pad). Useful to *drive* the virtual device from something. | Confirms the Xbox-360 path works with a pad you own. | They hide the original device: the game sees the emulation, so they cannot prove how a real DualSense or Switch 2 pad is seen *without* them. |
| **vJoy** (DirectInput) | Generic virtual joysticks. | Only if a GLFW gamepad mapping exists for it (add via `gamecontrollerdb.txt`); it tests the mapping file, not a real layout. | Everything platform-specific. |
| **SDL virtual joystick API** | Virtual devices inside an SDL application. | Nothing here: this mod and Minecraft read GLFW, which does not see SDL's virtual devices. | |

Suggested procedure (for whoever sets it up; never a build or runtime dependency): install the driver, create a virtual Xbox 360 pad from a script (`vgamepad`), start Minecraft with
`controllerEnabled` on, open the browser (F9), then sweep each button and stick with a small script while watching the page and the diagnostics overlay's "real pad" line. Record the GLFW
name and GUID the log prints at "Controller connected". A virtual Xbox 360 pad should identify as Xbox (XInput driver or Microsoft vendor id). No sweep script is shipped: it could not be run
here, and an untested script would only look like evidence.

## Physical hardware checklist (level 4): DualSense tested (works well, per-item results not recorded); Xbox, Switch 2 and unknown pad open

For each of DualSense, Xbox, Switch 2 (and one unknown pad) record: the log line "Controller connected: '<name>' -> ..." (name, GUID-derived ids, identification basis);
then, in the browser window, press every control the sheet lists for that pad and note the diagnostics line; check specifically (a) Cross/A/B presses a **left click** on every pad,
(b) Circle/B/A closes an open find bar / panel first, and only then minimizes the window, (c) stick centre drift stays still, (d) triggers zoom, (e) a button held while opening the window does nothing until released, (f) unplugging mid-click releases the mouse button, (g) Create/View/− focuses the address bar,
(h) keyboard and mouse still work at the same time, (i) pointer on a high-DPI / GUI-scale > 1 screen reaches all four corners. Unreachable inputs (Capture, touchpad, Mute, GameChat, SL/SR) should produce **no** diagnostics line from a physical press; if one does, the assumption in the table above was wrong.

## Known limitations

- Run in game only with a PS5 (DualSense) controller on NeoForge 26.2 (worked well). The glue (`ScreenPadTarget`, `GlfwPadSource`, `PadRuntime`, `PadDiagnostics`) was first compiled against stand-ins; it now builds in Gradle.
- No text entry by controller (no on-screen keyboard); the address bar cannot be typed into with a pad.
- Double-click and text selection by drag are driven as plain clicks/drags; no double-click flag is sent.
- The desktop (Swing) window is not controllable by a pad (out of scope, unwired).
- The controller section of the Alt+K controls list is read-only (no tooltips, no rebinding); bindings are fixed in `PadBindings`.
- One controller at a time (the first gamepad GLFW lists, until it disconnects); no rumble, motion, touchpad, LEDs, battery.
- Thresholds, repeat timings and the fast-pointer factor are not configurable.

## Other targets

Ported in source. These ports were written without Gradle, Minecraft, Fabric or Forge jars in the authoring environment; they now build with Gradle and all targets have been tested in game. Controller testing itself was done with one PS5 pad only, on NeoForge 26.2, so the controller is unverified on every other target and Xbox and Switch 2 behaviour is unverified everywhere.

| Target | Controller input | Diagnostics (keyboard simulation + overlay) | How |
|---|---|---|---|
| NeoForge 26.1.2 | GLFW, shared classes unchanged | same as 26.2 | `common-26.1.2/staging.gradle`: `.gui.screen()` seam count 7 -> 10 (the new `ScreenPadTarget` uses it) |
| Fabric 26.2 / 26.1.2 | GLFW, shared classes | `EventBridge`: `allowKeyPress` + new `allowKeyRelease` + `afterExtract` | key-release signature read from Fabric API 26.1 `ScreenKeyboardEvents` (`allowKeyRelease(Screen, KeyEvent)`) |
| NeoForge 1.21.1, Forge/Fabric 1.20.1, Fabric 1.21.1 | GLFW (LWJGL 3.3.x) | loader bridges call `PadDiagnostics.key/render` | replaced `ScreenPadTarget` over the compat `KeyEvent`/`MouseButtonEvent` (`common-1.20.1/.../ScreenPadTarget.java`, also staged by 1.21.1); seam counts updated |
| Cleanroom 1.12.2 | **SDL 3** (`org.lwjgl.sdl.SDLGamepad`), by reflection, so a runtime without it simply has no pad | `WikiEvents`: `KeyboardInputEvent.Pre` (press and release) + `DrawScreenEvent.Post` | `GlfwPadSource` replaced by an SDL reader; `ScreenPadTarget` replaced by an LWJGL 2 version; 4 seam counts |
| Forge 1.7.10 | **only with the lwjgl3ify mod**: the same SDL 3 reader as Cleanroom (plain LWJGL 2 `Controllers` has no standard layout or identity, and lwjgl3ify's `Controllers` is an empty stub) | per-frame key polling (the key also reaches the page: no GUI key event to cancel) + overlay | `GlfwPadSource` and `ScreenPadTarget` staged from `common-1.12.2`; without lwjgl3ify the reader reports "no SDL 3" and stays inert |

SDL 3 facts used by `PadRawSdl` / `PadIdentity.identifySdl` (button/axis ids, trigger range 0..32767, face buttons by position, `MISC1` = Xbox Share / PS5 mic / Switch Pro capture,
`TOUCHPAD`) come from SDL's documentation; the LWJGL method signatures were read from the LWJGL 3 javadoc (`SDLGamepad`, `SDLInit`). Read in the Cleanroom and LWJGLY sources: Cleanroom's window code uses `org.lwjgl.sdl.*`, starts the gamepad subsystem on first use of its own `SDL.gamepads()`,
`Mouse.setCursorPosition` is `SDL_WarpMouseInWindow` and `Display.isActive` is window focus. Still unverified: that a mod's class loader sees `org.lwjgl.sdl`
(otherwise there is no pad, not a crash), and all real-device behaviour.

## Launcher button (added 2026-10-28; revised: see "Launcher chord" below)

The Secondary Menu button (PlayStation Create / "Share", Xbox View, Switch −) is also a launcher (`shell/PadLauncher`, `PadRuntime`, `ScreenPadTarget.launch` on every target family):
outside the browser window (in game or over any menu, game window focused) a tap opens the browser window like F9 and holding it 1 s opens the desktop window like the
desktop-window key, at the 1 s mark without waiting for the release. Inside the browser window the tap keeps its binding (focus the address bar) and the 1 s hold moves the
window to the desktop. A button already down when the launcher starts listening (window opened/closed, focus regained) is ignored until released. To make this possible
the pad is now read outside the browser window too, but only that one button is used there. With Controlify installed, Controlify's own default bindings also use this
button (change perspective in game, virtual-mouse toggle in menus): both happen unless the player rebinds one of them in Controlify. Tests: `tools/Phase7PadLauncherSelfTest`
(10 checks). Not run in game; the 1.20.1 / 1.21.1 / 1.12.2 / 1.7.10 copies of `ScreenPadTarget` got the same two methods but were only checked for seam counts.

## Controller layout in the Controls menu, wiki lookup chord (added 2026-10-28)

- **Wiki lookup:** launcher button + lookup button together (default Create/Share + Options; Xbox View + Menu, Switch − and +; either one first) does what H
  does: looks up what is hovered in a menu or aimed at in game, and with nothing there opens the wiki home page. That press then neither taps nor holds.
  `PadLauncher` raises it, `PadRuntime` flags it, `WikiEvents.onTick` runs it (root, Cleanroom 1.12.2, Forge 1.7.10). Inside the browser window the chord does nothing.
- **Rebinding:** every controller row of the Controls menu with an operation, plus the two launcher rows, is rebindable in both menus (in-game browser window,
  `mcef/ChromiumProofScreen`; desktop window, `DesktopShellWindow` through `DesktopHost.capturePad`). Click the row, then press the controller button:
  `PadCapture` takes the next new press (the press that clicked the row must be released first), `PadLayout.assign` moves the operation there by a swap (what was
  on that button takes the old one, so nothing is ever lost or doubled; pointer and scroll stay on sticks). Esc puts the row back to its default, any other key cancels.
  While a capture runs nothing reaches the browser window. Saved in the `controllerBindings` config value as `slot=CONTROL` pairs (only the differences);
  `PadBindings.of` stays the specified default table (the spec tests check it), the dispatcher and repeat timing read `PadBindings.current` (the player's layout).
- **Limits:** a capture from the desktop window reads the controller while Minecraft is not focused; with Controlify installed Controlify reports an empty
  controller then (its out-of-focus rule), so use the in-game menu there. Not run in game. Tests: `tools/Phase7PadLayoutSelfTest` (74 checks), launcher, dispatch, tooltip tests updated.
  Forge 1.20.1 seam `ModConfigSpec` 44 -> 45 (the new setting).

## Coexistence with other controller mods (NeoForge 26.2; status: source-audited and model-tested, NOT run with Controlify)

**Question.** Does this mod's controller pointer conflict with Controlify or other mods that read controllers or manage input, and what is the right fix?

### Audit of this mod (traced through the code)

- Hardware: `GlfwPadSource` polls GLFW's gamepad state once per rendered frame (`WikiEvents.onFrame` -> `PadRuntime.frame`), and only while `ScreenPadTarget.ready()` (a `ChromiumProofScreen` is the current screen and the game window is focused). No GLFW callbacks, no mixins (the 26.2 NeoForge build has none), no events cancelled.
- Delivery: `PadMapper` -> `PadDispatcher` -> `ScreenPadTarget` calls the screen's own public `mouseMoved / mouseClicked / mouseReleased / mouseDragged / mouseScrolled / keyPressed / keyReleased` directly. Nothing goes through `MouseHandler` or `KeyboardHandler`, so a controller press is not seen by other mods' input hooks and is not dispatched twice by Minecraft.
- The one side effect visible to everyone: the pointer also moves the system cursor with `glfwSetCursorPos`, so hover and the visible cursor agree. GLFW turns that into an ordinary cursor-move callback (GLFW 3.4 `win32_window.c`: `SetCursorPos` -> `WM_MOUSEMOVE` -> `_glfwInputCursorPos`, which fires whenever the position differs; only the captured mode `GLFW_CURSOR_DISABLED` is exempt). `MouseHandler.onMove` then also sends `mouseMoved` to the screen at the same position (harmless; `ScreenPadTarget` recognises the position as its own).
- The pointer follows the real cursor whenever it moved for another reason ("the player moved the mouse"): before this change any such position was adopted, including one outside the window.
- The browser screen itself (`ChromiumProofScreen`, MCEF) is input-agnostic: it reacts to whatever reaches the standard `Screen` methods, physical or synthetic. Two places read the hardware directly: `ctrlDown()` / `BrowserInput.heldFlags()` (keyboard modifiers via `glfwGetKey`) and `keepAutoscrollSane` (`glfwGetMouseButton`, `GLFW_HOVERED`); neither is affected by controller mods.
- `MCEFBrowser.setCursor` (MCEF) set the cursor mode to `GLFW_CURSOR_NORMAL` on every page cursor change.

### Controlify (read in isXander/Controlify: branch `port/26.2` 3.0.1 and `main` 3.5.3 = the current 26.2 release; the APIs used below are identical in both)

Verified in the source:
- It reads controllers itself (SDL 3) and keeps an input mode: `KEYBOARD_MOUSE`, `CONTROLLER` or `MIXED`. On 26.2 (`< 26.3`) it wraps Minecraft's GLFW cursor-pos / button / scroll callbacks (`MouseHandlerMixin.wrapMouseEvents`): **any** cursor-move callback switches it to `KEYBOARD_MOUSE` unless it is in `MIXED`, where the cursor is only shown for 2 s.
- Controller input while in `KEYBOARD_MOUSE` switches back to `CONTROLLER` and skips that tick. Every switch hides or shows the cursor (`GLFW_CURSOR_HIDDEN`) and, when hiding, parks it with `MouseHandler.onMove(-50, -50)` to clear hover states. More than 100 switches less than 20 s apart make it disable the controller with a "faulty input" toast (checked on the next tick without a switch).
- On a screen in controller mode it calls the screen's `ScreenProcessor.onControllerUpdate` every tick. The default processor does focus navigation, sends **Enter** (`keyPressed(KEY_RETURN)`) on its "GUI press" button (A) and calls `onClose()` on "GUI back" (B). Its virtual mouse (off by default except on container screens, toggleable per screen) captures the cursor (`GLFW_CURSOR_DISABLED`), draws its own pointer and drives the screen through `MouseHandler.onMove/onButton/onScroll`, i.e. through the normal input path.
- Supported integration points: `ControlifyEntrypoint` found through `ServiceLoader` on NeoForge (`META-INF/services/...`), `ScreenProcessorProvider.registerProvider(screenClass, factory)` (documented "Screen Operation API"), `ScreenProcessor#virtualMouseBehaviour`, `ControlifyApi.currentInputMode/setInputMode`. Controlify's own key-binding screen keeps Controlify out by overriding `onControllerUpdate` with a no-op.

Conflicts this produces with this mod, both installed, controller support on (from the code above; not reproduced in game):
1. **Mode flipping (the real defect).** Each frame the stick moves, our cursor move reaches Controlify as a mouse movement -> `KEYBOARD_MOUSE`; its next tick sees controller input -> `CONTROLLER`, hides the cursor and parks it at -50, -50. The cursor flickers, our pointer adopted the parked position (jumped to the corner), and after about 5 s of stick movement Controlify disables the controller.
2. **Double handling.** A press of A clicks (this mod) and sends Enter to the page (Controlify); B does this mod's action and closes the window (Controlify); toggling Controlify's virtual mouse adds a second pointer.
3. With this mod's controller support off and Controlify's virtual mouse on the window, MCEF's forced `GLFW_CURSOR_NORMAL` would release Controlify's captured cursor; the release returns the cursor to its saved position, which arrives as a mouse movement and switches Controlify to mouse mode.
4. Theoretical, not verifiable here: both mods open the same device (SDL / GLFW). Reading in parallel is normal for XInput; whether SDL's HIDAPI driver for PlayStation pads changes what GLFW reads on some systems is unknown.

Other controller mods: none other was inspected for 26.2 NeoForge. The generic parts below (parked cursor ignored, captured cursor left alone, MCEF no longer forcing the cursor mode) apply to any of them; deciding who owns the window needs an integration or the player's setting.

### Options considered

| Option | Verdict |
|---|---|
| Setting "mouse movement handling" (stop moving the system cursor) | Rejected as a setting. It is the cause of conflict 1, but switching it off leaves the player with no visible pointer (nothing draws one) and stale shell hover, i.e. the Wayland limitation for everyone. The conflict is removed at its source instead (Controlify kept in mixed mode while we move the cursor), and the move is skipped automatically where it is wrong (cursor captured by someone else). |
| Setting "external input acceptance" | Rejected. Synthetic input reaches the window through `MouseHandler.onMove/onButton/onScroll` with the real window handle, exactly like a physical mouse; Minecraft carries no source tag, so it cannot be told apart without stack inspection. Rejecting it would also break the path that lets Controlify drive the window. Nothing in this mod injects input that would need filtering. |
| Input-source separation | Not possible for mouse events (above). Already true for this mod's own controller input: it never goes through `MouseHandler`. |
| Non-invasive handling | Kept: no events cancelled or replaced, no mixins, screen methods called directly. |
| Optional Controlify integration | **Chosen**, through Controlify's documented APIs only; necessary because only Controlify can be told to stay out of a screen. |
| Automatic conflict avoidance | Partly: owner chosen by the existing master switch; parked/captured cursor detected automatically. Detecting "some other controller mod is reading the pad" in general is not reliable. |

### Chosen design

- **One owner for the browser window**, decided by the existing `controllerEnabled` (no new setting: the switch already means "this mod reads the controller"):
  - on (default): `BrowserScreenProcessor` makes Controlify's per-tick processing a no-op on `ChromiumProofScreen` and disables its virtual mouse there (no Enter, no close, no second pointer). Before every cursor move, `ControlifyIntegration` switches Controlify to `MIXED` (`ControlifyApi.setInputMode`), where a mouse movement shows the cursor instead of switching modes; when this mod stops driving the window (closed, unfocused, switched off, failed) the mode it found is put back, and only if Controlify is still in `MIXED`.
  - off: the processor runs Controlify's normal behaviour with the virtual mouse forced on (`VirtualMouseBehaviour.ENABLED`), the only Controlify mode that can work a web page.
- **One reader per device** (added after the first in-game test, 2026-10-28: with Controlify installed the browser window did not react to a DualSense at all; the log shows Controlify opening it through SDL's HIDAPI driver, which switches a DualSense to its extended reports, after which GLFW's DirectInput path, used for PlayStation pads, plausibly sees no input; Controlify stood aside as designed, so nothing drove the window). While Controlify has a controller in use, `ControlifyIntegration.read` hands this mod Controlify's raw state of that controller (`ControllerEntity.input().rawStateNow()`, before Controlify's dead zones), converted to SDL's layout and through the existing `PadRawSdl` path; GLFW is read only when Controlify has none. Controlify updates that state per tick (20 Hz), so button edges can be up to 50 ms later than with GLFW.
- **Generic, no integration needed** (`ScreenPadTarget`, `PointerSync`): a cursor outside the window (parked) is never adopted as the pointer position (with no pointer yet, start in the middle); the system cursor is not moved while it is captured (`GLFW_CURSOR_DISABLED`), since `glfwSetCursorPos` then rewrites the capturing component's own position.
- **MCEF** (`MCEFBrowser.setCursor`, submodule): the cursor mode is changed only to hide the cursor for a page (`cursor: none`) and to undo exactly that, never forced to normal on every cursor change.
- Shared code only knows `shell/PadCoexistence` (a `Peer` with `beforeSyntheticPointer()` / `released()`, plus the pure `ModeSwitch` decision). The Controlify classes live in `src/controlify/java` (+ the service file in `src/controlify/resources`), added to the source set by the root `build.gradle` only, so no other target compiles or ships them; the dependency is `compileOnly` (`dev.isxander:controlify:3.5.3+mc26.2:neoforge-slim@jar` from `maven.isxander.dev/releases`). Without Controlify the service file is never read. If Controlify is installed but did not load the integration, `WikiEvents` logs a warning on the first tick.
- Effect on other targets (shared code, unavoidable without forking it): NeoForge/Fabric 26.1.2 stage this `ScreenPadTarget`, so they get the parked-cursor and captured-cursor rules too; every target compiles the two new pure `shell` classes, and the targets that stage `PadRuntime` / `WikiEvents` / `WikiConfig` get those edits (no peer is ever registered there, the Controlify warning checks that the integration class exists in the jar). All targets get the MCEF `setCursor` change. No staging seam count changed.
- A change of `controllerEnabled` while the window is open applies to the processor immediately; Controlify only switches its virtual mouse on or off when the screen or the input mode changes, so the virtual mouse appears at the next opening of the window (or the next input-mode change).

### Verification levels

| Level | What |
|---|---|
| Build-verified | **No.** No Gradle / Minecraft / NeoForge in the authoring environment. `ScreenPadTarget` and the two Controlify classes were compiled with `javac` against stubs (Controlify stubs copied from `javap` of the published `controlify-3.5.3+mc26.2-neoforge-slim.jar`); `PadRuntime` / `WikiEvents` / `WikiConfig` edits not compiled. Seam counts of all staged targets checked unchanged by script. |
| Automated-test-verified | `tools/Phase7PadCoexistenceSelfTest` (35 checks): `PointerSync` rules, `ModeSwitch` (switch, restore, never touching a mode the player set), the peer hand-off, and a frame-by-frame simulation against a model of Controlify written from its source: without the integration the model flips modes > 100 times in 10 s and disables the controller, the old pointer rule jumps to the parked position; with it, at most 2 mode changes, no jump, cursor visible, mode restored on release. All 26 suites in `tools/run-selftests.sh` pass. |
| Source-code-audited | Everything in "Audit" and "Controlify" above. |
| Runtime-tested with Controlify | **No.** |
| Runtime-tested with other controller mods | **No.** |

### In-game checklist (needs a real instance, a controller, Controlify 3.5.x for 26.2)

1. No Controlify: browser window with mouse, keyboard, controller; pointer starts at the mouse, mouse movement takes the pointer back, hand / I-beam cursors still change (MCEF change), a page with `cursor: none` hides and restores the cursor.
2. Controlify installed, controller support on: open with F9 from the game and from a menu; move the stick for 30 s: no cursor flicker, pointer never jumps to the top-left corner, no "faulty input" toast; A clicks once (no Enter in a focused text field), B does not close the window, Controlify's virtual-mouse toggle shows its "unavailable" toast. Close the window: Controlify's in-game controller works as before (mode put back).
3. Controlify installed, controller support off: reopen the window: Controlify's virtual mouse appears and clicks, scrolls, hovers links; hovering a link does not release its pointer or make the system cursor appear.
4. Switch between mouse and controller repeatedly in the window, in both settings; open/close/reopen; alt-tab while the stick moves.
5. The log has "Controlify integration active: ..." (with verbose logging) and no "did not load this mod's Controlify integration" warning. If that warning appears, the service registration was not found by NeoForge's module loader: report it.

---

# Phase 8: browser functionality audit (status: audited by reading the code; gaps fixed; later confirmed in game, see the follow-up sections; tested on all targets)

> **Update (1.2.0):** "not built / never run" statements in this file describe the original authoring sandbox only. The two in-game follow-ups below record what passed. Corrections since: (1) **Cookies:** the Chromium login already persisted across restarts of the same game instance (owner, 2026-10-28). A session-cookie change made on a misread bug report (commit 24ee22c) was reverted; logging in automatically from the cookie file in the user's data folder is a separate to-do. (2) **Tabs:** `maxTabs` goes up to 48 (default 24) with compact tabs and an all-tabs list button. (3) **Windows:** resizing works from every edge and corner.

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
**NC at the time; see the cookie note in the update at the top.** `CefUtil` sets a persistent `cache_path`; all tabs share the one Chromium profile (as tabs in one Chrome window do), so cookies, localStorage, IndexedDB and the HTTP cache are Chromium's own and survive navigation, tabs and restarts. There is no Minecraft-side storage. Isolation from the user's real browser is by construction (separate profile directory). `WikiCookies` belongs to the legacy H-key screen, not this browser. G.

### Error pages
**PC, completed**. Before: no `onLoadError` handler (Chromium's own error page would show, and its look and retry link are outside the shell). Now `BrowserSession` records a main-frame load failure on the tab (cleared when the next load starts) and the screen draws "This page can't be loaded", Chromium's error text and the address over the page area; F5 / reload retries. Cancelled loads (`ERR_ABORTED`) and loads our own URL policy blocked (`ERR_BLOCKED_BY_CLIENT`) are not reported. No new networking, no `data:` page (which `WikiUrls` forbids), no URL-policy change. The client cannot crash on it (plain state + drawing). Files: `BrowserSession`, `BrowserTab`, `ChromiumProofScreen`, lang. G. Limit: sub-resource failures (e.g. one image) are not an error page, as in Chrome.

### URL restrictions / NTM / rendering
Not touched: `WikiUrls`, `WikiBrowserSecurity`, `client/*`, `wiki/*`, `BrowserInput`, `MCEFBrowser`, rendering. New "open in new tab" menu items go through `isTopLevelAllowed` and `session.openTab` (which uses `MCEF.createBrowser`, which refuses non-wiki URLs).

## Files changed
`shell/BrowserSession.java`, `shell/BrowserTab.java`, `mcef/BrowserContextMenu.java`, `mcef/ChromiumProofScreen.java`, `resources/.../lang/en_us.json`, Phase 8 (in this file).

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

Status: **implemented and tested in game** (items 1-3, 5, 6 passed in the first test; item 4, the tab menu, failed and was fixed, see the follow-up below; the tab menu fix was not recorded as re-run in this file). The "Verified" lists below describe what was checked in the authoring sandbox, before any game run.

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
New: `mcef/ClipboardBridge`, `mcef/PageQuery`, `shell/PageKeys`, `tools/Phase8SelfTest`. Changed: `mcef/ChromiumProofScreen`, `shell/BrowserSession`, `shell/BrowserTab`, `resources/.../lang/en_us.json` (the copy under `src/main/resources`; the stale one under `src/main/java/resources` was left alone), Phase 8 (in this file). Not touched: `jcef_commit`, `WikiUrls`, `WikiBrowserSecurity`, `BrowserInput`, `MCEFBrowser`, rendering, `client/*`, `wiki/*`.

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
- **Tab menu closed and the page menu opened (item 4):** real bug. Chromium opens its context menu on the right button's *release*, and releases are always forwarded to the page (so buttons never stick). The release of the right-click made on the tab reached Chromium, which asked for a page menu that replaced the tab menu. Fix: the right-click that opens a tab menu marks its release as swallowed (`swallowRightRelease`), and `pollContextMenu` ignores page-menu requests while a tab menu is open. Files: `ChromiumProofScreen`. (Re-run result not recorded here; the tab context menu has shipped since 1.1.0.)

---

**Status: shipped in 1.1.0 (Ctrl+D adds a marker, Ctrl+Shift+O lists, renames and deletes them) and tested in game on all targets. The "NOT verified (could not be, here)" list in section 7 describes the original authoring sandbox only.**

> **Integration note (merged into the Phase 9 code base).** This file describes Phase 8.5 as first written. The markers were
> later ported onto the current project (Phase 9 and after) rather than the other way round: the marker code was added to
> the *current* `ChromiumProofScreen`, `BrowserSession`, `ShellLayout`, `Shortcuts`, `WikiConfig`, etc., and nothing of
> Phase 9 was replaced. Kept from Phase 9: `SearchMode` + the four per-mode ranges in `WikiConfig`, `BrowserSession.showAddress`,
> `ChromiumProofScreen.open(minecraft, parent, url, message)` / `openMessage`, and `ensureFirstTab`'s `pending.isEmpty()` check.
> Marker keys are `Ctrl+D` / `Ctrl+Shift+O`, in the screen-level `Shortcuts` table only; the H / Ctrl+H / Alt+H / Ctrl+Alt+H
> world keybinds are unrelated and untouched. The statement "Nothing of Phase 9 was started" below no longer applies.

# PHASE 8.5 — Wiki browser marker system

A **marker** is a saved place inside a wiki page: the page address plus *where in the page*, with a name. Markers
belong to the saved place, never to the tab that made them. This phase adds creating, listing, going to, renaming and
deleting markers to the integrated browser. Nothing of Phase 9 was started; NTM integration/search code was not touched.

Read "What was and was not verified" before trusting any claim below: the game, NeoForge and Gradle were not available
where this was written.

---

## 1. Reconnaissance (what was found before changing anything)

How the browser is built, from reading the Phase 8 source:

| Question | Finding |
|---|---|
| How are pages rendered? | Chromium (CEF, `mcef/MCEFBrowser`) renders **off-screen** to a texture. The page is real HTML in a real browser engine; the shell around it is drawn by Minecraft. |
| Shell vs page content | `shell/ShellLayout` (pure geometry: tab bar, toolbar, content, overlay rects, hit-testing) and `mcef/ChromiumProofScreen` (draws the shell, routes input). The page area is `ShellLayout.content()`. |
| Tab state | `shell/BrowserTab` (one `MCEFBrowser` + address, title, load/error state, zoom, pin). `shell/BrowserSession` owns the tabs and survives the screen being closed (minimize). |
| Navigation / history | Chromium's own history per tab (`canGoBack/Forward`, `loadURL`). There is no second history layer. |
| URL / location representation | Plain `String` addresses, validated by `browser/WikiUrls` (`isTopLevelAllowed`). Only `nucleartech.wiki` pages open top-level. |
| Mouse and context menus | Screen-level `mouseClicked/Released/Scrolled`; the shell hit-tests first, then forwards page clicks to Chromium. The **page** context menu is Chromium's request turned into a shell-drawn menu (`BrowserContextMenu` + `pollContextMenu`); the **tab** menu is built directly by the shell (`openTabMenu`). Both use one `MenuItem` list + `showMenu`. |
| Selection / page interaction | Chromium handles it; the shell asks the page questions through `mcef/PageQuery` (run JavaScript, get a string back), already used by the clipboard bridge. |
| Browser-specific persistent state | Only the NeoForge client config (`config/WikiConfig`). It already holds browser state: `shellScale` is written with `set(...)` + `save()`, and `mappedObjects` is a list of strings. `FaviconStore` is an in-memory cache, not persistence. |
| Existing bookmark / marker / anchor / favourite code | **None.** Searched for bookmark, marker, favourite, anchor, scroll position and saved page: the only hits were unrelated (`TextField` caret anchor, wheel-scroll code). Nothing existed to reuse or complete; the closest reusable pieces were the overlay + context-menu infrastructure, `TextField`, `PageQuery` and the config list pattern. |

What this implied:

* **Position cannot come from Minecraft-side coordinates.** The shell only knows pixels of a texture; those change with
  GUI scale, shell scale and page zoom and say nothing about the content. The page itself knows what is on it, so
  positions are read **from inside the page** (see 4).
* **Persistence goes into the existing config**, with the same `set` + `save` the shell scale uses.
* **UI reuses the shell's own overlay and menu machinery**, not a new interface.

---

## 2. Architecture

```
shell/ (pure, unit-tested)                 config/ + mcef/ + shell/ (game side)
  Marker           data model                MarkerStorage    config-backed store (WikiConfig.MARKERS)
  MarkerCodec      one marker <-> one line   BrowserTab       holds only a transient "restore when loaded" note
  MarkerNames      default / unique names    BrowserSession   openMarker(), Chromium load callbacks
  MarkerStore      list + rules + backend    PageQuery        (made public, + longer timeout) page <-> Java
  MarkerScripts    JS that runs in the page  ChromiumProofScreen  button, panel, menus, keys
  MarkerNavigation load/restore decisions    ShellLayout / Shortcuts / Icons  geometry, Ctrl+D, glyph
```

* `MarkerStore` is the single source of truth. It never knows about tabs, so closing/switching/duplicating tabs cannot
  change a marker. The screen only displays what the store holds.
* A tab only ever holds `BrowserTab.pendingMarker` — a short-lived "when the page you are loading finishes, scroll to this
  place" note — never the marker.

### Marker data

```
Marker(id, name, url, created, position)
Position(anchor, heading, text, sectionOffset, blockOffset, ratio, scrollY)
```

* `url` — canonical address, **without** `#fragment`; must pass `WikiUrls.isTopLevelAllowed`.
* `name` — up to 80 characters; default is `Article > Section` (article from `/wiki/Title` or `?title=`, so no site suffix).
* `position` — see 4.

### Persistence

`WikiConfig.MARKERS` is a list-of-strings config entry (`markers` in the client config TOML); one line per marker:

```
v=1&i=<id>&n=<name>&u=<url>&c=<time>&a=<anchor>&h=<heading>&t=<text>&so=..&bo=..&r=..&y=..
```

Every value is percent-encoded UTF-8 → the line is plain ASCII, no quotes/backslashes/newlines (safe in TOML). Every
change (add, rename, delete) is written immediately (`set` + `save`). Nothing about markers lives in GUI/tab state.

Reading is forgiving (`MarkerCodec.decode`): unknown keys are ignored (forward compatible), optional fields default,
numbers are clamped, text is cleaned/length-limited, and a line is **skipped** (never fatal) if it has no version-1
marker or its address is not one the browser may open (so a hand-edited entry can never make the browser load anything
else). The config validator accepts *any* string on purpose: as far as I know NeoForge corrects a list that fails validation back to
its default as a whole (not verified here), which would let one damaged line wipe every marker.

Safety rules in `MarkerStore`: nothing is ever written until the config has been read successfully (an unreadable config
is never overwritten with an almost-empty list); a failed write keeps the marker for the session and tells the user.
Limit: 200 markers.

---

## 3. UI (reuses the existing shell)

| Where | What |
|---|---|
| Toolbar | A **marker button** (flag glyph) left of the zoom button. A gold underline shows while the current page has markers (like Chrome's star) or the panel is open. The title area shrank by one button (still >100px at the minimum window size). |
| Marker panel | Drops from the toolbar's right end over the page, like the zoom menu. Header "Markers (n)" + **+** (add at the top of the view). One row per marker: click = go to it, Ctrl+click / middle-click = new tab, **✕** = delete, mouse wheel scrolls (max 8 rows). Markers of the current page come first (top to bottom, gold edge), then the rest. |
| Row menu | Right-click a row: Go to marker / Open in new tab / Rename / Delete marker (same menu machinery as the tab menu). |
| Page menu | New entry **Add marker here** (not on editable fields): marks the block that was right-clicked. |
| Keys | **Ctrl+D** adds a marker at the top of the view; **Ctrl+Shift+O** shows the panel (Chrome's bookmark shortcuts), via the existing `Shortcuts` table. |
| Naming | After adding, the panel opens with the new marker's name in an inline field (Enter keeps/commits, Esc keeps the default; clicking away commits). Rename uses the same field. |
| Messages | Status line (existing); good news in normal text colour, problems in the existing error colour. |
| Strings | `en_us.json`: `integratedntwiki.menu.*`, `.markers.*`, `.marker.*`, `.configuration.markers`. |

The panel is global (markers are), but belongs to the tab it was opened on: switching or closing tabs closes it, as the zoom
menu does. A name being typed is committed, not lost.

---

## 4. Position representation

Read from inside the page (`MarkerScripts`, run through `PageQuery`). Nothing is an absolute screen coordinate; offsets are
CSS pixels, so they do not depend on page zoom, GUI scale or device scale.

1. **Section**: id of the nearest *heading with an id* above the place (MediaWiki gives every section one; both the modern
   `div.mw-heading > h2#id` and the old `h2 > span.mw-headline#id` markup work) + distance below it.
2. **Text block**: the paragraph / list item / table cell / ... at the place — its first 120 characters + distance below its top.
3. **Scroll ratio**: last resort.

Only the main content (`#content` and equivalents) is searched, never the sidebar/sticky TOC/header. The page's
`scroll-padding-top` (sticky header) is honoured so the marked line is not hidden under it.

**Restoring** reports how well it did:

| Result | Meaning | User sees |
|---|---|---|
| exact | block found inside its section | nothing |
| text | block found, its section id is gone | "closest position" notice |
| section | block text changed, section still there | notice |
| approx | only the scroll ratio is left | notice |
| (none) | script failed / timed out | "could not find the position" |

A restore also watches for late layout changes (images, fonts, scripts) for 3 s and re-applies the position, and stops the
moment the user scrolls, clicks or types. Scrolling is instant even if the page's CSS asks for smooth scrolling.

"Add marker here" works without any coordinate arithmetic: a small listener injected at page load records which element was
right-clicked (it never changes or cancels the event); the add action asks the page to describe that block. If nothing fresh
was recorded (or the click was outside the article) the top of the view is used.

---

## 5. Navigation behaviour

`BrowserSession.openMarker`:

* **Current tab, different page**: ordinary `loadURL` (the tab's history gets an entry; Back returns). When that page has
  finished loading, its position is restored.
* **Current tab already on that page**: nothing is reloaded; only the position is restored (no history entry).
* **New tab**: opens it (switched to) and restores when it has loaded.
* **Page cannot be loaded / HTTP ≥ 400**: no position is restored, the user gets a message; the tab shows the existing load-error
  page for the marker's address. No unrelated page is opened.
* **Disallowed address** (corrupted/hand-edited): refused with a message; nothing is loaded.
* The wait for "this is the marker's load, not the previous page's" is the `MarkerNavigation` state machine (a request is
  *armed* only by a load that starts after it; a cancel/finish of the previous page is ignored; requests expire after 20 s).
* Back/forward and reload are Chromium's own and untouched; a reload destroys the page script (and its 3 s watcher), so it
  cannot misbehave.

---

## 6. Edge cases and how each is handled

| Case | Handling |
|---|---|
| Multiple markers on one page / at different places | Supported; a place is "the same" only if same page + same section + same text block (and, inside a block taller than 60 px, nearly the same spot; text-less places: same section within 24 px). |
| Duplicate creation | Not added; the panel opens with the existing marker highlighted and a message says so. |
| Deleting / renaming | Immediate and persisted; blank rename rejected; renamed row follows the editing rules above. |
| Restart Minecraft / reopen browser | Markers live in the config, read at screen start and each time the panel opens. |
| Very long pages | Capture/restore measured at 10 ms / ~170 ms on a 5,001-paragraph page (see 7). Panel list scrolls. |
| Page fails to load / 404 | See 5. |
| Missing / corrupt / newer-format / disallowed lines | Skipped, counted, never fatal; one bad line doesn't affect others. |
| Config unreadable at the moment | Panel empty, add/rename/delete refused with a message, nothing overwritten. |
| Write fails | Kept for the session, user told. |
| Tab switched / closed while the panel is open | Panel closes (rename committed); markers untouched. |
| Tab that created a marker is closed | No effect (the tab never held it). |
| Page changed since the marker was made | Falls back text → section → ratio, with a message. |
| Position can't be reproduced exactly | Closest position + message. |

---

## 7. What was and was not verified

### Verified by running code

* `tools/Phase85SelfTest.java` — **3,911 checks, 0 failures**: codec round trip (unicode, `& = % +` in values, emoji at the cut
  point), corrupt/hostile lines, address validation, clamping; default names; the store (add, duplicate rules, ordering,
  rename, delete, 200-marker limit, simulated **restart** over the same saved lines, hand-edited config via `refresh`,
  unreadable config never overwritten, failing write, damaged lines skipped and cleaned on next save); the navigation state
  machine including the "previous page's callbacks arrive late" race; layout (button/title/panel inside the window at several
  sizes and tab counts, every panel part hit-tests correctly, the old `hit` overload unchanged); shortcuts (Ctrl+D,
  Ctrl+Shift+O, nothing else disturbed).
* `tools/marker_scripts_test.js` — **155 checks, 0 failures**, in a **real Chromium** (Playwright) against MediaWiki-shaped
  pages, running the exact script text the mod ships (`tools/MarkerScriptsDump.java` emits it): capture at 7 scroll
  positions → fresh document → restore lands within 2 px (with smooth-scroll CSS on); reflow at another width keeps the
  same text block; heading ids removed → "text"; text edited → "section"; both gone → "approx" by ratio; tiny page clamps;
  duplicate text in two sections picks the right one (with and without ids); right-click capture via a real right click;
  stale/absent click, blank-margin click and sidebar click fall back correctly; late layout shift corrected; a wheel
  event stops the watcher; the watcher ends itself; 5,001 paragraphs; no headings; legacy markup; ids with `( ) + & = % ' "`
  and non-ASCII; another device scale factor; `#fragment` stripped; sidebar/header text never captured; `about:blank` does not throw.
  Running it found and fixed two real script bugs (a "text" match reported as "exact" when the heading was gone; a right-click
  in the sidebar capturing sidebar text).
* Phase 1–8 suites re-run unchanged: ShellSelfTest 143, Phase6 233, Phase8 34, WikiUrls 108 — **all pass**.
* A javac type-check of the changed game-side files (`ChromiumProofScreen`, `BrowserSession`, `BrowserTab`, `PageQuery`,
  `WikiConfig`, `MarkerStorage`) against the real project + real java-cef sources and small stand-ins for Minecraft/NeoForge/LWJGL:
  **no errors on any line changed in this phase**.

### NOT verified (could not be, here)

* **No Gradle/NeoForge build and no running game.** The project was not built as a mod; the type-check above used stand-ins
  for the Minecraft/NeoForge APIs (only APIs the file already used are called, but a real build is the proof).
* **Real CEF integration** is untested: that `executeJavaScript` at load end and `PageQuery` behave as the Chromium-level
  test assumes inside MCEF, that Chromium's off-screen right-click delivers the page `contextmenu` event before the
  menu request, and the load-callback order in a real session.
* **Real config round trip.** "Persists across Minecraft restarts" is verified against the store's backend contract (a new
  store over the same saved lines), not through an actual `ModConfigSpec` write/read and a real game restart.
* **Drawing and input of the panel** (rendering, hover, caret, scrolling, menu) was reviewed against the existing patterns
  and type-checked, but never seen on screen.

Suggested in-game pass: add a marker with the button, Ctrl+D, and right-click > Add marker here; rename; add a duplicate;
mark two places on a long article; open each from a different page and from a new tab; restart the game and reopen; delete;
open a marker while offline; hand-edit one line in the config to garbage and reopen the panel.

Run the tests (needs only a JDK, plus Node + Playwright for the script test):

```
javac -d out src/main/java/.../shell/{ShellLayout,Shortcuts,Marker*}.java src/main/java/.../browser/WikiUrls.java tools/Phase85SelfTest.java tools/MarkerScriptsDump.java
java -cp out Phase85SelfTest
NODE_PATH=<global node_modules> node tools/marker_scripts_test.js out
```

---

## 8. Known limitations

* The position is read from the **document's own scrolling**; a page that scrolls an inner container, or content inside an
  iframe, is restored by ratio at best (MediaWiki pages scroll the document).
* "Add marker here" depends on the page receiving the `contextmenu` event; if it did not, the top of the view is marked.
* Markers are global (one list for the whole browser, not per wiki account/profile) and capped at 200.
* The raw lines are visible/editable in the mod's config screen (`markers`); a hand-edit that is not a string (e.g. a number)
  can make NeoForge reset the list (its exact behaviour was not checked here). Lines the mod cannot read are dropped the next time it saves.
* A line written in a *newer* marker format would be skipped (and dropped on the next save) by this version.
* Restoring watches layout for only 3 s; a page that keeps reflowing later can drift.
* No import/export, folders, or marker search. A marker does not highlight its block after restoring.
* The marker status messages reuse the existing one-line status area (errors red, notes in normal text).

## 9. Files

New: `shell/Marker.java`, `MarkerCodec.java`, `MarkerNames.java`, `MarkerStore.java`, `MarkerScripts.java`,
`MarkerNavigation.java`; `config/MarkerStorage.java`; `tools/Phase85SelfTest.java`, `tools/marker_scripts_test.js`,
`tools/MarkerScriptsDump.java`; this file.
Changed: `config/WikiConfig` (+`MARKERS`), `mcef/PageQuery` (public `ask` + timeout overload), `mcef/ChromiumProofScreen`
(button, panel, menus, routing), `shell/BrowserSession` (`openMarker`, load callbacks), `shell/BrowserTab` (pending note),
`shell/ShellLayout` (button, panel, hit-testing), `shell/Shortcuts` (Ctrl+D, Ctrl+Shift+O), `shell/Icons` (flag), `en_us.json`.

---

# Phase 9: NTM integration and search (status: implemented, shipped and tested in game on all targets; H / Ctrl+H / Alt+H / Ctrl+Alt+H open the wiki)

> **Update (1.2.0):** "Nothing was built or run" and the **G** (confirm in game) marks describe the authoring sandbox. The feature is the one the README documents today. On the other loaders the hovered-ingredient source differs: JEI on the 26.x / 1.20.1 / 1.21.1 targets, JEI 4.x glue on Cleanroom 1.12.2 and NEI on Forge 1.7.10. Ctrl+Alt+H key delivery under NeoForge, the open risk listed under "Remaining issues", was not recorded as a separate finding; if it ever misbehaves, see the raw-key-event note there.

## Environment limits (explicit)
No Gradle, Minecraft/NeoForge jars, network or Chromium here. Done: `Phase9SelfTest` (21 checks) and the existing
`WikiUrlsSelfTest` (108) pass; every changed file parses, and the only unresolved symbols are Minecraft/NeoForge/GLFW
types. Anything involving the game is marked **G** (confirm in game). Run `gradlew build` first.
Run the test: `java -m jdk.compiler/com.sun.tools.javac.Main -d out src/main/java/com/levviata/integratedntwiki/client/SearchMode.java src/main/java/com/levviata/integratedntwiki/browser/{UrlInput,WikiUrls}.java tools/Phase9SelfTest.java && java -cp out Phase9SelfTest`

## Reconnaissance (state before Phase 9)
| Question | Answer |
|---|---|
| Where is H registered | `client/WikiKeys` (`OPEN_WIKI` = H, `OPEN_WIKI_LIQUID` = Ctrl+H), via `RegisterKeyMappingsEvent` in `IntegratedNTWiki`. |
| Where is H input handled | `client/WikiEvents`: `onTick` (in-game, `consumeClick`) and `onScreenKey` (`ScreenEvent.KeyPressed.Pre`, skipped inside our own screens and while typing in an EditBox / JEI search box). |
| What H opened | **The legacy native `WikiScreen`** (MediaWiki API + `WikiHtml`), **not JCEF**. `ChromiumProofScreen`'s own comment says the legacy screen serves H "until the NTM integration phase". So the brief's flow `WikiScreen -> JCEF` did not exist. |
| Target resolution | `client/WikiTargets` (hovered slot / JEI ingredient / crosshair) -> `WikiTarget(id, name)`; `candidates()` = display name, then the `mappedObjects` article; `searchable()` = id starts with `hbm:` or is mapped. |
| Block/entity/liquid search | `WikiTargets.lookedAt(liquid)`: liquid = `player.pick(blockInteractionRange)` + fluid state; normal = `mc.crosshairPickEntity` then `mc.hitResult` (**vanilla reach**: block ~4.5, entity ~3). |
| Search ranges | **None of the four settings existed.** There was no `rangeSearch`, `liquidRangeSearch`, `longRangeSearch` or `liquidLongRangeSearch` anywhere (config, code, docs). |
| Long-range keys | **Did not exist.** |
| Where the wiki URL is built | `browser/UrlInput.SEARCH_URL` (Special:Search, `go=Go`) for typed text; articles are `https://nucleartech.wiki/wiki/<Title>`. Legacy path used `WikiSession.load(candidates)`. |

## JEI findings
- Dependency: `jei-26.2-common-api:30.39.0.233` (compile only). `NeoForgeTypes` is in the *neoforge* API artifact and is **not** on the compile classpath.
- NTM (`neoforge/.../integration/jei/NTMJeiPlugin`, `JeiPageCategory`) registers **no custom `IIngredientType`**. It uses exactly two: `VanillaTypes.ITEM_STACK` and the platform fluid type from `IPlatformFluidHelper.getFluidIngredientType()` (`FluidStack` on NeoForge). Fluid-identifier items are plain `ItemStack`s (`hbm:fluid_identifier`, subtype data only). NTM's namespace is `hbm`, its fluids are in `BuiltInRegistries.FLUID` under `hbm:`.
- **Root cause of "Nothing to look up here"** (`JeiHover.hovered`): the recipe-screen branch was
  `Optional.of(jei.getRecipesGui().getIngredientUnderMouse(VanillaTypes.ITEM_STACK))`. `getIngredientUnderMouse(type)` already returns an `Optional<T>`, so this was an `Optional<Optional<ItemStack>>`: it was always "present" (so it also masked every later fallback), and `WikiTargets` then tested `instanceof ItemStack` on the inner `Optional`, which never matched. Hovering an ingredient inside JEI's recipe screen therefore always produced the message. It also only ever asked for `ITEM_STACK`, so recipe-screen fluids were impossible.
- Ingredient list and bookmark overlays were already correct (they return `ITypedIngredient`, `getIngredient()` is the real object).
- The message in the brief reads "Nothing too look up here"; the code's text is "Nothing to look up here" (typo in the brief, same message).

## Search findings (after Phase 9)
`SearchMode` (new, pure): NORMAL / LIQUID / LONG / LONG_LIQUID. `WikiTargets.lookedAt(mode)` reads `WikiConfig.range(mode)`:
liquid modes use `player.pick(range, 1, true)` -> fluid state; block/entity modes use `player.pick(range, 1, false)` for the block and a small view-ray test (`entityInSight`, same idea as vanilla's crosshair pick, with our reach) for entities; an entity wins only if it is nearer than the block hit. Hovered stacks/ingredients (screens) do not depend on range.

## Configuration findings
| Setting | Defined | Consumed | Default |
|---|---|---|---|
| `rangeSearch` | `WikiConfig.RANGE_SEARCH` | `WikiConfig.range(NORMAL)` -> `WikiTargets.lookedAt` (H) | 4.5 |
| `liquidRangeSearch` | `LIQUID_RANGE_SEARCH` | `range(LIQUID)` (Ctrl+H) | 4.5 |
| `longRangeSearch` | `LONG_RANGE_SEARCH` | `range(LONG)` (Alt+H) | 64 |
| `liquidLongRangeSearch` | `LIQUID_LONG_RANGE_SEARCH` | `range(LONG_LIQUID)` (Ctrl+Alt+H) | 32 |
Four separate `defineInRange` entries (0.5..512); `range()` is a switch with one entry per mode; nothing is shared. Unit-tested: four distinct config keys, correct mode per modifier combination.

## Changes made
1. `client/SearchMode` (new) and `config/WikiConfig`: the four independent range settings + `range(mode)`.
2. `client/WikiKeys`: new mapping `OPEN_WIKI_LONG` (Alt+H, rebindable). Ctrl+Alt+H = that key + Ctrl. In screens, long chords are tested first (otherwise Ctrl+Alt+H would match the Ctrl+H chord, whose check only requires Ctrl to be held). In-game, `consumeInGame()` takes the mode from the mapping that fired plus the physical Ctrl/Alt state, because NeoForge may deliver Ctrl+Alt+H as the Ctrl+H or the Alt+H mapping.
3. `client/WikiTargets`: `lookedAt(SearchMode)` uses the mode's own range (see above).
4. `client/jei/JeiHover`: fixed the nested Optional; the recipe screen is now asked for `ITEM_STACK` and the platform fluid type (the two types NTM uses). No speculative types added.
5. **H now opens the JCEF browser** (`WikiEvents.open`): the article name is still resolved with `WikiSession.load(candidates)` (keeps display-name -> mapped-article fallback), then `ChromiumProofScreen.open(mc, parent, url, message)` shows `https://nucleartech.wiki/wiki/<Title>` (`UrlInput.encodeTitle`). If nothing resolves, the Special:Search page for the display name is shown. With no target the browser opens on the Main Page with a status line. `BrowserSession.showAddress` queues a new active tab (reuses the active tab at the tab limit) and `ensureFirstTab` no longer opens a Home tab when one is already queued. If Chromium failed to start (`MCEF.State.FAILED`), the legacy `WikiScreen` is used as before.
6. `en_us.json`: key names and messages. `tools/Phase9SelfTest.java`.

## Already implemented (no change needed)
Hovered slot lookup; JEI ingredient-list and bookmark hover; `ItemStack`/`FluidStack` -> `WikiTarget` conversion; `hbm:` searchability and `mappedObjects`; typing guard for EditBox and JEI search; entity -> block priority; liquid targeting; all Phase 8 browser behaviour (untouched: `WikiUrls`, `WikiBrowserSecurity`, rendering, input, tab/menu code).

## Behaviour changes to be aware of
- H/Ctrl+H/Alt+H/Ctrl+Alt+H open the **JCEF** window (new tab per lookup) instead of the legacy screen. The legacy `WikiScreen` stays in the code as the fallback.
- Normal entity reach was vanilla 3 blocks; it is now `rangeSearch` (4.5) like blocks. Set `rangeSearch=3` to get the old entity reach back.
- Resolving the name costs one API request (and fetches the article HTML, which is discarded).

## Acceptance
| Criterion | Result |
|---|---|
| Existing H search / behaviour preserved | PARTIAL: same target logic, candidates and fallback; destination changed to JCEF by design (see above). **G** |
| JEI item search (list, bookmarks) | Already worked; unchanged. **G** |
| JEI recipe-screen ingredient (item, fluid) | Fixed by code reading (root cause above). **G** |
| NTM-specific ingredients | Only item and fluid exist; both handled. |
| "Nothing to look up" gone for supported ingredients | Expected; **G** |
| Normal block / entity / liquid | Implemented with `rangeSearch` / `liquidRangeSearch`. **G** |
| Alt+H long block/entity; Ctrl+Alt+H long liquid | Mode mapping unit-tested; key delivery in game **G** (see Remaining). |
| Four ranges independent | PASS by code + test (separate entries, separate switch arms). Changing one in the config screen only affects its mode. |

## Remaining issues
- Nothing was built or run. The entity ray test uses `getEntities`, `getPickRadius`, `AABB.clip` and `Entity.pick(double, float, boolean)`; the latter was already used, the others are long-standing Minecraft APIs but unchecked against 26.2.
- Ctrl+Alt+H in-game depends on NeoForge firing at least one of the three H mappings with Ctrl+Alt held; I could not check NeoForge's modifier resolution here. If it does nothing in game, send me the log and I will switch the in-game path to the raw key event.
- Rebinding `OPEN_WIKI_LONG` to a Ctrl-modified chord would make it always long-liquid.
- Fluid-identifier items search by item name, not by the fluid they hold (existing behaviour, not changed).

---

# Phase 10: desktop shell, F9 overlay, snapping (status: implemented, shipped in 1.1.0 and tested in game on all targets; the 1.2.0 desktop additions below are partly untested)

> **Update (1.2.0), changes since this was written:**
> - **Parity:** the "Limitations" entry saying the desktop window lacks the marker panel, find bar, zoom menu and page context menu is obsolete; Phase 11 (section 2.1) brought them to the desktop window.
> - **Session:** the follow-up "persisting desktop bounds" is done (`desktopLastSession`, now shared with the Minecraft-drawn shell: both remember the same page, the window place stays the desktop window's). `desktopShellScale` was removed; both shells use `shellScale`.
> - **Snapping:** snapping a window to the top edge now maximizes it; dragging it away restores the previous size. Windows resize from every edge and corner (`resizeGrabSize`, default 8). A click on the frame no longer un-snaps a snapped window.
> - **Keeping Chromium alive:** the desktop window keeps pumping Chromium (and the queued callbacks, size/focus sync, title, address and loading state) while the game is unfocused or minimized; a "pump boost" runs only when the game loop is measurably throttled. Frame copies are locked against tearing. Optional native fps config and a threaded Chromium loop (on by default on Windows). The page's own cursor (pointer, text, resize ...) shows in the desktop window. A crash when the game window was minimized was fixed.
> - **Still UNTESTED in game (owner, 2026-10-28):** (1) the desktop browser staying above a fullscreen game (Windows; implemented through `GameWindowLayering` / `Win32ZOrder`, per target: JNA on 1.20.1 and 1.21.1, SDL 3 window by reflection on Cleanroom 1.12.2, GLFW via lwjgl3ify on Forge 1.7.10); (2) the desktop window and Chromium closing when the client stops (before, an open AWT window kept the game process alive and the shutdown hook never ran).

## Environment limits
No Gradle, Minecraft/NeoForge jars, display or Windows here. Verified: `tools/Phase10SelfTest.java` (70 checks, pure logic), and the JDK-only
classes (`shell/desktop/*`, incl. the Swing window and the hotkey) compile together with `ShellLayout`/`Shortcuts`/`PageKeys`
(hotkey checked against the preview FFM API of JDK 21; the project targets 25). Everything touching Minecraft/NeoForge/GLFW/CEF is **G** (confirm in game).
Run: `java -m jdk.compiler/com.sun.tools.javac.Main --enable-preview --source 21 -Xlint:-preview -d out src/main/java/com/levviata/integratedntwiki/shell/{desktop/*,ShellLayout,Shortcuts,PageKeys}.java tools/Phase10SelfTest.java && java --enable-preview -cp out Phase10SelfTest`

## Reconnaissance
| Question | Finding |
|---|---|
| Shell | `mcef/ChromiumProofScreen` draws it with `GuiGraphicsExtractor` over Chromium's off-screen texture; geometry is `shell/ShellLayout`; window rect/tabs live in `shell/BrowserSession` (clamped inside the Minecraft screen). |
| F9 | `WikiKeys.OPEN_CHROMIUM_TEST` (a Phase 1 leftover) opened the screen from `WikiEvents.onTick`, only with no screen open. H opens articles. |
| Focus | Per-frame `BrowserInput.updateWindowFocus` reads the *game window's* GLFW focus. |
| Rendering | CEF is pumped by the screen (`MCEF.pump()`); frames go to a `DynamicTexture` in `MCEFRenderer`. |
| Conflict | Minecraft-drawn UI cannot exist outside the game window. A native window is required; the Minecraft shell cannot be rendered into it. |

Resolution: a Swing undecorated window (`DesktopShellWindow`) draws the same `ShellLayout` and shows the CEF frames through a new `FrameSink`; the Minecraft-drawn shell is untouched.

## Architecture
- `shell/desktop` (JDK-only, no Minecraft types): `Box`, `Monitor`, `SnapZone`, `SnapSettings`, `SnapEngine`, `SnapDrag`, `ShellState`/`ShellMode`, `Desktop` (monitor choice, centring, reachability, coordinate conversion), `AwtKeys`, `HotkeyKeys`, `AwtMonitors`, `GlobalHotkey` (FFM), `FrameSink`, `DesktopHost`, `DesktopShellWindow`.
- `desktop/DesktopShell` (game side, render thread): window lifecycle, pump while the window is up, input queue, F9 hotkey registration, tear-off hand-off, dock.
- `mcef/DesktopPump` (exposes package-private PageQuery/context-menu housekeeping).
- Changed: `ChromiumProofScreen`, `BrowserSession`, `MCEFBrowser` (frame sink), `ClipboardBridge` (public), `WikiEvents`, `WikiConfig`, `MCEF.shutdown`, `en_us.json`.

## Behaviour
- Modes: MINECRAFT, OVERLAY, DESKTOP (`ShellState`; drag / snap-preview / snapped are separate fields).
- F9 over another screen: `openOverlay` - no background (`super.extractRenderState` skipped), the parent screen is drawn beneath, no hover. F9 in the shell closes it. In plain gameplay it opens as before.
- Pop out: tab/page right-click menu "Move to desktop window" (centred on the pointer's monitor, or the remembered spot), or drag the window past the game window's edge (`tearOffDistance`): the desktop window appears under the pointer, keeps the grab point, follows it until release (the game window holds the mouse capture), then gets focus.
- Snapping (both surfaces): pointer within `snapActivationDistance` of an edge -> preview rectangle (LEFT, TOP, RIGHT, BOTTOM; ties in that order; hysteresis 1.5x). The window itself keeps following the pointer; release commits. Picking up a snapped window restores its free size. Zones use the monitor work area (taskbar excluded) on the desktop and the game window in Minecraft. Center is the default open position, not a zone.
- F9 outside Minecraft (Windows): `RegisterHotKey` via `java.lang.foreign`, registered ONLY while the game is not the active window (checked per tick via GLFW_FOCUSED, no polling of other windows, no focus calls), released when it becomes active so the in-game key is untouched. Press -> desktop window centred on the pointer's monitor, raised once (briefly always-on-top), not kept on top. F9 again hides it. If another program owns the key, registration fails and is logged once.
- Focus: nothing forces focus after opening; the page owns the keyboard only while the window is active and the address field is not focused.
- Dock: the toolbar button returns to the Minecraft-drawn shell (focuses the game window - explicit user action).

## Config (client TOML)
`desktopWindow`, `globalHotkey`, `snapEnabled`, `snapActivationDistance`, `snapPreview`, `snapFraction`, `desktopWindowWidth`, `desktopWindowHeight`, `tearOffDistance`.

## Dependencies
None added (JDK `java.awt`/`javax.swing`/`java.lang.foreign`).

## Limitations / honest gaps
- The desktop window does NOT have the marker panel, find bar, zoom menu or the page context menu (they are Minecraft-drawn). Available there: tabs, back/forward/reload, address field, Ctrl shortcuts (tab, zoom, reload), clipboard copy/cut, wheel, keyboard, links. Dock to use the rest.
- Windows only for the global hotkey. Needs a non-headless JVM; on macOS AWT with GLFW is known to clash, so use only on Windows/Linux. Java 24+ may print a native-access warning for FFM (add `--enable-native-access=ALL-UNNAMED`).
- Mixed-DPI multi-monitor: positions use AWT user space (the desktop window's space) throughout; GLFW coordinates are never mixed in. Tear-off size uses the scale of the monitor under the pointer. Unverified on mixed DPI.
- F9 is registered system-wide while the game is in the background; it will take F9 from other programs then (setting `globalHotkey` turns it off).
- Search key from the background (2026-10-29, setting `globalSearchHotkey`, default on): the wiki search key (H) is also registered system-wide, as a second slot of `GlobalHotkey`, only while Minecraft is in the background, a world is open and the pointer is over the Minecraft window (GLFW `GLFW_HOVERED`: nothing in front of it). A press looks up what is aimed at and opens it in the desktop window (`DesktopShell.interceptOpen` treats it as a desktop open for 5 s). It takes the letter away from every other program while claimed, which is why it is limited to the pointer being over the game. Compiled only (root project and the standalone JNA/stub `GlobalHotkey`); not run in game. 1.7.10 has no global hotkeys at all (stub).
- Opening F9 over a container screen goes through `setScreen`, which calls the parent's `removed()` as H already does (existing behaviour).
- Tear-off assumes GLFW keeps delivering drag events outside the window while a button is held (true on Windows).
- The Swing window is created lazily and its frame sink replaces the Minecraft texture while shown; docking repaints the texture (`invalidate`).

## Tests run
70 pure checks: every zone and corner priority, activation edge, hysteresis, targets on offset/odd monitors, fractions, monitor choice (inside/outside/negative), centring, unreachable-window recovery, unit conversions, tear-off grab, preview-before-commit (window never jumps), cancel, restore-from-snap, state transitions, key maps. Not tested (need the game/Windows): all items marked G above - F9 in/out of focus, real dragging, multi-monitor, DPI, preview rendering, focus hand-off.

## Follow-up
Marker/find/zoom/context menu in the desktop window; drag-back-over-Minecraft to dock; corner/quarter zones (add to `SnapZone`/`SnapEngine.target`); persisting desktop bounds in config.

## Phase 10 bug fixes (status: shipped in 1.1.0 and tested in game on all targets; the logic was first verified in the authoring sandbox)
1. **mailto:** Phase 2 denied every non-http(s) external open (`WikiUrls.isExternalOpenAllowed`, `onProtocolExecution`), so mail links were dropped. Now `WikiUrls.normalizeMailto` validates (recipients `local@public.domain`, only `to/cc/bcc/subject/body/in-reply-to`, strict percent/UTF-8, no control characters outside the body, no fragments) and `ExternalBrowser` hands it to the OS mail program (`Desktop.mail`, else `open`/`xdg-open`/`rundll32`), never to the configured web browser. A bare address typed in the URL bar becomes `mailto:`. Failures are logged and shown (`ExternalBrowser.takeFailure`).
2. **URL bar hover:** `ShellLayout.hoverZone()` is the bar's own rectangle (`title()`), not the 3 px top strip; ignored while a menu is open or a drag runs.
3. **Snap timing:** there was no snap timer (preview was instant, commit on release). `SnapIntent` adds an activation delay: `snapIntentDelayMillis` (60) for a deliberate move (approach speed >= `snapIntentSpeed`, or pressed against the border), `snapDelayMillis` (450) otherwise; a shown preview keeps its hysteresis, zone switches use the short delay. Used by both surfaces (`SnapDrag.update(..., now)` / screen); the desktop window ticks a Swing timer only while a zone waits.
4. **Other monitor unusable:** NOT reproduced (needs a multi-monitor desktop). Fixed what static analysis showed: shell flipped to DESKTOP with `shown = true` even when the window could not be created or shown (browser nowhere) -> now it bails out / docks back; an always-on-top translucent snap preview could stay over a monitor if focus left mid-drag -> drag is cancelled on deactivation. Unverified hypotheses: mixed-DPI placement, mouse grab when F9 is pressed in plain gameplay with the window on another monitor.
5. **Pop-out / tear-off:** both depended on `DesktopShell.available()`, false in a headless AWT JVM (`java.awt.headless=true`), which disabled the menu entry and made `tearOff` return false. `AwtMonitors.allowDesktop()` (called first in the mod constructor, not on macOS, not if the property is set) clears it; the menu entry is always clickable and says why when it cannot work.
6. **Logging:** `WikiLog` (+ pure `LogPolicy`): info/debug are off unless `verboseLogging=true` (config), `-Dintegratedntwiki.debug=true` or `INTEGRATEDNTWIKI_DEBUG=true`; warn/error always print. Routine calls in browser/shell/desktop/mcef were switched over.

Tests: `tools/Phase10BugfixSelfTest.java` (39), updated `WikiUrlsSelfTest` (131), `ShellSelfTest` (156).

---

# Phase 11: bug fixes, controls key map, desktop session (status: shipped in 1.1.0 and tested in game on all targets)

> **Update (1.2.0):** the "Verification" paragraph at the end ("nothing was run in game") describes the authoring sandbox only. Corrections since:
> - **Cookies / logins:** "Not retained: cookies/logins" is no longer the whole story. the owner confirmed on 2026-10-28 that a login persists across restarts in the same instance (Chromium's own profile). The session-cookie change of commit 24ee22c was reverted, the login was not broken.
> - **Session:** `desktopLastSession` is shared with the Minecraft-drawn shell (stored as `|url` until the desktop window was used); the window place stays the desktop window's.
> - **Cursor:** the desktop window now shows the page's own cursor. Autoscroll (middle-click) works in the desktop window too, with a custom cursor, so the "gap" row in the parity table below is closed (confirmed by the owner, 2026-10-28).
> - **Shell scale / tabs:** see Phase 4 and 6 for the shared `shellScale`, `maxTabs` up to 48 and the all-tabs list.

Scope: the items of `todo.txt` (screen rendering, mailto/xmpp, desktop pop-in and dock, shell parity, start-up, controls key map,
favicon, desktop-shell keybind). NeoForge 26.2 `src/` was edited directly (decision of the maintainer); Fabric 26.2 and the 1.20.1
targets receive it through staging (see "Other targets").

## Issues, root causes, fixes

| # | Issue | Root cause | Fix |
|---|-------|------------|-----|
| 1.1 | Screens below the browser break when it renders | While the browser screen was open over another screen it redrew that parent itself (`parent.extractRenderState(..)`) after the parent had been `removed()`; drawing a screen that is no longer the current one is what broke the screens below (by inspection of the code; not reproduced in game) | The browser screen is drawn like any other Minecraft screen (its own `super.extractRenderState`), no parent redraw. `renderParent` seam count in `staging.gradle` 2 -> 1 |
| 1.2 | `mailto:` ignored `externalBrowserPath` | `ExternalBrowser` sent mail links to `Desktop.mail()` only | `ExternalLaunch.plan` routes mail to the configured browser when it names an existing file, else the system mail handler |
| 1.3 | `xmpp:` unsupported | Only `mailto:` was an "external protocol" | `WikiUrls.isXmpp / normalizeXmpp / isExternalProtocol` (RFC 5122 shape, whole URI kept, fail-closed), same path in the URL bar, page links and `onProtocolExecution`; xmpp is handed to the OS protocol handler, never to the web browser. New `integratedntwiki.external.xmppFailed` message |
| 1.4 | Desktop window could not pop into Minecraft | The dock path existed (`DesktopShell.dockNow`) but ended in the resize of 1.5 | Dock keeps the session: `dockNow` hides the window, `shell().dock(false)`, opens the Minecraft shell on the same session (no new browser, no second window); `ChromiumProofScreen.open` refuses to stack a second screen |
| 1.5 | Docking resized Minecraft's window | `glfwRestoreWindow` was called unconditionally; on a *maximized* window it un-maximizes it | Only restore when `GLFW_ICONIFIED`; otherwise just `glfwFocusWindow` |
| 4.2 | Favicon | Fetched per page (HTML read + request) | Bundled `assets/integratedntwiki/wiki_favicon.png` is the only source (`Favicons`, `FaviconStore.seedShared`); no network, no per-load work |
| 4.1 | Controls key map | new | see below |
| 4.3 | Desktop-shell keybind | new | see below |
| 3.1 | Slow browser start | (a) the natives check started only on first use; (b) `MCEFDownloader` opened every URL twice and had **no timeouts**, so an unreachable host stalled start-up for the OS TCP timeout even with the runtime installed | `MCEF.prewarm()` (installed runtime only, config `prewarmBrowser`), single request per download, 5 s connect / 15 s read timeouts, streams closed, cause kept in the exception. Correctness unchanged: checksum is still compared before the runtime is used; on timeout the installed runtime is used exactly as before |

## Controls key map (4.1)

- Keybind `openControlList` (default Alt+K) and the `[Keys]` toolbar button in both shells.
- `shell/ControlSource` reads **the key mappings registered right now** under `key.integratedntwiki.` from `Options.keyMappings`
  (name, key text as the game shows it, unbound flag, other mappings the game says clash: `KeyMapping.same`) and
  `Shortcuts.describe()` lists the browser table by asking `Shortcuts.match` about every key, so the list cannot drift from the table.
  Mouse controls are a static list (they are not mappings).
- `shell/ControlList` is the pure model (heading / row / empty lines, context, `warn` for unbound and conflicting), drawn identically
  by the Minecraft shell and the Swing window. Panel geometry and hit-testing are in `ShellLayout` (`keysButton`, `keysPanel`, `Part.KEYS_*`).
- Esc, a click elsewhere, the key or the close cell closes it; the wheel scrolls it. In-game / over a screen the key opens the shell with the panel
  open (or, when the shell lives on the desktop, shows it there).

## Desktop shell keybind and session (4.3)

- `openDesktopShell` (default F10) -> `DesktopShell.launch()`: normal init path `openCentered()` (same checks, same `BrowserSession`),
  raises the window if already up, moves the shell out of Minecraft if it was open there, falls back to the Minecraft shell when the desktop window is unavailable (reason in log / `failureReason()`).
- Retained between runs (`desktopLastSession = "x,y,w,h|url"`, `DesktopSessionState`): window place and size, the active page. Written when the window is hidden/docked/closed or the game stops,
  restored by the first desktop opening of a run only where the run has no value yet. The page must pass `WikiUrls.isTopLevelAllowed` again; bad values are ignored.
- **Not retained**: cookies/logins (Chromium's own profile; this mod does not claim them), tab list, scroll position, zoom.

## Desktop vs Minecraft shell parity (2.1)

Shared code: `ShellLayout` (geometry, hit-testing), `Shortcuts`/`PageKeys` (key rules), `ControlList` (controls panel), `IconGlyphs` (the pixel icons), `ContextMenu` (menu geometry, desktop window),
`TabOrder` (drag-reorder rule, desktop window), `UrlBarState` (hover reveal / pin), `WikiUrls`/`UrlInput`/`ExternalBrowser` (address and external-link policy), `Favicons`, `Zoom`, `LoadErrors`.

| Part | Minecraft shell | Desktop window | Status |
|------|-----------------|----------------|--------|
| Tab strip, close/new/min/max/close | yes | yes | same layout |
| Tab icon, loading bar, pinned line, hover colour | yes | yes | same |
| Tab drag-reorder (pinned group kept) | yes | yes (`TabOrder`) | same |
| Back / forward / reload | yes | yes | same |
| URL bar: hover reveal, grace period, pin (globe), Ctrl+L / F6 | yes | yes (`UrlBarState`) | same rules; the field is a native Swing text field (platform difference) |
| Zoom button + menu, percentage typed in | yes | yes | same |
| Find bar (Ctrl+F, Ctrl+G, Ctrl+Shift+G, Enter/Shift+Enter, live search) | yes | yes | same |
| Marker button, panel, add / rename / delete / open (Ctrl+click: new tab), Ctrl+D, Ctrl+Shift+O | yes | yes | same (the game keeps the store; the window shows what it is sent) |
| Page / tab / marker context menus | yes | yes | same rows; "Move to desktop" and full screen are replaced by "Dock" |
| Load-error page | yes | yes | same text |
| F6 / Shift+F6 pane cycling (page, address bar, find bar) | yes | yes | same |
| Controls key map | yes | yes | same lines |
| Icons | pixel glyphs | the same pixel glyphs (`IconGlyphs`) | same (the dock button keeps its own text arrow) |
| Window frame, snapping, tear-off | MC-drawn | AWT, same snap engine | platform |
| Autoscroll (middle-click) cursor | yes | yes (closed after this phase; custom cursor, confirmed 2026-10-28) | same |

There was one open gap when this was written, the autoscroll cursor; it is closed (see the update at the top). Text fields behave like the platform's own (caret, selection, clipboard) in the desktop window and like the mod's `TextField` in Minecraft.

## Other targets

- Fabric 26.2: `fabric-26.2/src/.../client/WikiKeys.java` gets the two mappings and `modifierMask / keyText / consume` (same API as NeoForge). Everything else is the shared code.
- 1.20.1 (Forge, Fabric): `staging.gradle` counts updated (`.gui.screen()` 7, `.gui.setScreen(` 6); their loader `WikiKeys` have the same additions (CI builds both).

## Verification

See the final report; summary: `tools/Phase11SelfTest.java` (92 checks), `tools/Phase12SelfTest.java` (43 checks: menu geometry, tab order, icon data, URL bar rules, layout hits) and the nine existing self-tests pass under `javac` + `java` on the pure classes; the Swing window was rendered under Xvfb with a stub host. Nothing was compiled against Minecraft/NeoForge/Fabric/CEF and nothing was run in game.

## Launcher chord (revised 2026-10-28)

The launcher button alone no longer opens anything (a tap no longer opens the browser window; `PadLauncher.Action.OPEN_BROWSER` still exists in the targets but is never
raised). Launcher + lookup together (default Share + Options) is the one gesture: released within 1 s it is the wiki lookup, on the release; held 1 s it opens the desktop
window at the 1 s mark, in game, over menus and inside the browser window. Inside the browser window the short chord does nothing and the launcher button keeps its own
browser binding. After a chord a button still held starts nothing until both are released. Tests: `Phase7PadLauncherSelfTest` (rewritten), the chord part of
`Phase7PadLayoutSelfTest`. Not run in game.

Default buttons changed to the shoulders: launcher = left shoulder (L1/LB), lookup = right shoulder (R1/RB). Inside the browser window they still carry their own browser
bindings (previous / next tab), so a chord there also switches tabs; rebind them in the Controls menu if that is a problem.

The controller's desktop-window launch (`ScreenPadTarget.launch` -> `DesktopShell.launch(false)`) now shows the window in front without taking the OS focus: the pad is only read
while the game window is focused, so a window that took focus would silence the controller. The keyboard hotkey still focuses it (`launch()` = `launch(true)`). Not run in game.

Pad lookup and focus: a pause menu appeared ~1 s after the desktop window opened (log: "Saving and pausing game..."): Minecraft pauses when its window loses the OS focus, and
a native window can cause that. No workaround (closing the pause menu) was kept. Instead the pad's wiki lookup always shows the page inside Minecraft
(`DesktopShell.dockForLookup()` puts a desktop shell back into the game first), so a lookup never involves a native window. Opening the desktop window itself (hold 1 s)
can still cost the game its focus. Not run in game.

## Controls menu: fixed controller rows, reset buttons (2026-10-28)

- Controller rows are one per browser operation, always in the same order (like the mod keybinds, which are sorted by name); rebinding changes the button text and the
  note ("... (moved)") but never the row's place. Controls with no operation are no longer listed.
- Every rebindable row (mod key mapping or controller row) has a small "R" button at its right end: mod key back to its default key (`KeyMapping.getDefaultKey()`;
  the default modifier comes from a small table in `ControlSource.defaultMods`, which must match `WikiKeys`), controller row back to its default button.
- Footer under the rows (`ShellLayout.keysFooter`): [Reset Controller] (`PadRuntime.resetAll`) and [Reset Mod Keybinds]. Same in both shells: `ChromiumProofScreen`
  (MCEF-26.2) and `DesktopShellWindow` (through `DesktopHost.resetRow/resetKeys/resetController`). `keysBody` is now shorter by the footer.
- Verified: pure tests (rows keep their place, one row per operation), javac of `DesktopShellWindow`/`ShellLayout`/`ControlList`. Not compiled against Minecraft
  (`ControlSource`, `DesktopShell`, `ChromiumProofScreen`), not run in game.

Cursor hidden while typing: Chromium sends a "no cursor" request on every key press in the page and the pointer stayed hidden until the next mouse movement (with a controller,
until the stick moved). `MCEFBrowser.setCursor` and `DesktopShellWindow.setPageCursor` now ignore that request (the shape in use stays); a page that hides the cursor on
purpose (CSS `cursor: none`, video players) can no longer. Not run in game.

## Tried and reverted: pause-menu closer and `returnToDesktop` (2026-10-28)

Two changes were built, pushed, then taken out again on the project owner's call after trying them (the stated reasons: "not working as intended", and that it did not
feel "right"; no specific bug was reported, and neither change was ever confirmed or refuted in game by the author of the code, so this is a product decision, not a diagnosis).
Nothing was rewritten: each was undone with `git revert`, so the original commits stay in the history for anyone who wants to bring them back.

**1. Closing the pause menu after a controller launch of the desktop window.**
- Why it existed: a log showed "Saving and pausing game..." about 1 s after the desktop window's browser was created. Minecraft pauses when its window loses the OS focus, and a
  native window can cause that even when it does not take the keyboard (`launch(false)`, `a006e5c`).
- What it did: `DesktopShell.padLaunchRecent()` was true for 5 s after `launch(false)`; in that window `WikiEvents.onTick` closed a `PauseScreen` (matched by simple class name).
- Commits: first version `fd59201`; removed again in `ba213a6` (replaced by "a controller lookup always opens inside Minecraft"); put back at the owner's request in `8757c5d`
  (with the helper placed above `launch()`'s javadoc instead of between the two); reverted in `d2ae5a7`.
- Why the idea is weak even apart from the owner's verdict: it hides the symptom (the pause menu) and not the cause (the game window losing the focus), and it matches a screen by
  its class name. If the pause menu comes back, a cure would be to stop the window taking the OS activation at all (for example keep it non-focusable until it is clicked), not to
  close the menu afterwards. Still open: holding L1 + R1 for 1 s opens the desktop window, and that can still pause the game.

**2. Config `returnToDesktop` (default on): reopen the desktop browser when the Minecraft browser is closed.**
- Idea: after a controller lookup docked the desktop window into Minecraft (`DesktopShell.dockForLookup`), closing the in-game browser opens the desktop window again, where it was,
  without taking the focus. First it also applied to the window's dock button; the owner narrowed it to controller lookups only.
- How it worked: `DesktopShell.cameFromDesktop` was set by `dockForLookup` and cleared by the dock button or by any other way of showing the desktop window;
  `ChromiumProofScreen.removed()` (MCEF-26.2) called `DesktopShell.onShellClosed()`, which decided on the next game tick (not while another `ChromiumProofScreen` was showing, since a
  lookup replaces the screen docking opened) and reopened with `openCentered(false)`. Config entry `returnToDesktop`, lang label and tooltip, and the Forge 1.20.1 seam count
  `ModConfigSpec` 45 -> 46 came with it.
- Commits: `73cd50d` (feature; MCEF-26.2 `e7cc920`) and `1dd052e` (narrowed to controller lookups). Reverted by `bcbfaf0`, `3055bdb` and, in MCEF-26.2, `0e2b745`; the submodule
  pointer was moved to `0e2b745` in `e5fb2a1`. The Forge 1.20.1 count is back to 45 and the lang keys and config entry are gone.
- Untested: nothing here was run in game, so whether the logic or only the behaviour felt wrong is unknown.

What stays: the pad's wiki lookup opens inside Minecraft (`ba213a6`, `dockForLookup`), and the pad's desktop-window launch does not take the OS focus (`a006e5c`).
The notes that those two commits' own `DEV_HISTORY` entries added went away with the reverts; this section replaces them.

## Controller parity audit across targets (2026-10-28)

Method: the feature code lives once in `src/main/java` (+ the MCEF-26.2 submodule) and every target stages it; what differs per target is the replaced classes. A script compared the
staging seam counts (107 `count:` rules) between `6ba3e17`+MCEF `e1caa51` and the current tree: no count changed. Everything below is source-audited, nothing was built with Gradle or run.

- Shared by all ten targets by staging (so present everywhere): pad pipeline, `PadLauncher` chord, `PadLayout`/`PadCapture` rebinding, `controllerBindings`, Controls-menu controller rows
  (fixed order), row reset buttons and footer buttons (`ShellLayout`, `ChromiumProofScreen`, `DesktopShellWindow`), no-cursor-request fix, `DesktopShell.launch(false)`, `dockForLookup`.
- Gaps found and fixed in this change: (1) the 1.12.2 and 1.7.10 `KeyMapping` shims had no `getDefaultKey()`, which `ControlSource.resetRow` calls: added to both shims (those two targets
  would not have compiled); (2) the Cleanroom 1.12.2 and Forge 1.7.10 `WikiEvents` (own copies) did not call `DesktopShell.dockForLookup()` before a pad lookup; (3) the 1.20.1/1.21.1
  `ScreenPadTarget` (`common-1.20.1`) lacked `PointerSync` and the `PadCoexistence.beforeSyntheticPointer()` / `GLFW_CURSOR_DISABLED` guard of the 26.x one: ported.
- (Superseded by "Controlify on every target it supports" below.) Still only on NeoForge 26.2 at the time of this audit: the Controlify integration (`src/controlify`, compiled by the root build only). Controlify itself exists only for Fabric and NeoForge (actively 1.21.1+), so Forge
  1.20.1, Cleanroom 1.12.2 and Forge 1.7.10 cannot have it; Fabric 26.2/26.1.2/1.21.1 and NeoForge 26.1.2/1.21.1 could (needs each build's Controlify coordinates and an API check; not done).
  Fabric 1.20.1 is below Controlify's actively supported range. 1.12.2 / 1.7.10 ScreenPadTarget (SDL 3, LWJGL 2) deliberately have no `PadCoexistence`: no other controller mod exists there.

## Controlify on every target it supports (2026-10-29; status: source-audited, NOT built, NOT run)

**Request.** "Use web access to reach any website that has info on Controlify, then implement it on all supported targets." The integration described in "Coexistence with other controller
mods" existed on NeoForge 26.2 only.

**What Controlify supports (read from `maven.isxander.dev/releases`: `maven-metadata.xml`, each version's POM / Gradle module file and sources jar).** Fabric and NeoForge only; there is no Forge
build, so Forge 1.20.1, Cleanroom 1.12.2 and Forge 1.7.10 cannot have it (nothing to integrate with; 1.12.2 / 1.7.10 also have no other controller mod). Targets now covered:

| Target | Controlify version | Dependency (compile-only) | Registration |
|---|---|---|---|
| NeoForge 26.2 (root) | 3.5.3+mc26.2 | `controlify:<v>:neoforge-slim@jar` | service file |
| NeoForge 26.1.2 | 3.5.3+mc26.1 | `controlify:<v>:neoforge-slim@jar` | service file |
| NeoForge 1.21.1 | 3.0.1+lts+1.21.1 | `controlify:<v>-neoforge@jar` | service file |
| Fabric 26.2 | 3.5.3+mc26.2 | `controlify:<v>:fabric@jar` | `controlify` entrypoint in `fabric.mod.json` |
| Fabric 26.1.2 | 3.5.3+mc26.1 | `controlify:<v>:fabric@jar` | same |
| Fabric 1.21.1 | 3.0.1+lts+1.21.1 | `modCompileOnly controlify:<v>-fabric@jar` | same |
| Fabric 1.20.1 | 2.1.1+1.20.1-fabric (the only line for 1.20.1) | `modCompileOnly controlify:<v>@jar` | same, with the 2.x entrypoint |

**Design.** One source (`src/controlify/java`) for all seven. `ControlifyIntegration` is now only the `PadCoexistence.Peer` (`register()` is called from the entrypoint) and names neither the
entrypoint type nor the identifier class (`Identifier` on 26.x, `ResourceLocation` before; the 1.21.1 builds rewrite that word in staged files only, and this folder is not staged), so the
same file compiles against 3.x on 26.x and 1.21.1 and against 2.x on 1.20.1: the button table is `Predicate<ControllerState>` lambdas, `stick` takes floats. Only the entrypoint differs:
`ControlifyEntry` (3.x: `onControlifyPreInit(PreInitContext)`) in `src/controlify/java`, and a 2.x `ControlifyEntry` (`onControlifyPreInit(ControlifyApi)`, plus the abstract
`onControllersDiscovered`) in `fabric-1.20.1/src/controlify/java`, which that build stages instead of the shared one (`stageControlify` task excludes the 3.x file). Registration is in
exactly one place per loader: NeoForge reads the service file (added as a resource folder only by the two NeoForge builds), Fabric the `fabric.mod.json` entrypoint; Controlify reads both on
Fabric, so the Fabric builds do not add the service file (it would register the integration twice). `repositories` use `metadataSources { artifact() }` because Controlify's POM imports
Fabric API's BOM, which these repositories lack. No file in `src/main/java` changed, so no staging seam count changed.

**Checked.** (1) Every Controlify member the code uses (`ControlifyApi.get/getCurrentController/currentInputMode/setInputMode`, `ControllerEntity.uid/name/guid/input`, `InputComponent.rawStateNow`,
`ControllerState.isButtonDown/getAxisState`, all `GamepadInputs` constants, `ScreenProcessor` and its three overridden methods, `VirtualMouseBehaviour`, `ScreenProcessorProvider.registerProvider`)
exists in 2.1.1 (`javap` on the jar) and in the 3.x sources. (2) `javac` over the three Controlify classes against the 3.5.3 sources and, separately, the 2.1.1 jar reports only the missing
Minecraft / MCEF classes, nothing about Controlify. **Not checked:** no Gradle build of any target, no run with Controlify on any version; the 1.21.1 and 1.20.1 Fabric Controlify jars
are assumed to be intermediary-named (what `modCompileOnly` remaps); whether Controlify 3.5.3+mc26.1 loads on Minecraft 26.1.2 and 3.0.1 on every 1.21.1 patch is Controlify's range, not
verified here. The behaviour (A/B no longer double-handled, one reader per device, mode restore) is the NeoForge 26.2 design, itself untested with Controlify (see its checklist above).

### Test status of the targets (owner, 2026-10-29)

Stated by the owner, not by this tool: only NeoForge 26.2 and NeoForge 26.1.2 are **tested and working**. Fabric 26.2, Fabric 26.1.2, NeoForge 1.21.1, Fabric 1.21.1, Forge 1.20.1, Fabric 1.20.1,
Cleanroom 1.12.2 and Forge 1.7.10 are **not tested**. This replaces the earlier "every target was tested in game" wording in `PORTING_MATRIX.md` and `PLATFORMS.md`, and it covers the
controller code and the Controlify integration on those eight targets as well (the Controlify port above was never built or run by the author of the change, on any target).

