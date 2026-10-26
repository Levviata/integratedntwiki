# Phase 7: controller support (status: implemented on NeoForge 26.2; NOT run in game; NOT verified on any physical controller)

Target: NeoForge 26.2 (the authoritative, protected target). The other loaders and Minecraft versions are **not** updated, see "Other targets".

## Verification levels (never mixed)

| Level | What it is | State |
|---|---|---|
| 1. Automated | `tools/Phase7Pad*SelfTest.java`, run by `tools/run-selftests.sh`. Pure JDK, no game, no device. | **Done**: spec 1203 checks, mapper 77, dispatch 392, all passing. |
| 2. Simulated end-to-end | The opt-in keyboard diagnostics (`controllerDiagnostics`): the keyboard drives the real in-game pipeline and browser window. | **Implemented, not run in game.** Procedure below. |
| 3. Virtual device | A virtual gamepad on Windows seen by GLFW as a real one. | **Not done.** Investigation and procedure below. |
| 4. Physical hardware | A real DualSense / Xbox / Switch 2 controller. | **Not done** (the author has none). Checklist below. |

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

## Physical hardware checklist (level 4): all open

For each of DualSense, Xbox, Switch 2 (and one unknown pad) record: the log line "Controller connected: '<name>' -> ..." (name, GUID-derived ids, identification basis);
then, in the browser window, press every control the sheet lists for that pad and note the diagnostics line; check specifically (a) Cross/A/B presses a **left click** on every pad,
(b) Circle/B/A closes an open find bar / panel first, and only then minimizes the window, (c) stick centre drift stays still, (d) triggers zoom, (e) a button held while opening the window does nothing until released, (f) unplugging mid-click releases the mouse button, (g) Create/View/− focuses the address bar,
(h) keyboard and mouse still work at the same time, (i) pointer on a high-DPI / GUI-scale > 1 screen reaches all four corners. Unreachable inputs (Capture, touchpad, Mute, GameChat, SL/SR) should produce **no** diagnostics line from a physical press; if one does, the assumption in the table above was wrong.

## Known limitations

- Not run in game; the glue (`ScreenPadTarget`, `GlfwPadSource`, `PadRuntime`, `PadDiagnostics`) compiled only against the real Minecraft 26.2 classes with stand-ins for GLFW, NeoForge and the screen, not in a Gradle build.
- No text entry by controller (no on-screen keyboard); the address bar cannot be typed into with a pad.
- Double-click and text selection by drag are driven as plain clicks/drags; no double-click flag is sent.
- The desktop (Swing) window is not controllable by a pad (out of scope, unwired).
- The controller section of the Alt+K controls list is read-only (no tooltips, no rebinding); bindings are fixed in `PadBindings`.
- One controller at a time (the first gamepad GLFW lists, until it disconnects); no rumble, motion, touchpad, LEDs, battery.
- Thresholds, repeat timings and the fast-pointer factor are not configurable.

## Other targets

Ported in source, **none built or run here** (no Gradle, Minecraft, Fabric or Forge jars in the authoring environment; the first real compile is your CI).
Verification level for every row below: level 1 only for the shared pure core; the glue is unbuilt, unrun, and no hardware was ever attached.

| Target | Controller input | Diagnostics (keyboard simulation + overlay) | How |
|---|---|---|---|
| NeoForge 26.1.2 | GLFW, shared classes unchanged | same as 26.2 | `common-26.1.2/staging.gradle`: `.gui.screen()` seam count 7 -> 10 (the new `ScreenPadTarget` uses it) |
| Fabric 26.2 / 26.1.2 | GLFW, shared classes | `EventBridge`: `allowKeyPress` + new `allowKeyRelease` + `afterExtract` | key-release signature read from Fabric API 26.1 `ScreenKeyboardEvents` (`allowKeyRelease(Screen, KeyEvent)`) |
| NeoForge 1.21.1, Forge/Fabric 1.20.1, Fabric 1.21.1 | GLFW (LWJGL 3.3.x) | loader bridges call `PadDiagnostics.key/render` | replaced `ScreenPadTarget` over the compat `KeyEvent`/`MouseButtonEvent` (`common-1.20.1/.../ScreenPadTarget.java`, also staged by 1.21.1); seam counts updated |
| Cleanroom 1.12.2 | **SDL 3** (`org.lwjgl.sdl.SDLGamepad`), by reflection, so a runtime without it simply has no pad | `WikiEvents`: `KeyboardInputEvent.Pre` (press and release) + `DrawScreenEvent.Post` | `GlfwPadSource` replaced by an SDL reader; `ScreenPadTarget` replaced by an LWJGL 2 version; 4 seam counts |
| Forge 1.7.10 | **none** (LWJGL 2 `Controllers` has no standard layout or identity) | per-frame key polling (the key also reaches the page: no GUI key event to cancel) + overlay | `GlfwPadSource` replaced by an inert stub; `ScreenPadTarget` shared with 1.12.2 |

SDL 3 facts used by `PadRawSdl` / `PadIdentity.identifySdl` (button/axis ids, trigger range 0..32767, face buttons by position, `MISC1` = Xbox Share / PS5 mic / Switch Pro capture,
`TOUCHPAD`) come from SDL's documentation; the LWJGL method signatures were read from the LWJGL 3 javadoc (`SDLGamepad`, `SDLInit`). Read in the Cleanroom and LWJGLY sources: Cleanroom's window code uses `org.lwjgl.sdl.*`, starts the gamepad subsystem on first use of its own `SDL.gamepads()`,
`Mouse.setCursorPosition` is `SDL_WarpMouseInWindow` and `Display.isActive` is window focus. Still unverified: that a mod's class loader sees `org.lwjgl.sdl`
(otherwise there is no pad, not a crash), and all real-device behaviour.
