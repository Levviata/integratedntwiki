# Cleanroom 1.12.2: how it reuses the NeoForge 26.2 code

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

## SDL 3 pipeline (why GLFW names still exist)

Cleanroom 0.7+ ships LWJGL 3 with an SDL 3 window, input and event pump and an LWJGL 2-shaped layer on top (`org.lwjgl.input.Keyboard/Mouse`, `Display`, `Cursor`); there is **no GLFW** on the classpath (checked against the real classpath in CI).
Cleanroom also exposes its SDL layer to mods: `com.cleanroommc.client.sdl` (`SDL.window()`, `SDL.keyboard()`, `SDL.mouse()`, `SDL.clipboard()`, `SDL.events()`, `Cursor`, `SystemCursor`, `Scancode`...; in `cleanroom-userdev.jar`, signatures dumped by CI into `api-cleanroom-1.12.2`).

```
 shared sources / MCEF / java-cef (GLFW vocabulary, unchanged)
              |  glfw* calls, GLFW_KEY_* numbers
        compat.sdl.GLFW  ---- key tables (GLFW <-> LWJGL 2, inherited from compat.GLFW) ----> compat.Screen  <-- Cleanroom's LWJGL 2-shaped event queues (fed by its SDL pump)
              |  window / key / button / modifier state, clipboard, cursors
        compat.sdl.SdlBackend  (the only class that touches SDL)
              |  com.cleanroommc.client.sdl  (+ SDLVideo.SDL_RestoreWindow, SDLKeyboard.SDL_GetKeyboardFocus)
        Cleanroom's SDL 3 window, event pump and event bus
```

- **Window ownership.** Cleanroom owns the one SDL window and the one `SDL_PollEvent` loop (run from `Display.update`). `SdlBackend` never creates a window, initialises SDL or polls events; it reads state through Cleanroom's synchronized getters and receives events only from `SDL.events()`.
- **Threading.** Reads can come from any thread. Changes to the window or the cursor run on the Minecraft thread (the thread that pumps SDL), queued when requested from another one (CEF callbacks).
- **What is SDL now:** key / mouse-button / modifier state (`SDL.keyboard()`, `SDL.mouse()`), window focus / minimised / hovered, restoring and focusing the window (`SDL_RestoreWindow`, `Window.raise()`), the clipboard (`SDL.clipboard()`), standard cursor shapes and custom cursors (`SystemCursor`, `Cursor`), hiding the cursor, the horizontal wheel (`MouseEvent.Wheel` on `SDL.events()`).
- **Version isolation.** `compat/GLFW.java` (LWJGL 2-backed) is also staged unchanged into Forge 1.7.10 (`forge-1.7.10/build.gradle`, `legacyCompat`), so it is not edited. `compat.sdl.GLFW` extends it, hides the static methods SDL answers, and is what staging (`integratedntwikiCommonSeams`), `compat.Screen`, `WikiKeys`, `WikiEvents` and `org.lwjgl.glfw.GLFW` use in this target.
- **What is still GLFW-shaped, and why:** the numbers and function names (the shared NeoForge 26.2 sources and java-cef's natives use them and cannot be edited from this target; `org.lwjgl.glfw.GLFW` below must exist by name).
- **What is still LWJGL 2, and why:** the key *translation* tables and the events `compat.Screen` routes (`GuiScreen`, Forge `KeyBinding` and the `GuiScreenEvent`s are LWJGL 2-coded and are fed by Cleanroom's pump), and `Display.getWidth/getHeight` as the window size (the pixel size the game's own GUI maths uses).

## Documented differences from NeoForge 26.2

| Feature                          | NeoForge 26.2                                   | Cleanroom 1.12.2                                                                         | Reason                                                       | Solvable later?                 |
|----------------------------------|-------------------------------------------------|------------------------------------------------------------------------------------------|--------------------------------------------------------------|---------------------------------|
| Horizontal wheel in the browser  | tilt wheel scrolls sideways                     | delivered from SDL (`MouseEvent.Wheel`), once per frame, to the open screen              | LWJGL 2 input has one wheel; SDL reports both                | done (not tested in game)       |
| Click count                      | Minecraft's double-click flag is a lower bound  | flag always false; `ClickCounter` alone counts                                           | no flag in 1.12.2                                            | No need                         |
| Mouse modifiers                  | from the event                                  | SDL's keyboard state when the event is handled                                           | LWJGL 2 mouse events carry none                              | n/a                             |
| Standard cursor shapes           | arrow / hand / I-beam                           | SDL system cursors (arrow, I-beam, hand, resize, move, not-allowed); autoscroll is a custom SDL cursor | SDL creates them                                  | done (not tested in game)       |
| Restore / focus the game window  | `glfwRestoreWindow` / `glfwFocusWindow`         | `SDL_RestoreWindow` / `Window.raise()`                                                   | Cleanroom's `Window` has no restore: lwjgl-sdl on its handle | done (not tested in game)       |
| In-game config screen            | `ConfigurationScreen`                           | none; edit `config/integratedntwiki-client.toml` (same file/keys/defaults)               | no NeoForge config screen API                                | Yes (custom screen)             |
| Screen background                | dimmed                                          | none (as the shared browser screens already draw none)                                   | 1.12.2 screens draw their own                                | n/a                             |
| Text fields                      | vanilla `EditBox`                               | `compat.EditBox` (caret, selection, clipboard, password mask)                            | 1.12.2 `GuiTextField` cannot mask text                       | n/a                             |
| Fluid lookup                     | `FluidType` description + registry id           | fluid block's registry name; fluids without a block are not looked up                    | Forge fluids carry no mod id                                 | depends on NTM:CE registrations |
| Global hotkey                    | FFM                                             | shared JNA path (`jna-platform` ships with Cleanroom)                                    | -                                                            | -                               |

## NOT verified

CI compiles and packages this target; nothing was run in game (no Minecraft here). In particular unverified at runtime: the SDL 3 backend (`SdlBackend`: focus, restore, scancode lookups, clipboard, system and custom cursors, the horizontal wheel sign and delivery), SDL3/LWJGL 2 key translation, the scissor mapping, the Chromium texture upload through
`DynamicTexture`, JEI hover reads, and the lang conversion.

## java-cef's native GLFW lookup (`org.lwjgl.glfw.GLFW`)
java-cef's native mouse code looks the class `org.lwjgl.glfw.GLFW` up by name (log: `ClassNotFoundException: org.lwjgl.glfw.GLFW` from `CefBrowser_N.N_SendMouseEvent`), and Cleanroom ships no GLFW. `org/lwjgl/glfw/GLFW.java` is a final subclass of `compat.GLFW` (so it carries the same constants and methods; JNI member lookups search superclasses). Forge 1.7.10 has its own constants-only `org.lwjgl.glfw.GLFW` in `common-1.7.10`, because LaunchWrapper never loads `org.lwjgl.*` from a mod jar (the lookup failed with `URLClassLoader.findClass`): `compat.SystemClasspath.addModJar()` (called in `preInit`) adds the mod jar to the system class path so the system loader finds it.
