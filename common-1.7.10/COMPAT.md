# Forge 1.7.10: how it reuses the NeoForge 26.2 code

> **Test status update (2026-10-28):** Forge 1.7.10 builds with Gradle and was tested in game by the owner. The "NOT verified", "unbuilt", "nothing was run in game" and "no hardware" statements below describe the authoring environment and are kept as the record of the assumptions that were made then; they are not the current test state. The desktop browser staying above a fullscreen game (`GameWindowLayering`) and the window closing when the client stops are implemented but **not yet tested in game**. Forge 1.7.10 has no controller support (an inert stub), so the controller note does not apply to it.

NeoForge 26.2 (`../src`, `../build.gradle`, ...) is authoritative and **not modified**. `forge-1.7.10/` is a standalone Gradle build
([GTNewHorizons/ExampleMod1.7.10](https://github.com/GTNewHorizons/ExampleMod1.7.10) layout: RetroFuturaGradle through the GTNH convention plugin 2.0.33, Forge
10.13.4.1614, MCP stable_12) that compiles the same shared sources plus `common-1.7.10/` plus a small loader layer.
Build: `cd forge-1.7.10 && gradle build` (Gradle 9.7, Java 25 toolchain). Needs `../java-cef` like the other targets.

## Java 8 bytecode

1.7.10 runs on Java 8 (or on newer Java through lwjgl3ify), the shared sources are Java 17+. `enableModernJavaSyntax = jvmDowngrader` (`downgradeTargetVersion = 8`,
`jvmDowngraderStubsProvider = shade`): the build compiles with the Java 25 toolchain, then `downgradeJar` -> `shadeDowngradedApi` -> `reobfJar` produces
Java 8 (class version 52) classes with the backported `java.*` APIs (`java.net.http`, `Map.of`, ...) shaded in as `xyz.wagyourtail.jvmdg` stubs; a multi-release tree
(`META-INF/versions/21`) serves Java 21+ runtimes. CI prints a bytecode audit of every produced jar (`tools/audit-jar.sh`, log `audit-forge-1.7.10` on the `ci-logs` branch).

## Layer map (PORTING_GUIDELINE §5/§6)

| Layer                   | Where                                                              | What                                                                                                                                       |
|-------------------------|--------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------|
| Project-wide common     | `../src/main/java` (staged, unchanged except seams)                | browser shell, MCEF/JCEF, wiki logic, config definition, screens                                                                            |
| Legacy compat           | `../common-1.12.2/src/main/java/.../compat` (16 files, staged unchanged) | `Component`, `GLFW`, key/mouse/char events, `Style`, widgets (`EditBox`, `Button`), `NativeImage`, `DynamicTexture`, `Font`, `Identifier`... |
| Minecraft 1.7.10 common | `common-1.7.10/`                                                   | `compat/Screen`, `Minecraft` facade, `GuiGraphicsExtractor`, `KeyMapping`, `GLFWImage`, `MemoryStack`, `GlobalHotkey` (none), `staging.gradle` |
| Loader-specific         | `forge-1.7.10/src`                                                 | entry point, `WikiKeys`, `WikiEvents`, `WikiTargets` (+ NEI by reflection), `FMLPaths`/`ModList` shims                                      |
| Build-time seams        | `staging.gradle` (common) + `forge-1.7.10/build.gradle`            | exact-match rewrites of the staged copy; each declares its match count and **fails the build** if the NeoForge file changed                 |

## Replaced shared classes (same FQN, excluded from staging)

| Class                                   | Why                                                                                                                              |
|-----------------------------------------|----------------------------------------------------------------------------------------------------------------------------------|
| `IntegratedNTWiki`                      | Forge `@Mod` (no client-only flag in 1.7.10: every handler returns on a dedicated server); config bound to `config/integratedntwiki-client.toml` |
| `client.WikiKeys`                       | 1.7.10 `KeyBinding`s have no modifiers and one binding per key code: chords are kept by `compat.KeyMapping`                      |
| `client.WikiEvents`                     | FML tick / render / key-input events; 1.7.10 has no keyboard event for screens, so chord keys are polled once per frame over a screen |
| `client.WikiTargets`                    | 1.7.10 registries, `MovingObjectPosition`; hovered stack via NEI (reflection) or the container slot (FML `ReflectionHelper`)       |
| `shell.desktop.GlobalHotkey`            | no `java.lang.foreign`, no JNA on 1.7.10: every call is a no-op, `supported()` is false                                           |
| `client.jei.JeiHover`, `WikiJeiPlugin`  | JEI does not exist on 1.7.10 (excluded, not replaced)                                                                             |

## Shims (same FQN as NeoForge, no fork)

`net.neoforged.fml.loading.FMLPaths`, `net.neoforged.fml.ModList` (written in `forge-1.7.10/src`); `net.neoforged.neoforge.common.ModConfigSpec` is staged **unchanged from `../fabric-26.2`**.

## Seams (see `staging.gradle`)

The same import swaps as Cleanroom 1.12.2 (`GuiGraphicsExtractor`, events, `Identifier`, `Screen`, `Minecraft`, `Component`, widgets, `KeyMapping`, `NativeImage`, `DynamicTexture`,
`GLFW`, `GLFWImage`, `MemoryStack`), plus: `org.slf4j` -> Log4j 2 (1.7.10 ships no slf4j; 2), `JsonParser.parseString(..)` -> `new JsonParser().parse(..)` and `JsonArray.isEmpty()` ->
`size() == 0` (Gson 2.2.4). Language files: JSON is converted to `en_US.lang` style files at build time (`generateLangFiles`).

## Documented differences from NeoForge 26.2

| Feature                                    | NeoForge 26.2             | Forge 1.7.10                                                                                      | Reason                                | Solvable later?  |
|--------------------------------------------|---------------------------|---------------------------------------------------------------------------------------------------|---------------------------------------|------------------|
| Key chords (Ctrl+H, Alt+H ...)             | modifier mappings         | kept by the mod; a rebind drops the modifier; vanilla Controls shows only the key                 | 1.7.10 `KeyBinding` has no modifiers  | Partly           |
| Lookup key over a screen                   | the key is swallowed      | polled once per frame; the screen also receives the key; a tap shorter than a frame can be missed | no GUI keyboard event in Forge 1.7.10 | Yes (mixin)      |
| Hover target                               | JEI                       | NotEnoughItems (GTNH) by reflection, else the container slot; no JEI                              | JEI is a 1.8+ mod                     | -                |
| Global hotkey (F9 outside MC)              | Windows, FFM              | none                                                                                              | no FFM, no JNA                        | Yes (bundle JNA) |
| Desktop browser above a fullscreen game    | Windows, GLFW + FFM       | with lwjgl3ify on Java 22+ (21 unverified); none on plain LWJGL 2 / Java 8                        | no GLFW window / no FFM on Java 8     | Partly (bundle JNA) |
| Horizontal wheel / mouse mods / click flag | see Cleanroom             | same as Cleanroom 1.12.2 (LWJGL 2)                                                                | LWJGL 2 input                         | Maybe            |
| Standard cursor shapes                     | arrow / hand / I-beam     | Windows x64: the user's own cursors (`compat.SystemCursors`, user32 / gdi32 through **JNA bundled in this jar** because Java 8 has no foreign-function API); drawn smooth cursors (`compat.DrawnCursors`, original artwork) elsewhere or on failure (the log says why once) | LWJGL 2 `Cursor` has no OS shapes | Maybe            |
| Config screen                              | `ConfigurationScreen`     | none; edit `config/integratedntwiki-client.toml`                                                  | -                                     | Yes              |
| Fluid lookup                               | `FluidType` + registry id | fluid block's registry name                                                                       | Forge fluids carry no mod id          | depends on NTM   |
| Dedicated server                           | client-only               | loads and does nothing                                                                            | no client-only `@Mod` flag            | -                |

## NOT verified

CI compiles, downgrades and reobfuscates this target (all 10 jobs green); nothing was run in game. Unverified at runtime: the stub shading (see the audit), the per-frame key polling, the NEI reflection hooks
(`LayoutManager.searchField`, `GuiContainerManager.getStackMouseOver`), JCEF startup on a Java 8 game, and the Chromium texture upload.

## Phase 7 (controller support)

Wired like NeoForge 26.2 (`DEV_HISTORY.md` (Phase 7), "Other targets"); not built or run here, no hardware.
- **A controller is read only when the lwjgl3ify mod runs the game.** Plain 1.7.10 has LWJGL 2, whose `Controllers` API reports raw buttons and axes with no standard layout and no device identity (and lwjgl3ify's own `Controllers` is
  an empty stub). lwjgl3ify 3.x, however, runs the game on LWJGL 3 **and SDL 3** and starts `SDL_INIT_JOYSTICK | SDL_INIT_GAMEPAD` itself (read in its `Sys`/`Lwjgl3ifyEventLoop` sources), so `client/GlfwPadSource` is the
  same reflection-based SDL 3 reader as Cleanroom's (staged from `common-1.12.2`). Without lwjgl3ify there is no `org.lwjgl.sdl`: the reader reports it (the status reads "lwjgl3ify isn't present! Controller support is skipped...") and the controller layer stays inert.
  Reflection is deliberate: lwjgl3ify rewrites `org/lwjgl/` type references in mod bytecode to its `org/lwjglx` shim, but not string constants, so `Class.forName("org.lwjgl.sdl...")` reaches the real LWJGL 3.
  Older lwjgl3ify releases used GLFW; this reader does not try that (no pad there).
- **Pointer under lwjgl3ify:** its `Mouse.getY()` counts from the bottom but its `setCursorPosition` passes the value to `SDL_WarpMouseInWindow` unflipped (as read in source), so `ScreenPadTarget` detects `org.lwjglx.input.Mouse`
  and gives it the y counted from the top; the system cursor then follows the controller pointer. (The first version skipped the warp there and the visible cursor stayed put: seen by the owner in game.) Whether the flip is exactly right is
  unconfirmed until it is seen moving; `getY()` of the warped position is compared with the target within 1 px to tell our warp from a real mouse move.
- The pure core, `PadRuntime`, the pointer target (`ScreenPadTarget`, staged from `common-1.12.2`) and the opt-in keyboard diagnostics all run: `WikiEvents` polls the simulated-controller keys once per frame
  (edges only) and draws the overlay from `DrawScreenEvent.Post`. **Difference:** the simulated keys also reach the page, because 1.7.10 has no GUI keyboard event to cancel.
- Seams as common-1.12.2: `GuiGraphicsExtractor` 3 -> 4, `Screen` 2 -> 3, `Minecraft` 6 -> 7, and `Minecraft.getInstance().font;`.

## `desktop.GameWindowLayering` (desktop browser above a fullscreen game)

Replaced for 1.7.10 (`common-1.7.10/src/main/java/.../desktop/GameWindowLayering.java`; `Win32ZOrder` is staged from `common-1.12.2`). Works where the game window is a real GLFW window, i.e. with **lwjgl3ify**
(GTNH and most 1.7.10 setups on Java 17+): the 26.2 logic (auto-iconify off, fullscreen game out of the topmost band) through reflection on `org.lwjgl.glfw.GLFW` / `GLFWNativeWin32`, and user32 through reflective
`java.lang.foreign` (final in Java 22+; on 21 it is a preview API whose reflective use is **not verified**). On plain LWJGL 2 + Java 8 it does nothing (no GLFW window, no foreign-function API, no JNA) and the log says why once.
Caveat: the mod jar ships a constants-only `org.lwjgl.glfw.GLFW` for java-cef; if that is the class found by name the GLFW methods are missing and the same message is logged. **Unbuilt and untested in game.**

## Bundled JNA (system cursors)

Minecraft 1.7.10 ships only `jna-platform` (no `com.sun.jna.Native`), and a Java 8 game has no `java.lang.foreign`, so `forge-1.7.10/build.gradle` copies `net.java.dev.jna:jna:5.14.0` into the mod jar (configuration `bundledJna`, not relocated: JNA's JNI part is bound to the class name `com.sun.jna.Native`; signatures, `module-info` and `META-INF/versions` left out).
`compat.JnaWin32` (this folder) implements `SystemCursors.Calls` with it; `SystemCursors` loads it by name only after the foreign-function route failed, so no other target sees it. Where JNA cannot be loaded the log has one line, "Using drawn cursors instead of the system ones: <reason>".
**Unbuilt and untested in game**: the Gradle copy under the GTNH convention plugin (jvmDowngrader / reobf ordering), JNA's native extraction from inside a Forge 1.7.10 mod jar, and a clash with another mod's JNA.

## Cursor icons under lwjgl3ify

`compat/CursorBackend` (1.7.10) used to decline every shape, so the Windows pixel cursors / drawn cursors were used. With lwjgl3ify
(`org.lwjglx.input.Mouse` and `org.lwjgl.sdl.SDLMouse` present) it now hands out SDL 3 system cursors (`SDL_CreateSystemCursor`,
`SDL_SetCursor`, `SDL_GetDefaultCursor` to go back to the arrow), all by reflection and all executed through lwjgl3ify's
`MainThreadExec.runOnMainThread(Runnable)` because SDL cursor calls belong on SDL's main thread. Any failure is logged once and the old
fallback takes over. Unverified in game.
