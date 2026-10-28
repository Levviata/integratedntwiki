# Minecraft 1.21.1 targets (NeoForge + Fabric): how they reuse the NeoForge 26.2 code

> **Test status update (2026-10-28):** NeoForge 1.21.1 and Fabric 1.21.1 builds with Gradle and was tested in game by the owner. The "NOT verified", "unbuilt", "nothing was run in game" and "no hardware" statements below describe the authoring environment and are kept as the record of the assumptions that were made then; they are not the current test state. The desktop browser staying above a fullscreen game (`GameWindowLayering`) and the window closing when the client stops are implemented but **not yet tested in game**. The controller itself was only tried with a PS5 (DualSense) pad on NeoForge 26.2, so it is untested on this target; Xbox and Switch 2 are untested everywhere.

NeoForge 26.2 (`../src`, `../build.gradle`, ...) is authoritative and **not modified**. `neoforge-1.21.1/` and `fabric-1.21.1/` are
standalone Gradle builds (Java 21) that compile the same shared sources through `common-1.21.1/staging.gradle`, `common-1.21.1/` and a small
loader layer. Build: `cd neoforge-1.21.1 && ./gradlew build` / `cd fabric-1.21.1 && ./gradlew build`. Both need `../java-cef` like the other targets.
This is the 1.20.1 pattern (`../common-1.20.1/COMPAT.md`) applied to 1.21.1; the 1.20.1 compat files that are identical are compiled from there, not copied.

> **CI update (2026-10-24):** the GitHub Actions workflow `build.yml` compiled and packaged this target successfully (run 40131378197), so the version numbers, plugin ids and seam counts below are confirmed to resolve and compile. Gameplay was not run; the "NOT verified" list below now applies to runtime behaviour only.

## Layer map (PORTING_GUIDELINE §5/§6)

| Layer                   | Where                                                          | What                                                                                                                       |
|-------------------------|----------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------|
| Project-wide common     | `../src/main/java` (staged, unchanged except seams)            | browser shell, MCEF/JCEF, wiki logic, config definition, targets, events, screens                                          |
| Minecraft 1.21.1 common | `common-1.21.1/`                                               | `compat/ScreenBridge`, `compat/GuiGraphicsExtractor`, `mcef/MCEFRenderer`, `staging.gradle`                                |
| Reused from 1.20.1      | `../common-1.20.1` (staged by file list)                       | `compat/KeyEvent, MouseButtonEvent, CharacterEvent, RenderPipelines, event/*`, `client/KeyChords`, JNA `GlobalHotkey`       |
| Loader-specific         | `neoforge-1.21.1/src`; Fabric: `../fabric-1.20.1/src` (unchanged) | NeoForge: entry point, `WikiKeys`, `NeoForgeEventBridge`. Fabric: the 1.20.1 loader layer (entry, `WikiKeys`, `JeiHover`, bridge, `FabricCompat`, 2 mixins) |
| Fabric shims            | `../fabric-26.2/src` (4 files, unchanged)                      | `FMLPaths`, `ModList`, `ModConfigSpec`, `FluidStack` stand-ins                                                             |

## Replaced shared classes (same FQN, excluded from staging)

| Class                                  | Target      | Why                                                                                                                    |
|----------------------------------------|-------------|------------------------------------------------------------------------------------------------------------------------|
| `mcef.MCEFRenderer`                    | both        | 1.21.1 texture API (`new DynamicTexture(NativeImage)`, `setPixelRGBA`, `ResourceLocation`); behaviour identical        |
| `shell.desktop.GlobalHotkey`           | both        | uses `java.lang.foreign`, still a preview API on Java 21; same Win32 calls via JNA (the 1.20.1 file)                   |
| `IntegratedNTWiki`, `client.WikiKeys`  | each loader | entry point / key mappings with 1.21.1 types (string category, `matches(key, scancode)`)                               |
| `client.jei.JeiHover`                  | Fabric      | JEI's Fabric fluid ingredient type (the 1.20.1 Fabric file)                                                            |

## Seams (see `staging.gradle`)

Same list as 1.20.1 with three differences: `Identifier` -> `ResourceLocation` is a plain rename (11 matches; since 1.21 `ResourceLocation` is final with a private
constructor, so the 1.20.1 subclass stand-in is impossible), no `FMLPaths` / `ModList` / `ModConfigSpec` / `FluidStack` seams (NeoForge 1.21.1 has them under the same names; Fabric uses the shims),
and no `defineListAllowEmpty` seams (NeoForge 1.21.1's `ModConfigSpec` has the supplier overload, verified in the NeoForge 1.21.1 source).
`.gui.screen()` (7) / `.gui.setScreen(` (6) -> `.screen` / `.setScreen(` as on 26.1.2, `addFormatter` -> `setFormatter`, `setPixelABGR` -> `setPixelRGBA`, `DynamicTexture(id::toString, image)` -> `DynamicTexture(image)`,
event imports -> `compat.event` (NeoForge's real events are bridged by `NeoForgeEventBridge`, because 1.21.1's `ScreenEvent.KeyPressed` has no `KeyEvent`).
Fabric adds the two `WikiTargets` seams of the other Fabric targets.

## Documented differences from NeoForge 26.2

| Feature              | NeoForge 26.2                                            | 1.21.1                                                                                    | Reason                                                       | Solvable later? |
|----------------------|----------------------------------------------------------|-------------------------------------------------------------------------------------------|--------------------------------------------------------------|-----------------|
| Click count          | Minecraft's double-click flag is a lower bound           | flag always false; `ClickCounter` alone counts (double/triple still work)                 | no flag in 1.21.1                                            | No need         |
| Mouse modifiers      | from the event                                           | read from the keyboard at the event                                                       | 1.21.1 mouse callbacks carry none                            | n/a             |
| Key category         | `Identifier` category                                    | string `key.category.integratedntwiki.key` (same lang entry)                              | 1.21.1 categories are strings                                | n/a             |
| NeoForge key modifier| `CONTROL` / `CONTROL_OR_COMMAND`                         | `CONTROL` only                                                                            | no `CONTROL_OR_COMMAND` in NeoForge 1.21.1 `KeyModifier`    | n/a             |
| Global hotkey        | FFM                                                      | JNA, 64-bit Windows only                                                                  | `java.lang.foreign` is a preview API on Java 21              | no              |
| Fabric: config screen, key modifiers, frame hook, fluid names | see `fabric-26.2/COMPAT.md`        | same as `common-1.20.1/COMPAT.md` (frame hook: mixin at the head of `Minecraft#runTick(Z)V`) | no config-screen / modifier / frame APIs on Fabric          | partly          |

Not a difference any more (it is one on 1.20.1): the horizontal wheel is delivered, because 1.21.1's `Screen#mouseScrolled` has the X delta.

## What was verified (and what was not)

Read in the NeoForge 1.21.1 source (tag branch `1.21.1`): `ModConfigSpec.defineListAllowEmpty(String, List, Supplier, Predicate)`, `KeyModifier` (CONTROL, SHIFT, ALT, NONE), the `KeyMapping` constructors, `ClientTickEvent.Post`, `RenderFrameEvent.Pre`,
`ScreenEvent.KeyPressed` (`getKeyCode/getScanCode/getModifiers`), `IConfigScreenFactory`, `ConfigurationScreen(ModContainer, Screen)`; the `Screen.render` patch (calls `renderBackground` first), the 4-argument `mouseScrolled` override, `getPixelRGBA`, `new DynamicTexture(NativeImage)`.
Read in the primers: `ResourceLocation` final since 1.21 (primers/1.21). Seam counts were simulated against the current sources (17 NeoForge, 19 Fabric, all match).

**NOT verified:** nothing has been compiled or run (no network to Mojang/Maven hosts and no jars in the authoring environment). To confirm by building and playing:
- Vanilla 1.21.1 members written from knowledge, not from sources: `GuiGraphics.drawString/drawCenteredString/blit(ResourceLocation, int, int, float, float, int, int, int, int)`, `Screen.renderBackground(GuiGraphics, int, int, float)` being overridable, `TextureManager.register/release`, `EditBox.setFormatter`, `Minecraft.screen`, `KeyMapping.matches(int, int)`, `Entity.pick(double, float, boolean)`.
- Fabric: Fabric API signatures (`ScreenKeyboardEvents.allowKeyPress`, `KeyBindingHelper`), the `Minecraft#runTick(Z)V` mixin target and the `hoveredSlot` accessor on 1.21.1, `IIngredientHelper#getResourceLocation` in JEI 19.
- Versions: NeoForge `21.1.235` and `net.neoforged.moddev 2.0.148` (from the MDK / the 26.2 build), Fabric `loom 1.18-SNAPSHOT`, loader `0.19.5`, Fabric API `0.116.17+1.21.1` (from the Fabric example mod `1.21.1` branch), JEI `19.69.0.457` (newest on maven.blamejared.com).
- The bundled `commons-compress`, `commons-io`, JNA (used by `MCEFDownloader`, `GlobalHotkey`) in 1.21.1's runtime, as for 1.20.1.

## Phase 7 (controller support)

Wired like NeoForge 26.2 (`DEV_HISTORY.md` (Phase 7), "Other targets"); not built or run here, no hardware.
- Shares the 1.20.1 `ScreenPadTarget` variant (listed in `integratedntwikiFrom1201`); `GuiGraphicsExtractor` seam count 4 -> 5.
- `NeoForgeEventBridge` (1.21.1) and the shared Fabric 1.20.1 bridge call `PadDiagnostics.key` / `render`; `ScreenEvent.KeyReleased.Pre` exposes `getKeyCode()` and `getModifiers()` on NeoForge 1.21.1 (assumed from `KeyPressed.Pre`, not read).
- See `common-1.20.1/COMPAT.md` for the rest.

## `desktop.GameWindowLayering`

The 1.20.1 JNA version (see `../common-1.20.1/COMPAT.md`), excluded from the shared sources and staged from `common-1.20.1` like `GlobalHotkey`.
