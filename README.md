# Integrated Nuclear Tech Wiki

_What?_

A real browser inside Minecraft (locked to nucleartech.wiki domain) with keybinds to directly search HBM's objects, for example: hovered inventory slots; JEI ingredients (Items and Fluids); Blocks; Entities; Liquids. all may be searched.

F9 opens the browser at Nuclear Tech wiki's main page where you can browse normally. F10 opens it as a desktop window straight away, where you left it. Alt+K (or the [Keys] button in the browser) lists every control.

_How?_

Point at an NTM block, machine, fluid, entity, or hover an item in your inventory or JEI, and press H to open its wiki article in-game.

In detail:

*   **NTM only.** Press H over an NTM item in any inventory or JEI list, or on a block or entity in the world. Ctrl+H targets fluids. Alt+H reaches farther, and Ctrl+Alt+H does the same for fluids. Reach distances are configurable. If the exact article isn’t found, you land on the wiki’s search results instead.
*   **Chromium based browser.** tabs that can be dragged, pinned, duplicated and reopened (Ctrl+Shift+T), with an all-tabs list when they don't fit, back/forward, find in page, per-tab zoom, smooth scrolling, text selection and copy/paste to your system clipboard, right-click menus for tabs and pages, and logins that stay between restarts.
*   **Chrome-style controls.** Familiar shortcuts such as Ctrl+T/W/L/F/R and Ctrl+1–8, mouse back/forward buttons, middle-click autoscroll, and a URL bar that stays hidden until its hovered (or Alt+U).
*   **Wiki-only.** Navigation, redirects and page resources are limited to nucleartech.wiki. Links to other sites open in your own browser, never inside the game.
*   **Personalized layout.** Minimize without losing tabs, maximize, move, resize and scale the browser shell in the config.
*   **Game controller (experimental).** With a browser window open, a PlayStation, Xbox or Nintendo Switch 2 controller (or any gamepad the system reports) moves the pointer with the left stick, scrolls with the right stick and clicks with the bottom face button. Mouse and keyboard keep working. Tested with a PlayStation 5 (DualSense) controller on NeoForge 26.2; Xbox and Switch 2 pads are not tested yet. NeoForge 26.2 is the reference; the other targets have it too, except Forge 1.7.10. See DEV_HISTORY.md (Phase 7) for the full button list, how to test without a controller and the known limits.

_Modpack Usage?_

Feel free to add it to your modpack without worries.

# Disclaimer

A 26.2 port for MCEF library is packaged with the mod, by LGPL, you can find the source code and differences of the modified library at GitHub. A fork of JCEF is also bundled as MCEF also does. Check out the bundled THIRD_PARTY_NOTICES.md file for more information.

## Installing CI builds into PolyMC instances
`tools/deploy-instances.ps1` downloads the jars of the latest finished `build` run (`-Branch` picks the branch, default `master`) and copies each into
its PolyMC instance, found by the name in `instance.cfg`. Needs the GitHub CLI signed in (`gh auth login`). `-DryRun` shows what it would do.

todo add top snap be fullscreen
