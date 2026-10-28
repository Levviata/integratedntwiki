# Minecraft 1.20.1 targets (Forge + Fabric): how they reuse the NeoForge 26.2 code

> **Test status update (2026-10-28):** Forge 1.20.1 and Fabric 1.20.1 builds with Gradle and was tested in game by the owner. The "NOT verified", "unbuilt", "nothing was run in game" and "no hardware" statements below describe the authoring environment and are kept as the record of the assumptions that were made then; they are not the current test state. The desktop browser staying above a fullscreen game (`GameWindowLayering`) and the window closing when the client stops are implemented but **not yet tested in game**. The controller itself was only tried with a PS5 (DualSense) pad on NeoForge 26.2, so it is untested on this target; Xbox and Switch 2 are untested everywhere.

NeoForge 26.2 (`../src`, `../build.gradle`, ...) is authoritative and **not modified**. `forge-1.20.1/` and `fabric-1.20.1/` are
standalone Gradle builds (Java 17) that compile the same shared sources plus `common-1.20.1/` plus a small loader layer.
Build: `cd forge-1.20.1 && ./gradlew build` / `cd fabric-1.20.1 && ./gradlew build`. Both need `../java-cef` like the other targets.

> **CI update (2026-10-24):** the GitHub Actions workflow `build.yml` compiled and packaged this target successfully (run 40131378197), so the version numbers, plugin ids and seam counts below are confirmed to resolve and compile. Gameplay was not run; the "NOT verified" list below now applies to runtime behaviour only.

## Layer map (PORTING_GUIDELINE §5/§6)

| Layer                   | Where                                                    | What                                                                                                                                           |
|-------------------------|----------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| Project-wide common     | `../src/main/java` (staged, unchanged except seams)      | browser shell, MCEF/JCEF, wiki logic, config definition, targets, events, screens                                                              |
| Minecraft 1.20.1 common | `common-1.20.1/`                                         | `compat/` (26.x-shaped types over 1.20.1 APIs), `ScreenBridge`, `MCEFRenderer`, `GlobalHotkey` (JNA), `KeyChords`, event bus, `staging.gradle` |
| Loader-specific         | `forge-1.20.1/src`, `fabric-1.20.1/src`                  | entry point, `WikiKeys`, event bridge; Fabric also `JeiHover`, `FabricCompat`, 2 mixins                                                        |
| Build-time seams        | `staging.gradle` (common) + each `build.gradle` (loader) | exact-match rewrites of the staged copy; each declares its match count and **fails the build** if the NeoForge file changed                    |

## Replaced shared classes (same FQN, excluded from staging)

| Class                                 | Target      | Why                                                                                              |
|---------------------------------------|-------------|--------------------------------------------------------------------------------------------------|
| `mcef.MCEFRenderer`                   | both        | 1.20.1 texture API (`new DynamicTexture(NativeImage)`, `setPixelRGBA`); behaviour identical      |
| `shell.desktop.GlobalHotkey`          | both        | uses `java.lang.foreign` (not stable on Java 17); same Win32 calls via JNA (shipped with 1.20.1) |
| `IntegratedNTWiki`, `client.WikiKeys` | each loader | `@Mod`/`ClientModInitializer`, key mappings, config registration                                 |
| `client.jei.JeiHover`                 | Fabric      | JEI's Fabric fluid ingredient type                                                               |

## Seams (see `staging.gradle`, `*/build.gradle`)

Common: import swaps to `compat.*` (`GuiGraphicsExtractor`, `KeyEvent`, `MouseButtonEvent`, `CharacterEvent`, `Identifier`, `RenderPipelines`),
`extends Screen` -> `ScreenBridge` (2), `parent.extractRenderState(..)` -> `ScreenBridge.renderParent` (1; phase 11 removed the browser screen's parent redraw), `.gui.screen()` (7) / `.gui.setScreen(` (6) -> `.screen`/`.setScreen(`,
`addFormatter` -> `setFormatter`, `setPixelABGR` -> `setPixelRGBA`, `DynamicTexture(id::toString, image)` -> `DynamicTexture(image)`, event imports -> `compat.event`.
Forge: `FMLPaths`/`ModList`/`FluidStack` imports -> `net.minecraftforge`, `ModConfigSpec` -> `ForgeConfigSpec`, two `defineListAllowEmpty` overload seams.
Fabric: `client.WikiLoader` (implements `client.LoaderBridge`: hovered slot, fluid name) -> `FabricCompat`; `ModList`, `FMLPaths`, `ModConfigSpec`, `FluidStack` shims are staged **unchanged from `../fabric-26.2`** (no copy).

## Background

`ScreenBridge.extractRenderState` draws `extractBackground` (vanilla `renderBackground`: dimmed world, or dirt over the title screen) before the widgets, as 26.x does. 1.20.1's own `Screen.render` draws none, and the browser screen over the title screen then repainted over its previous frame (hall of mirrors), as 1.12.2 and 1.7.10 once did. Compiled-only here: not yet seen in game.

## Documented differences from NeoForge 26.2

| Feature                         | NeoForge 26.2                                  | 1.20.1                                                                             | Reason                                                      | Solvable later?                        |
|---------------------------------|------------------------------------------------|------------------------------------------------------------------------------------|-------------------------------------------------------------|----------------------------------------|
| Horizontal wheel in the browser | tilt wheel scrolls sideways                    | not delivered (vertical only)                                                      | 1.20.1 `Screen.mouseScrolled` has no X delta                | Yes (mixin on `MouseHandler.onScroll`) |
| Click count                     | Minecraft's double-click flag is a lower bound | flag always false; `ClickCounter` alone counts (double/triple still work)          | no flag in 1.20.1                                           | No need                                |
| Mouse modifiers                 | from the event                                 | read from the keyboard at the event                                                | 1.20.1 mouse callbacks carry none                           | n/a                                    |
| In-game config screen           | `ConfigurationScreen`                          | none on both; edit `config/integratedntwiki-client.toml` (same file/keys/defaults) | no config-screen API in Forge 1.20.1 / Fabric               | Yes (Mod Menu / custom screen)         |
| Fabric key modifiers            | n/a                                            | Ctrl+H, Alt+H, Alt+U chords are defaults; a rebind drops the modifier              | vanilla key mappings have no modifier (same as Fabric 26.2) | Partly                                 |
| Forge key modifiers             | modifier mappings                              | same as NeoForge (Forge 1.20.1 has them)                                           | -                                                           | -                                      |
| Frame hook                      | `RenderFrameEvent.Pre`                         | Forge `RenderTickEvent` START; Fabric mixin at head of `Minecraft#runTick(Z)V`     | no frame event in Fabric API                                | verify in game                         |
| Fluid names on Fabric           | `FluidType` description                        | `FabricCompat.fluidName` (same fallback chain as Fabric 26.2)                      | no fluid types                                              | depends on NTM lang keys               |
| Global hotkey                   | FFM                                            | JNA, 64-bit Windows only                                                           | Java 17                                                     | no                                     |
| Key category                    | `Identifier` category                          | string `key.category.integratedntwiki.key` (same lang entry)                       | 1.20.1 categories are strings                               | n/a                                    |

## Phase 11 sync (done)

The shared code uses `WikiKeys.OPEN_CONTROL_LIST`, `WikiKeys.OPEN_DESKTOP_SHELL`, `WikiKeys.modifierMask(KeyMapping)`, `WikiKeys.keyText(KeyMapping)` and
`WikiKeys.consume(KeyMapping)` (see `DEV_HISTORY.md` (Phase 11)). Both loader `WikiKeys` now provide them: Forge 1.20.1 mirrors the NeoForge 26.2 class (modifier mappings,
string category, `KeyModifier.CONTROL` only: 1.20.1 has no `CONTROL_OR_COMMAND`), Fabric 1.20.1 mirrors the Fabric 26.2 class (default-modifier map; the key map
text writes the modifier in front, "Alt + K"). `ControlSource` reads `Options.keyMappings`, `KeyMapping.same`, `getTranslatedKeyMessage` (all exist in 1.20.1).
The desktop session config value is a plain string (`ConfigValue<String>.set/save`, available in `ForgeConfigSpec`).
Seam counts were re-simulated against the current shared sources (shared tree + the `mcef` submodule at its pinned commit): all 24 Forge and 19 Fabric seams match
their declared counts.

## NOT verified (no network and no Minecraft/Forge/Fabric jars in the authoring environment)

Nothing here has been compiled against Minecraft 1.20.1, Forge or Fabric, and nothing has been run. Verified instead:
all staging seams match the current sources exactly (simulated for both loaders, counts as declared); all shared sources
and `java-cef` compile at Java 17 language level apart from the two replaced classes (only missing-dependency errors remain);
the Fabric 26.2 shims are Java 17 clean; every override in `ChromiumProofScreen`/`WikiScreen` matches a `ScreenBridge` method.
Still to confirm by building and playing:
- 1.20.1 API names written from knowledge, not from sources: `GuiGraphics.drawString/drawCenteredString/blit`, `NativeImage.setPixelRGBA`, `DynamicTexture(NativeImage)`, `TextureManager.register/release`, `EditBox.setFormatter`, `Minecraft.screen/setScreen`, `ResourceLocation` being non-final (`Identifier extends it`), `KeyMapping.matches(int,int)`.
- Forge: `ForgeConfigSpec.defineListAllowEmpty(String, List, Predicate)`, `TickEvent.RenderTickEvent` firing every frame, `FMLJavaModLoadingContext` constructor injection on 47.4.28.
- Fabric: Fabric API screen/keybinding signatures, `Minecraft#runTick(Z)V` mixin target, `IIngredientHelper#getResourceLocation` in JEI 15.20.
- Minecraft 1.20.1 ships commons-compress, commons-io, JNA (used by `MCEFDownloader`, `GlobalHotkey`) and `java.net.http` is present in its bundled runtime.
- JEI version `15.20.0.112` and the template/MDK Loom/Fabric API versions are copied or assumed, not resolved.
- java-cef natives: the downloader targets the same `jcef_commit`; the 1.20.1 runs have not exercised it.

## Phase 7 (controller support)

Wired like NeoForge 26.2 (`DEV_HISTORY.md` (Phase 7), "Other targets"); not built or run here, no hardware.
- `client/ScreenPadTarget` is replaced here (and staged by `common-1.21.1`): same behaviour as the 26.2 class, over the compat `KeyEvent` / `MouseButtonEvent`; the pointer reads `mouseHandler.xpos()/ypos()`
  and moves the cursor with `glfwSetCursorPos(window.getWindow(), ...)`. Not verified: `Window.getWindow()` on 1.21.1 (it is `getWindow()` on 1.20.1; 1.21.1 was not read).
- Seam counts changed because of the new shared sources: `GuiGraphicsExtractor` 4 -> 5, Forge `FMLPaths` 2 -> 3, Forge `ModConfigSpec` 32 -> 38.
- Diagnostics: `ForgeEventBridge` / `FabricEventBridge` / NeoForge 1.21.1's `NeoForgeEventBridge` call `PadDiagnostics.key` for press and release and `PadDiagnostics.render` after the screen (under the same z-lift as the tooltips).
  Fabric API 0.92's `allowKeyRelease(screen, key, scancode, modifiers)` was written from memory, not read.
- LWJGL 3.3.1 (1.20.1) has `glfwGetGamepadState`; if a platform's GLFW build is older, the reader reports the pad as unusable instead of failing.

## Seam count after the shared shell size (`desktopShellScale` removed)

Forge `ModConfigSpec` 38 -> 37: the shared `WikiConfig` lost its `desktopShellScale` value (the desktop window now reads `shellScale`).

## `desktop.GameWindowLayering` (desktop browser above a fullscreen game)

Replaced for 1.20.1 and 1.21.1 (`common-1.20.1/src/main/java/.../desktop/GameWindowLayering.java`, staged by 1.21.1 through `integratedntwikiFrom1201`). The 26.2 class calls
`SetWindowPos` through `java.lang.foreign` (not stable on Java 17, preview on Java 21); this one makes the same call through JNA, like `GlobalHotkey`, and finds the game window with
`glfwGetCurrentContext()` / "has a monitor" instead of the 26.x `Window` API. Same behaviour, **unbuilt and untested in game**.
