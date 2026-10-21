# Phase 3: raw browser input and focus ownership (status: written, NOT yet run)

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
