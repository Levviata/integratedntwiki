# Phase 4: browser shell (status: compiled against stubs + unit-tested; NOT yet run in game)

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
