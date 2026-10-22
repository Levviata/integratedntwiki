# Phase 5: URL bar (status: written; pure logic unit-tested, NOT yet run in game)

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
