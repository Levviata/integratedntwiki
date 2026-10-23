# Integrated Nuclear Tech Wiki
_What?_

A real browser inside Minecraft (locked to nucleartech.wiki domain) with keybinds to directly search HBM's objects, for example: hovered inventory slots; JEI ingredients (Items and Fluids); Blocks; Entities; Liquids. all may be searched.

F9 opens the browser at Nuclear Tech wiki's main page where you can browse normally.

_How?_

Point at an NTM block, machine, fluid, entity, or hover an item in your inventory or JEI, and press H to open its wiki article in-game.

<details>
<summary>In detail:</summary>

- **NTM only.** Press H over an NTM item in any inventory or JEI list, or on a block or entity in the world. Ctrl+H targets fluids. Alt+H reaches farther, and Ctrl+Alt+H does the same for fluids. Reach distances are configurable. If the exact article isn’t found, you land on the wiki’s search results instead.
- **Chromium based browser.** tabs that can be dragged, pinned, duplicated and reopened (Ctrl+Shift+T), back/forward, find in page, per-tab zoom, text selection and copy/paste to your system clipboard, and right-click menus for tabs and pages.
- **Chrome-style controls.** Familiar shortcuts such as Ctrl+T/W/L/F/R and Ctrl+1–8, mouse back/forward buttons, middle-click autoscroll, and a URL bar that stays hidden until its hovered (or Alt+U).
- **Wiki-only.** Navigation, redirects and page resources are limited to nucleartech.wiki. Links to other sites open in your own browser, never inside the game.
- **Personalized layout.** Minimize without losing tabs, maximize, move, resize and scale the browser shell in the config.

</details>

# Controls

| Section                             | Context | Input | Behavior |
|-------------------------------------| --- | --- | --- |
| Minecraft                           | In-game (No screen open) | H | Searches the wiki for the block or entity under the crosshair; rangeSearch (4.5) range |
| Minecraft                           | Any screen (slot or JEI) | H | Searches for the item or fluid under the cursor |
| Minecraft                           | In-game | Ctrl+H | Searches for the fluid under the crosshair; liquidRangeSearch (4.5) range |
| Minecraft                           | Any screen | Ctrl+H | Same as H (target under the cursor) |
| Minecraft                           | In-game | Alt+H | Long-range block or entity search; longRangeSearch (64) |
| Minecraft                           | In-game | Ctrl+Alt+H | Long-range fluid search; liquidLongRangeSearch (32). Depends on how NeoForge exposes the keybind |
| Minecraft                           | In-game | F9 | Opens an empty browser window |
| Minecraft                           | Typing in a text field or the JEI search box | H / Ctrl+H / Alt+H | Ignored: the letter is typed normally |
| Minecraft                           | Inside wiki windows | H / Ctrl+H / Alt+H | Not handled; window controls take precedence |
| Browser: keyboard                   | Browser window | Alt+U (reasignable) | Show or hide the URL bar |
| Browser: keyboard                   | Browser window | Ctrl+T | New tab and focus the address bar |
| Browser: keyboard                   | Browser window | Ctrl+Shift+T | Reopen the last closed tab (the last 10 are remembered) |
| Browser: keyboard                   | Browser window | Ctrl+W / Ctrl+F4 | Close tab (closing the last tab ends the session) |
| Browser: keyboard                   | Browser window | Ctrl+Shift+W | Close the entire window and its tabs |
| Browser: keyboard                   | Browser window | Ctrl+Tab / Ctrl+PageDown | Next tab |
| Browser: keyboard                   | Browser window | Ctrl+Shift+Tab / Ctrl+PageUp | Previous tab |
| Browser: keyboard                   | Browser window | Ctrl+1…8 (y teclado numérico) | Go to tab N (only up to maxTabs) |
| Browser: keyboard                   | Browser window | Ctrl+9 | Last tab (only if maxTabs ≥ 9) |
| Browser: keyboard                   | Browser window | Alt+← | Back |
| Browser: keyboard                   | Browser window | Alt+→ | Forward |
| Browser: keyboard                   | Browser window | Shift+Backspace | Forward, only if No text field has focus |
| Browser: keyboard                   | Browser window | Alt+Home | Go to the wiki home page |
| Browser: keyboard                   | Browser window | F5 / Ctrl+R | Reload |
| Browser: keyboard                   | Browser window | Ctrl+F5 / Ctrl+Shift+R | Hard reload (ignores the cache) |
| Browser: keyboard                   | Browser window | Ctrl+L / Alt+D | Focus the address bar and select the address |
| Browser: keyboard                   | Browser window | F6 / Shift+F6 | Cycle focus: page, address bar, search bar |
| Browser: keyboard                   | Browser window | Ctrl+F | Open Find in Page |
| Browser: keyboard                   | Browser window | Ctrl+G / Ctrl+Shift+G | Next / previous match |
| Browser: keyboard                   | Browser window | Ctrl+= / Ctrl++ / + numérico | Zoom in |
| Browser: keyboard                   | Browser window | Ctrl+− / − numérico | Zoom out |
| Browser: keyboard                   | Browser window | Ctrl+0 / 0 numérico | Reset zoom |
| Browser: keyboard                   | Browser window | Ctrl+C / Ctrl+Insert | Copy the selection to the system clipboard |
| Browser: keyboard                   | Browser window | Ctrl+X / Shift+Delete | Cut (editable fields only) |
| Browser: keyboard                   | Browser window | Ctrl+V | Paste (Chromium reads the system clipboard) |
| Browser: keyboard                   | Browser window | Ctrl+A | Select all |
| Browser: keyboard                   | Browser window | Esc | One step per press: end autoscroll, close the field/zoom menu, close Find, leave the address bar, cancel dragging, stop loading, and finally minimize |
| Browser: keyboard                   | Browser window | Ctrl+Shift+F1…F9 | Debug hooks that load test URLs for the domain limit (all except F1 are blocked) |
| Text Field (URL, Search, zoom)      | Focused field | Enter | URL: navigate (if it is not a wiki URL, it is rejected with a message). Search: next match. Zoom: apply |
| Text Field  (URL, Search, zoom)     | Search field | Shift+Enter | Previous match |
| Text Field  (URL, Search, zoom)     | Focused field | Esc | URL: first reverts the edit, then returns to the page. Search and zoom: close and return to the page |
| Text Field (URL, Search, zoom)      | Focused field | ←/→, Ctrl+←/→ | Move by character / word; Shift selects |
| Text Field  (URL, Search, zoom)     | Focused field | Home / End | Start / end of line; Shift selects |
| Text Field  (URL, Search, zoom)     | Focused field | Backspace / Delete | Delete by character / word |
| Text Field  (URL, Search, zoom)     | Focused field | Ctrl+A | Select all |
| Text Field  (URL, Search, zoom)     | Focused field | Ctrl+C / Ctrl+Insert | Copy |
| Text Field  (URL, Search, zoom) | Focused field | Ctrl+X / Shift+Delete | Cut |
| Text Field  (URL, Search, zoom) | Focused field | Ctrl+V / Ctrl+Shift+V / Shift+Insert | Paste plain text (warns if the clipboard does not contain text) |
| Text Field  (URL, Search, zoom) | Focused field | Ctrl+Z / Ctrl+Shift+Z / Ctrl+Y | Undo / redo |
| Text Field  (URL, Search, zoom) | Zoom field | Digits and % | Only accepts digits and % (25–500) |
| Browser: mouse                      | Page | Left click | Normal click; double-click selects a word, triple-click a paragraph |
| Browser: mouse                      | Wiki link | Left click | Opens in the same tab |
| Browser: mouse                      | External link | Left click | Blocked in the window and opened in your system browser |
| Browser: mouse                      | Wiki link | Middle click / Ctrl+click / Shift+click | Opens in a background tab |
| Browser: mouse                      | Wiki link | Ctrl+Shift+clic | Opens in a tab and switches to it |
| Browser: mouse                      | Empty page area | Middle click | Starts autoscroll (moving the pointer sets the speed; any click or Esc ends it) |
| Browser: mouse                      | Page | Right click | Page menu: Back, Forward, Reload, Fullscreen, Copy address, Select all (plus link, image, selection, or field items) |
| Browser: mouse                      | Page | Wheel | Scroll |
| Browser: mouse                      | Page | Shift+wheel / horizontal wheel | Horizontal scrolling |
| Browser: mouse                      | Page | Ctrl+wheel | Zoom by one predefined step per wheel notch |
| Browser: mouse                      | Tab bar, toolbar, or frame | Ctrl+wheel | Browser UI scale; saved in settings |
| Browser: mouse                      | Entire window | Mouse button 4 / 5 | Back / Forward |
| Browser: mouse                      | Tab | Left click | Select (click selects, drag reorders) |
| Browser: mouse                      | Tab | Drag | Reorder; pinned tabs remain in their group |
| Browser: mouse                      | Tab ✕ button | Left click | Close tab (pinned tabs do not show ✕) |
| Browser: mouse                      | Tab | Middle click | Close tab |
| Browser: mouse                      | Tab | Right click | Tab menu: New, Reload, Reload all, Copy URL, Duplicate, Pin/Unpin, Close, Close others, Close to the right, Close duplicates, Reopen last closed |
| Browser: mouse                      | + button | Left click | New tab |
| Browser: mouse                      | ◀ ▶ ⟳ buttons | Left click | Back, Forward, Reload (changes to Stop while loading) |
| Browser: mouse                      | 🌐 globe button | Left click | Pin or unpin the URL bar |
| Browser: mouse                      | Magnifying-glass button | Left click | Opens the zoom menu (−, %, +, Reset) |
| Browser: mouse                      | Zoom percentage | Left click | Edit the zoom value by typing |
| Browser: mouse                      | Top window border (3 px) | Hover | Temporarily shows the URL bar (hides ~0.9 s after leaving it) |
| Browser: mouse                      | Search-bar buttons | Left click | Previous, Next, Close |
| Browser: mouse                      | Context-menu item | Left click | Executes the action; any other click, key, or wheel closes the menu |
| Browser: mouse                      | Empty tab-bar or toolbar area | Drag | Moves the window; dragging a maximized window restores it under the pointer |
| Browser: mouse                      | Right border, bottom border, or corner | Drag | Resize |
| Browser: mouse                      | Empty tab-bar area | Double click | Maximize or restore |
| Browser: mouse                      | _ ▢ ✕ buttons | Left click | Minimize (tabs remain alive), maximize/restore, close window (ends the session) |
| Menu only                           | Page menu | Fullscreen (enter/exit) | Uses Minecraft's fullscreen mode; the menu shows F11, which is handled by Minecraft |
| Menu only                           | Page menu | Copy address / link / image | Writes to the system clipboard |
| Menu only                           | Page menu | Open link or image in new tab | Disabled if the address is not from nucleartech.wiki |
| Menu only                           | Page menu (editable fields or selection) | Cut / Copy / Paste | Editing actions |
| Menu only                           | Tab menu | Pin, Duplicate, Close duplicates, Close others, Close to the right | Pinned tabs survive «Close others» |

# Configuration

| Setting | Default value                     | Effect                                                                                     |
| --- |-----------------------------------|--------------------------------------------------------------------------------------------|
| rangeSearch | 4.5                               | H range in blocks (0.5–512)                                                                |
| liquidRangeSearch | 4.5                               | Ctrl+H range (0.5–512)                                                                     |
| longRangeSearch | 64                                | Alt+H range (0.5–512)                                                                      |
| liquidLongRangeSearch | 32                                | Ctrl+Alt+H range (0.5–512)                                                                 |
| maxTabs | 8 (rango 1–24)                    | Tab limit; also limits Ctrl+1…N (proportional to the amount of max tabs)                   |
| shellScale | 0 (0 = seguir escala de GUI; 1–8) | Tab and toolbar size; Ctrl+wheel on the browser shell changes it live                      |
| mappedObjects | (vacío)                           | Entries «registry_id=Item» or «Name=Item»; without mapping, only hbm: objects are searched |
| externalBrowserPath | Edge Browser or empty             | Program used to open links leaving the wiki (empty = system browser)                       |
