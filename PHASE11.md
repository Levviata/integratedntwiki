# Phase 11: bug fixes, controls key map, desktop session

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

Shared code: `ShellLayout` (geometry, hit-testing), `Shortcuts`/`PageKeys` (key rules), `ControlList` (controls panel), `WikiUrls`/`UrlInput`/`ExternalBrowser` (address and external-link policy), `Favicons`.

| Part | Minecraft shell | Desktop window | Status |
|------|-----------------|----------------|--------|
| Tab strip, close/new/min/max/close | yes | yes | same layout |
| Tab icon, loading bar, pinned line, hover colour | yes | yes (added) | same |
| Back / forward / reload, address bar toggle | yes | yes | same (field is a native Swing text field: platform difference) |
| Zoom button + menu (- % + Reset) | yes, percentage editable | yes (added), percentage shown only | partial |
| Controls key map | yes | yes (added) | same lines |
| Browser shortcuts | all | all except find (Ctrl+F/G), markers (Ctrl+D / Ctrl+Shift+O), pane cycling (F6) | **gap** |
| Marker panel + button | yes | no | **gap** |
| Find bar | yes | no | **gap** |
| Page / tab / marker context menus | yes | no | **gap** |
| Hover-to-reveal URL bar, pin state | yes | no (button toggles) | **gap** |
| Tab drag-reorder, load-error page overlay, autoscroll cursor | yes | no | **gap** |
| Icons | pixel glyphs | text glyphs for most buttons | cosmetic |
| Window frame, snapping, tear-off | MC-drawn | AWT, same snap engine | platform |

"1:1" is therefore **not** reached: the five gaps above are open (docking to the Minecraft shell gives them all).

## Other targets

- Fabric 26.2: `fabric-26.2/src/.../client/WikiKeys.java` gets the two mappings and `modifierMask / keyText / consume` (same API as NeoForge). Everything else is the shared code.
- 1.20.1 (Forge, Fabric): `staging.gradle` counts updated (`.gui.screen()` 7, `.gui.setScreen(` 6). **Their loader `WikiKeys` could not be read or changed**
  (path deeper than the bridge can stage). They must gain exactly: `OPEN_CONTROL_LIST` (Alt+K), `OPEN_DESKTOP_SHELL` (F10), registration, and
  `public static int modifierMask(KeyMapping)`, `public static String keyText(KeyMapping)`, `public static boolean consume(KeyMapping)`
  (copy the Forge/NeoForge or Fabric 26.2 variants). Until then those two targets do not compile.

## Verification

See the final report; summary: `tools/Phase11SelfTest.java` (92 checks) and the nine existing self-tests pass under `javac` + `java` on the pure classes; the Swing window was rendered under Xvfb with a stub host. Nothing was compiled against Minecraft/NeoForge/Fabric/CEF and nothing was run in game.
