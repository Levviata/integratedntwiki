# Cleanroom 1.12.2: how it reuses the NeoForge 26.2 code

> **Test status update (2026-10-28):** Cleanroom 1.12.2 builds with Gradle and was tested in game by the owner. The "NOT verified", "unbuilt", "nothing was run in game" and "no hardware" statements below describe the authoring environment and are kept as the record of the assumptions that were made then; they are not the current test state. The desktop browser staying above a fullscreen game (`GameWindowLayering`) and the window closing when the client stops are implemented but **not yet tested in game**. The controller itself was only tried with a PS5 (DualSense) pad on NeoForge 26.2, so it is untested on this target; Xbox and Switch 2 are untested everywhere.

NeoForge 26.2 (`../src`, `../build.gradle`, ...) is authoritative and **not modified**. `cleanroom-1.12.2/` is a standalone Gradle build
([CleanroomModTemplate](https://github.com/CleanroomMC/CleanroomModTemplate) layout: CleanroomGradle, `cleanroom.userdev`, `tokens.properties`,
`mcmod.info`) that compiles the same shared sources plus `common-1.12.2/` plus a small loader layer.
Build: `cd cleanroom-1.12.2 && gradle build` (Gradle 9.8, Java 25 toolchain; Cleanroom is the only 1.12.2 loader this project targets, not vanilla Forge/RFG).
Needs `../java-cef` like the other targets.

## Layer map (PORTING_GUIDELINE §5/§6)

| Layer                   | Where                                                              | What                                                                                                                           |
|-------------------------|--------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| Project-wide common     | `../src/main/java` (staged, unchanged except seams)                | browser shell, MCEF/JCEF, wiki logic, config definition, screens                                                                |
| Minecraft 1.12.2 common | `common-1.12.2/`                                                   | `compat/` (26.x-shaped types over 1.12.2 APIs: `Screen`, `Minecraft`, `Component`, `GuiGraphicsExtractor`, widgets, `GLFW`...), `staging.gradle` |
| Loader-specific         | `cleanroom-1.12.2/src`                                             | entry point, `WikiKeys`, `WikiEvents`, `WikiTargets`, JEI 4.x glue, `FMLPaths`/`ModList` shims                                  |
| Build-time seams        | `staging.gradle` (common) + `cleanroom-1.12.2/build.gradle`        | exact-match rewrites of the staged copy; each declares its match count and **fails the build** if the NeoForge file changed     |

## Replaced shared classes (same FQN, excluded from staging)

| Class                          | Why                                                                                                                                      |
|--------------------------------|------------------------------------------------------------------------------------------------------------------------------------------|
| `IntegratedNTWiki`             | Forge `@Mod` (client only) instead of NeoForge's constructor injection; config bound to `config/integratedntwiki-client.toml`            |
| `client.WikiKeys`              | Forge `KeyBinding`s (LWJGL 2 key codes) behind the shared `KeyMapping` stand-in; same members and chords                                  |
| `client.WikiEvents`            | Forge tick / render / `GuiScreenEvent` instead of NeoForge's bus; 1.12.2 screens have no focus tree, so a focused `GuiTextField` is found by reflection |
| `client.WikiTargets`           | 1.12.2 registries, `RayTraceResult`, `GuiContainer#getSlotUnderMouse`; Forge fluids have no mod id, so the fluid block's registry name is used |
| `client.jei.JeiHover`, `WikiJeiPlugin` | JEI 4.x API (`@JEIPlugin`, untyped `getIngredientUnderMouse()`), not the typed JEI 15+ API                                         |

## Shims (same FQN as NeoForge, no fork)

`net.neoforged.fml.loading.FMLPaths`, `net.neoforged.fml.ModList` (written in `cleanroom-1.12.2/src`); `net.neoforged.neoforge.common.ModConfigSpec` is staged **unchanged from `../fabric-26.2`**.

## Seams (see `staging.gradle`)

Import swaps to `compat.*` for `GuiGraphicsExtractor`, `KeyEvent`, `MouseButtonEvent`, `CharacterEvent`, `Identifier`, `RenderPipelines`, `Screen`, `Minecraft`, `Component`, `Style`,
`FormattedCharSequence`, `Font`, `EditBox`, `Button`, `AbstractWidget`, `KeyMapping`, `NativeImage`, `DynamicTexture`, `GLFW`, `GLFWImage`; the fully qualified `Minecraft` (4) and `KeyMapping` (1)
uses; `InputConstants.getKey(..).getValue()` -> `KeyMapping.glfwKey()`; `options.keyMappings` -> `options.keyMappings()`.
Language files: the shared JSON language files are converted to `.lang` at build time (`generateLangFiles`), the JSON is not shipped.

## Why a GLFW stand-in

Cleanroom ships LWJGL 3 with SDL 3 input and an LWJGL 2-shaped layer (`org.lwjgl.input.Keyboard/Mouse`, `Display`, `Cursor`); there is **no GLFW** on the classpath (checked against the real classpath in CI).
The shared code speaks GLFW key codes, so `compat.GLFW` carries the constants it uses and translates LWJGL 2 key codes to and from GLFW's. `compat.Screen` routes `handleMouseInput` /
`handleKeyboardInput` into the 26.x-shaped overrides of the shared screens.

## Documented differences from NeoForge 26.2

| Feature                          | NeoForge 26.2                                   | Cleanroom 1.12.2                                                                         | Reason                                                       | Solvable later?                 |
|----------------------------------|-------------------------------------------------|------------------------------------------------------------------------------------------|--------------------------------------------------------------|---------------------------------|
| Horizontal wheel in the browser  | tilt wheel scrolls sideways                     | not delivered                                                                            | LWJGL 2 input has one wheel                                  | Maybe (SDL events)              |
| Click count                      | Minecraft's double-click flag is a lower bound  | flag always false; `ClickCounter` alone counts                                           | no flag in 1.12.2                                            | No need                         |
| Mouse modifiers                  | from the event                                  | read from the keyboard at the event                                                      | LWJGL 2 mouse events carry none                              | n/a                             |
| Standard cursor shapes           | arrow / hand / I-beam, wait, progress, resize ... | Cleanroom: SDL 3 system cursors (`compat.CursorBackend` -> `SDL.mouse().cursor(SystemCursor)`, direct calls, the user's OS theme on every OS); fallbacks: Windows pixel cursors (`compat.SystemCursors`), then drawn smooth 32x32 cursors (`compat.DrawnCursors`, original artwork, supersampled); Chromium types GLFW has no id for go through `GLFW.extraShape` (count-checked seam in `MCEF.getGLFWCursorHandle`) | LWJGL 2 `Cursor` cannot create OS standard shapes; **unverified**: that `com.cleanroommc.client.sdl` is on the compile classpath (run `tools/dump-api.sh`), and everything in game; SDL has no "help" cursor (arrow / Windows pixel one) | Maybe                           |
| Restore / focus the game window  | `glfwRestoreWindow` / `glfwFocusWindow`         | no-ops                                                                                   | no LWJGL 2 equivalent                                        | Maybe (SDL)                     |
| In-game config screen            | `ConfigurationScreen`                           | none; edit `config/integratedntwiki-client.toml` (same file/keys/defaults)               | no NeoForge config screen API                                | Yes (custom screen)             |
| Screen background                | dimmed                                          | none (as the shared browser screens already draw none)                                   | 1.12.2 screens draw their own                                | n/a                             |
| Text fields                      | vanilla `EditBox`                               | `compat.EditBox` (caret, selection, clipboard, password mask)                            | 1.12.2 `GuiTextField` cannot mask text                       | n/a                             |
| Fluid lookup                     | `FluidType` description + registry id           | fluid block's registry name; fluids without a block are not looked up                    | Forge fluids carry no mod id                                 | depends on NTM:CE registrations |
| Global hotkey                    | FFM                                             | shared JNA path (`jna-platform` ships with Cleanroom)                                    | -                                                            | -                               |

## NOT verified

CI compiles and packages this target; nothing was run in game (no Minecraft here). In particular unverified at runtime: SDL3/LWJGL 2 key translation, the scissor mapping, cursor creation, the Chromium texture upload through
`DynamicTexture`, JEI hover reads, and the lang conversion.

## java-cef's native GLFW lookup (`org.lwjgl.glfw.GLFW`)
java-cef's native mouse code looks the class `org.lwjgl.glfw.GLFW` up by name (log: `ClassNotFoundException: org.lwjgl.glfw.GLFW` from `CefBrowser_N.N_SendMouseEvent`), and Cleanroom ships no GLFW. `org/lwjgl/glfw/GLFW.java` is a final subclass of `compat.GLFW` (so it carries the same constants and methods; JNI member lookups search superclasses). Forge 1.7.10 has its own constants-only `org.lwjgl.glfw.GLFW` in `common-1.7.10`, because LaunchWrapper never loads `org.lwjgl.*` from a mod jar (the lookup failed with `URLClassLoader.findClass`): `compat.SystemClasspath.addModJar()` (called in `preInit`) adds the mod jar to the system class path so the system loader finds it.

## Phase 7 (controller support)

Wired like NeoForge 26.2 (`DEV_HISTORY.md` (Phase 7), "Other targets"); not built or run here, no hardware.
- **Cleanroom has no GLFW, so the controller is read through SDL 3.** `client/GlfwPadSource` is replaced here by an SDL reader (the class keeps its name so `PadRuntime` is shared). It reaches `org.lwjgl.sdl.SDLInit` /
  `SDLGamepad` by reflection (a runtime without them just has no pad), calls `SDL_InitSubSystem(SDL_INIT_GAMEPAD)`, then `SDL_UpdateGamepads`, `SDL_GetGamepads` (rescanned once a second while no pad is open),
  `SDL_OpenGamepad`, `SDL_GetGamepadButton/Axis` and names the family with `PadIdentity.identifySdl` (SDL gamepad type, then USB ids). `PadRawSdl` maps SDL's positions to the shared snapshot, including `MISC1`
  (Xbox Share / PS5 mic / Switch Pro capture) and the touchpad. The id array from `SDL_GetGamepads` is freed with `SDL_free`, as Cleanroom's own `Gamepads` does.
- Both `GlfwPadSource` and `ScreenPadTarget` are also staged by Forge 1.7.10 (the SDL reader works there only under lwjgl3ify).
- `client/ScreenPadTarget` is replaced by an LWJGL 2 version (the same file serves Forge 1.7.10): `Mouse.getX/Y` (bottom-left origin) converted with the screen's own `displayWidth / width`; `Mouse.setCursorPosition`
  to move the cursor, disabled after its first failure; `Display.isActive()` for focus (a runtime that cannot say counts as focused).
- Diagnostics: `WikiEvents` handles `KeyboardInputEvent.Pre` (press and release, cancelled when it is a simulated key) and `DrawScreenEvent.Post` for the overlay; `PadRuntime.frame()` runs from `onFrame`.
- Seams: `GuiGraphicsExtractor` 3 -> 4, `Screen` 2 -> 3, `Minecraft` 6 -> 7, new `Minecraft.getInstance().font;` -> `font();` (the facade's font is a method).
- Read in the Cleanroom and LWJGLY sources (main branch, 2026-10): Cleanroom's own window code uses `org.lwjgl.sdl.*`; its `SDL.gamepads()` initialises `SDL_INIT_GAMEPAD` on first use through `SDL.ensureSubsystem` (a second `SDL_InitSubSystem` here is harmless) and handles add/remove events from the window pump; LWJGLY's `Mouse.setCursorPosition(x, y)` is `SDL_WarpMouseInWindow` with the y axis flipped and pixel units scaled to window units (what `ScreenPadTarget` assumes), and `Display.isActive()` is the window's focus flag.
- Still not verified: that a mod's class loader sees `org.lwjgl.sdl` (Cleanroom's core does; the reader falls back to "no controller" if not), and everything on real hardware. Cleanroom also ships its own `Gamepad` API (`SDL.gamepads()`), which this reader does not use, to avoid a compile-time dependency on it.

## `desktop.GameWindowLayering` (desktop browser above a fullscreen game)

Replaced for 1.12.2 (`common-1.12.2/src/main/java/.../desktop/GameWindowLayering.java`, plus `Win32ZOrder`). The 26.2 class needs a GLFW window; Cleanroom's is an SDL 3 window
(`com.cleanroommc.client.sdl.Window`, read in the Cleanroom source: `SDL.window()`, `nativeHandle()` = the HWND, `fullscreen()` = fullscreen or a borderless window covering the display). It is reached by
reflection (no compile-time dependency on Cleanroom internals; nothing copied from its visible-source licence). Same behaviour as 26.2: while the desktop window is up and "always on top" is on,
a fullscreen game window is taken out of the topmost band (`SetWindowPos(HWND_NOTOPMOST)`) and put back afterwards, but only if it was topmost, and it is re-checked on every call in case SDL puts it
back. No auto-iconify handling: SDL 3's `SDL_HINT_VIDEO_MINIMIZE_ON_FOCUS_LOSS` is off by default. `Win32ZOrder` calls user32 through `java.lang.foreign` **by reflection** (the same file is staged into 1.7.10,
whose Java 8 bytecode has no such package). **Unbuilt and untested in game**: that SDL does not re-raise the window on focus is an assumption (the per-call check is the guard).
This also removes the extra `import net.minecraft.client.Minecraft;` the 26.2 class had (seam count 7).

## Cursors (Cleanroom)

`CursorBackend` (common-1.12.2) calls Cleanroom's public SDL API directly: `SDL.mouse()`, `Mouse.cursor(SystemCursor)`, `Mouse.cursor((Cursor) null)` for SDL's default (read in the Cleanroom source; `Cursor.system` / `apply` are package-private and not used).
Cleanroom creates, caches and destroys the native system cursors itself, so the handles given to shared code are plain numbers (2^40 + enum ordinal). Calls are made on the render thread (`MCEFBrowser.onCursorChange` hops there).
Handle 0 (the arrow) and image cursors take the LWJGL 2 path; if one of ours was set, SDL's default cursor is restored first (LWJGLY's own state could believe nothing changed). Any exception turns the backend off for the session (logged once).
1.7.10 has its own no-op `CursorBackend` (common-1.7.10) so `GLFW.java` stays shared.
Not built here (no Cleanroom toolchain offline) beyond a stub compile; if `cleanroom-1.12.2` fails with "package com.cleanroommc.client.sdl does not exist", add the Cleanroom jar as `compileOnly` in `cleanroom-1.12.2/build.gradle`.

## Text cursor over light and dark pages (image-cursor path)

Windows' own I-beam inverts what is under it, which an image cursor cannot. On the image-cursor path (1.7.10, and the fallbacks) `GLFW.glfwCreateStandardCursor(0x36002)` therefore makes two cursors, a white one and a black one (classic "invert" pixels coloured accordingly; the drawn version swaps fill and edge),
and `glfwSetCursor` picks one when the cursor is set: the average of 5x5 pixels of the last frame shown (`glReadPixels` from `GL_FRONT` at the pointer) decides; unreadable = white. It is evaluated when Chromium changes the cursor, not while the pointer moves inside one text area.
Cleanroom's SDL text cursor is the OS's own, so it inverts natively (not verified). Unbuilt and untested in game.
