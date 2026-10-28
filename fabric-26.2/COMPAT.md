# Fabric 26.2 target: how it reuses the NeoForge 26.2 code

> **Test status update (2026-10-28):** Fabric 26.2 builds with Gradle and was tested in game by the owner. The "NOT verified", "unbuilt", "nothing was run in game" and "no hardware" statements below describe the authoring environment and are kept as the record of the assumptions that were made then; they are not the current test state. The desktop browser staying above a fullscreen game (`GameWindowLayering`) and the window closing when the client stops are implemented but **not yet tested in game**. The controller itself was only tried with a PS5 (DualSense) pad on NeoForge 26.2, so it is untested on this target; Xbox and Switch 2 are untested everywhere.

The NeoForge 26.2 project (`../src`, `../build.gradle`, ...) is the authoritative implementation and is **not modified** by this
port. This folder is a standalone Gradle build that compiles those same sources plus the few Fabric-only files below.

Build: `cd fabric-26.2 && ./gradlew build` (Java 25). Output: `build/libs/integratedntwiki-fabric-26.2-<version>.jar`.

## Layer map (PORTING_GUIDELINE §5)

| Layer                            | Where                                          | What                                                                            |
|----------------------------------|------------------------------------------------|---------------------------------------------------------------------------------|
| Project-wide / MC-version common | `../src/main/java` (shared, unchanged)         | Everything: browser shell, MCEF, wiki logic, config definition, targets, events |
| Loader-specific (Fabric)         | `src/main/java/com/levviata/integratedntwiki/` | Entry point, key mappings, JEI hover, event bridge, 2 mixins                    |
| Compatibility shims (Fabric)     | `src/main/java/net/neoforged/...`              | Tiny stand-ins for the NeoForge types the shared code imports                   |
| Build-time seams                 | `build.gradle` `stageCommonSources`            | 2 call sites in `WikiTargets` rewritten in a staged copy                        |

## Replaced shared classes (same FQN, excluded from the staged copy)

| Class                 | Why it cannot be shared                                                                                                                                                                                            |
|-----------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `IntegratedNTWiki`    | `@Mod`, `ModContainer`, `ConfigurationScreen`, mod event bus are NeoForge-only. Fabric: `ClientModInitializer`                                                                                                     |
| `client.WikiKeys`     | The 6-argument `KeyMapping` constructor, `KeyConflictContext`, `KeyModifier`, `getKeyModifier()` are NeoForge additions to vanilla `KeyMapping`. Same public API, modifiers handled in the class (see differences) |
| `client.jei.JeiHover` | The platform fluid ingredient on Fabric is JEI's `IJeiFluidIngredient`, not NeoForge's `FluidStack`; converted to the shim `FluidStack`                                                                            |

## Shims (NeoForge FQN, Fabric implementation) — lets shared files compile **unchanged**

| Shim                                                                                                           | Shared file(s) that use it                | Backed by                                                                                                                                                                                                               |
|----------------------------------------------------------------------------------------------------------------|-------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `net.neoforged.fml.loading.FMLPaths`                                                                           | `mcef/MCEF`, `wiki/WikiCookies`           | `FabricLoader` game / config dir                                                                                                                                                                                        |
| `net.neoforged.fml.ModList`                                                                                    | `client/WikiEvents`, `client/WikiTargets` | `FabricLoader.isModLoaded`                                                                                                                                                                                              |
| `net.neoforged.neoforge.common.ModConfigSpec`                                                                  | `config/WikiConfig`                       | Small TOML-backed implementation of the builder/value API used. Same file name (`config/integratedntwiki-client.toml`), keys, defaults, ranges and invalid-value fallback as NeoForge, so config semantics cannot drift |
| `net.neoforged.neoforge.common.NeoForge` (+ `client.event.ScreenEvent`, `ClientTickEvent`, `RenderFrameEvent`) | `client/WikiEvents`                       | 3-event bus. Fed by `fabric/EventBridge` (`END_CLIENT_TICK`, `ScreenKeyboardEvents.allowKeyPress`) and `mixin/MinecraftMixin` (frame)                                                                                   |
| `net.neoforged.neoforge.fluids.FluidStack`                                                                     | `client/WikiTargets`                      | Holder of a vanilla `Fluid`                                                                                                                                                                                             |

Shims live in `net.neoforged.*` packages on purpose (the shared imports stay untouched). They must not be used alongside a
NeoForge-compat layer that ships the real classes.

## Build-time seams in `WikiTargets`

NeoForge patches two members into vanilla classes; Fabric has no equivalent, and the file cannot be edited. The staged copy
rewrites exactly these (build fails if either is not found exactly once):

| NeoForge-only call                                   | Replacement (`fabric/FabricCompat`)                                                  |
|------------------------------------------------------|--------------------------------------------------------------------------------------|
| `LoaderBridge.slotUnderMouse` (was a text seam)      | `WikiLoader` (Fabric version) -> `hoveredSlot(container)` via mixin accessor on `AbstractContainerScreen.hoveredSlot` |
| `source.getFluidType().getDescription().getString()` | `fluidName(source)`                                                                  |

## Documented differences from NeoForge 26.2 (PORTING_GUIDELINE §8)

| Feature               | NeoForge 26.2                                                                     | Fabric 26.2                                                                                                                   | Reason                                                                                                                        | Solvable later?                    |
|-----------------------|-----------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|------------------------------------|
| In-game config screen | Mods > IntegratedNTWiki > Config (`ConfigurationScreen`)                          | none; edit `config/integratedntwiki-client.toml` (read at start). In-browser settings (shell scale, markers) still save to it | Fabric has no config screen API; a screen needs a new dependency (e.g. Mod Menu + a config lib), not added without a decision | Yes (optional Mod Menu entrypoint) |
| Key modifiers         | Ctrl+H, Alt+H, Alt+U are modifier key mappings and can be rebound with a modifier | Default chords behave identically. After rebinding to another key the modifier requirement is dropped (plain key)             | Vanilla/Fabric key mappings have no modifier                                                                                  | Partly (custom controls UI)        |
| New keys (phase 11)   | `Alt+K` (controls key map) is a modifier mapping; `F10` (desktop window) is plain      | Same defaults; Alt+K follows the "modifier dropped after rebinding" rule; the key map lists it as "Alt + K" while on its default key | Same as above | Partly |
| Controls screen       | `H`, `Ctrl+H`, `Alt+H` do not show as conflicts                                   | Shown as conflicting (same default key)                                                                                       | Same                                                                                                                          | No                                 |
| Frame hook            | `RenderFrameEvent.Pre` just before `GameRenderer.render`                          | `Minecraft.renderFrame(Z)V` head: also runs on loading-screen frames                                                          | Fabric API has no frame event                                                                                                 | Likely harmless; verify in game    |
| Fluid names           | `FluidType` description                                                           | Tries `fluid_type.<ns>.<path>`, `block.…`, `fluid.…`, then the fluid's block name, then the path                              | Fabric has no fluid types                                                                                                     | Depends on NTM Fabric lang keys    |
| Config file watching  | Reloads on file change                                                            | Read once at start                                                                                                            | Not implemented in the shim                                                                                                   | Yes                                |

## Not verified (no network to Fabric/Mojang/Maven hosts in the authoring environment)

The Fabric module has **not been compiled or run**. Verified instead: the real `WikiConfig` compiles against the config shim and
passes a behavioural test (defaults, ranges, invalid values, lists, round-trip); the event-bus shim resolves the same method
references `WikiEvents` uses; Fabric API 26.2 signatures (`KeyMappingHelper`, `ScreenKeyboardEvents`, `ScreenEvents.BEFORE_INIT`,
`ClientTickEvents`, `Minecraft.renderFrame(Z)V`) and the 26.2 example-mod build versions were read from the FabricMC sources.
Still to confirm by building: JEI artifact `jei-26.2-fabric-api:30.39.0.233`, that vanilla 26.2 has no other NeoForge-only member
used by the shared screens (a scan of the NeoForge patches found only the two seams and `WikiKeys`), and
that the `renderFrame` hook runs every frame.

## Phase 7 (controller support)

Wired like NeoForge 26.2 (`DEV_HISTORY.md` (Phase 7), "Other targets"); not built or run here, no hardware.
- Controller input and the frame hook: shared classes, unchanged (`WikiEvents` already runs from `renderFrame`).
- Diagnostics: `EventBridge` also calls `PadDiagnostics.key` from `allowKeyPress`, registers `allowKeyRelease`, and `PadDiagnostics.render` from `afterExtract`.
  `allowKeyRelease(Screen, KeyEvent)` was checked against Fabric API 26.1 `ScreenKeyboardEvents`; the 26.2 branch was not read.
- Fabric 26.1.2 reuses this loader layer, so it gets the same hooks.

## Levviata

These comments take authority over any other "verification" or "test" comment. I have partially tested the mod, and it seems to work fine.

## Config shim: `define(String, T, Predicate<Object>)`

`ModConfigSpec.Builder` gained NeoForge's validated `define` overload (used by `nativesSource`), so the shared `WikiConfig` compiles unchanged on the Fabric targets.
