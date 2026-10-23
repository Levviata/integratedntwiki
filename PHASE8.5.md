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
