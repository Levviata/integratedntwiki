# Cleanroom API port: handoff for the next AI assistant

Written 2026-10-26. Read this whole file first, then Phase 7 in `DEV_HISTORY.md` ("Other targets") and `common-1.12.2/COMPAT.md` ("Phase 7").

## The task (future release, not now, only when the user asks)

On Cleanroom 1.12.2 (target 0.7+), replace the reflection-on-LWJGL gamepad reader with Cleanroom's own gamepad API.
Do not start this unprompted.

### Where the current code is

- `common-1.12.2/src/main/java/com/levviata/integratedntwiki/client/GlfwPadSource.java` (the name is kept so the shared `PadRuntime` works; it reads SDL 3, not GLFW).
  It reaches `org.lwjgl.sdl.SDLInit` and `SDLGamepad` by reflection, starts `SDL_INIT_GAMEPAD` itself, rescans once a second, frees the id array with `SDL_free`,
  names the pad with `PadIdentity.identifySdl(sdlType, vendor, product, name)` and builds the snapshot with `PadRawSdl.snapshot`.
- It is listed as "replaced" in `common-1.12.2/staging.gradle`, so the shared (NeoForge 26.2) class of the same name is not staged.
- The pointer target for the same platform: `common-1.12.2/.../client/ScreenPadTarget.java` (LWJGL 2 API: `Mouse`, `Display`).

### What Cleanroom offers

Read from the Cleanroom main-branch source (zip supplied by the user, 2026-10). Package `com.cleanroommc.client.sdl`.

- Entry point `SDL.gamepads()` returns `Gamepads`: `list()`, `first()`, `byId(int)`. First use runs `SDL.ensureSubsystem(SDL_INIT_GAMEPAD)`.
  Add and remove events come from the window pump and are posted on `SDL.events()` as `GamepadEvent.Added / Removed / Remapped / Touchpad / Sensor`.
- `Gamepad` (package `...sdl.input`): `id()`, `name()`, `type()` -> `GamepadType`, `connected()`, `button(GamepadButton)`,
  `axis(GamepadAxis)` and `axis(GamepadAxis, float deadzone)`, `label(button)`, `has(button/axis)`, `touchpads()`, `serial()`, `mapping()`, `rumble`, `led`.
- `GamepadButton` (`SOUTH, EAST, WEST, NORTH, BACK, GUIDE, START, LEFT_STICK, RIGHT_STICK, LEFT_SHOULDER, RIGHT_SHOULDER, DPAD_*, MISC1, TOUCHPAD, ...`)
  and `GamepadAxis` (`LEFT_X, LEFT_Y, RIGHT_X, RIGHT_Y, LEFT_TRIGGER, RIGHT_TRIGGER`) wrap the SDL ids one to one.
  `GamepadType` has `UNKNOWN, STANDARD, XBOX360, XBOXONE, PS3, PS4, PS5, NINTENDO_SWITCH_*, GAMECUBE`; `value()` is the SDL id.

### Gotchas to handle

1. `Gamepad.axis(axis)` applies a **default dead zone of 0.2** and rescales. `PadMapper` / `PadSettings` already apply the user's own dead zones,
   so call `axis(axis, 0.0F)`, or the dead zone is applied twice.
2. `Gamepad` has **no vendor or product accessor**, but `PadIdentity.identifySdl` wants them. Options: parse the GUID at the start of `mapping()`
   (it encodes vendor and product), or keep a tiny reflection call to `SDLGamepad.SDL_GetGamepadVendor/Product` (the handle is package-private in Cleanroom).
   Do not guess: check the real GUID layout, and keep the name and type fallbacks.
3. Cleanroom's `Gamepads` registry already opens pads. SDL refcounts opens, so there is no conflict either way.
4. Compile time: the build must see Cleanroom's classes (CleanroomModTemplate userdev usually does; check `cleanroom-1.12.2/build.gradle`).
   Referencing `com.cleanroommc.*` directly means the mod needs Cleanroom 0.7+ at runtime. Keep a soft fail (catch `LinkageError`) so the mod still loads without it.
5. A public member is not a promised API (licence s5 and s21). Pin the version you tested and say so in `COMPAT.md`.

## Licence (not legal advice)

Summarised from `LICENSE` and `RELICENSING.md` in the Cleanroom repo. CleanroomMC License 1.0 is "source-visible, not open source".
`module/cleanroom/` (including `com.cleanroommc.client.sdl`) is under it.

- **Allowed:** calling Cleanroom's API from this mod, also by reflection, Mixin or ASM. `RELICENSING.md` says using any Cleanroom API does not affect the mod's licence (s5).
- **Not allowed:** copying Cleanroom code into this repo or the jar; translating or rewriting their implementation, including with AI (s4);
  publishing substantial portions (s3, s7); implying endorsement (s12). Written exceptions only through s18.
- So write the glue from the API signatures above. Do not paste their classes.

## Known facts about the Cleanroom runtime (read in source, not run)

- The window code uses `org.lwjgl.sdl.*` (`SDLEvents`, `SDLMouse`, `SDLVideo`, ...).
- LWJGLY `Mouse.setCursorPosition(x, y)` = `SDL_WarpMouseInWindow` with y flipped (pixels scaled to window units); `Display.isActive()` = window focus.
- **Unverified:** whether a mod's class loader sees `org.lwjgl.sdl` or `com.cleanroommc.client.sdl` at runtime. Ask the user for a Cleanroom log (WikiLog at info level).

## State of the repo when this was written

- `master` has Phase 7 for all nine targets. CI was green on commit `1e719cd` (all 11 jobs). Later local changes may be uncommitted:
  the `SDL_free` fix in `GlfwPadSource` (1.12.2) and doc notes. Check `git status`.
- **Do not commit or push without the user's explicit authorisation for that change.** Earlier authorisations covered only the commits already made.
- Update (2026-10-28): all targets have since been tested in game, and a PS5 (DualSense) controller was tried in the browser window and worked well (on NeoForge 26.2; it has not been tried on Cleanroom 1.12.2). Xbox, Switch 2 and a Windows virtual-gamepad run are still open. Never claim more hardware testing than that. Keep automated, simulated, virtual and physical verification strictly separate (see Phase 7 in `DEV_HISTORY.md`).
- Tests: `bash tools/run-selftests.sh` (pure JDK). Seam counts in `*/staging.gradle` and `*/build.gradle` fail the build on a mismatch;
  after any change under `src/main/java`, recount every `from:` string in the touched files.
- The user's files use CRLF; the GitHub clone uses LF. The NeoForge 26.2 sources in `src/` are authoritative and protected.

## Other open items

- A real session on NeoForge 26.2 with `controllerDiagnostics` on (overlay, pointer, Alt+K table, master switch).
- Physical pads other than the PS5 one: Xbox, Switch 2, a cheap generic pad. A Windows virtual-gamepad run is only investigated, never done.
- The Fabric 26.2 `allowKeyRelease` hook was only checked against the Fabric API 26.1 branch.
