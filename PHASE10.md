# Phase 10: desktop shell, F9 overlay, snapping (status: implemented; NOT built with Gradle, NOT run in game)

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
- Opening F9 over a container screen goes through `setScreen`, which calls the parent's `removed()` as H already does (existing behaviour).
- Tear-off assumes GLFW keeps delivering drag events outside the window while a button is held (true on Windows).
- The Swing window is created lazily and its frame sink replaces the Minecraft texture while shown; docking repaints the texture (`invalidate`).

## Tests run
70 pure checks: every zone and corner priority, activation edge, hysteresis, targets on offset/odd monitors, fractions, monitor choice (inside/outside/negative), centring, unreachable-window recovery, unit conversions, tear-off grab, preview-before-commit (window never jumps), cancel, restore-from-snap, state transitions, key maps. Not tested (need the game/Windows): all items marked G above - F9 in/out of focus, real dragging, multi-monitor, DPI, preview rendering, focus hand-off.

## Follow-up
Marker/find/zoom/context menu in the desktop window; drag-back-over-Minecraft to dock; corner/quarter zones (add to `SnapZone`/`SnapEngine.target`); persisting desktop bounds in config.

## Phase 10 bug fixes (status: pure logic verified; NOT built with Gradle, NOT run in game)
1. **mailto:** Phase 2 denied every non-http(s) external open (`WikiUrls.isExternalOpenAllowed`, `onProtocolExecution`), so mail links were dropped. Now `WikiUrls.normalizeMailto` validates (recipients `local@public.domain`, only `to/cc/bcc/subject/body/in-reply-to`, strict percent/UTF-8, no control characters outside the body, no fragments) and `ExternalBrowser` hands it to the OS mail program (`Desktop.mail`, else `open`/`xdg-open`/`rundll32`), never to the configured web browser. A bare address typed in the URL bar becomes `mailto:`. Failures are logged and shown (`ExternalBrowser.takeFailure`).
2. **URL bar hover:** `ShellLayout.hoverZone()` is the bar's own rectangle (`title()`), not the 3 px top strip; ignored while a menu is open or a drag runs.
3. **Snap timing:** there was no snap timer (preview was instant, commit on release). `SnapIntent` adds an activation delay: `snapIntentDelayMillis` (60) for a deliberate move (approach speed >= `snapIntentSpeed`, or pressed against the border), `snapDelayMillis` (450) otherwise; a shown preview keeps its hysteresis, zone switches use the short delay. Used by both surfaces (`SnapDrag.update(..., now)` / screen); the desktop window ticks a Swing timer only while a zone waits.
4. **Other monitor unusable:** NOT reproduced (needs a multi-monitor desktop). Fixed what static analysis showed: shell flipped to DESKTOP with `shown = true` even when the window could not be created or shown (browser nowhere) -> now it bails out / docks back; an always-on-top translucent snap preview could stay over a monitor if focus left mid-drag -> drag is cancelled on deactivation. Unverified hypotheses: mixed-DPI placement, mouse grab when F9 is pressed in plain gameplay with the window on another monitor.
5. **Pop-out / tear-off:** both depended on `DesktopShell.available()`, false in a headless AWT JVM (`java.awt.headless=true`), which disabled the menu entry and made `tearOff` return false. `AwtMonitors.allowDesktop()` (called first in the mod constructor, not on macOS, not if the property is set) clears it; the menu entry is always clickable and says why when it cannot work.
6. **Logging:** `WikiLog` (+ pure `LogPolicy`): info/debug are off unless `verboseLogging=true` (config), `-Dintegratedntwiki.debug=true` or `INTEGRATEDNTWIKI_DEBUG=true`; warn/error always print. Routine calls in browser/shell/desktop/mcef were switched over.

Tests: `tools/Phase10BugfixSelfTest.java` (39), updated `WikiUrlsSelfTest` (131), `ShellSelfTest` (156).
