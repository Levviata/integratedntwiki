# Porting Matrix

Targets and priorities are those of `PORTING_GUIDELINE.md` §2. Statuses: §11.

| Loader   | Minecraft | Priority  | Role              | Status                                                  | Location / notes                                                                                                                                               |
|----------|-----------|-----------|-------------------|---------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| NeoForge | 26.2      | Very High      | **Authoritative** | Reference (protected, unchanged)                        | `src/`, `build.gradle`                                                                                                                                         |
| Fabric   | 26.2      | High      | Supported         | Levviata: Partially tested, but seems to work as normal | `fabric-26.2/` — implemented (see `fabric-26.2/COMPAT.md`, "Not verified"). Adapted differences: no config screen, key modifiers, frame hook, fluid names      |
| NeoForge | 26.1.2    | Low       | Supported         | Needs Testing (CI build passes; not run in game)                          | `neoforge-26.1.2/` + `common-26.1.2/` (see `common-26.1.2/COMPAT.md`). 2 seams, no adapted differences known                                                    |
| Fabric   | 26.1.2    | Low       | Supported         | Needs Testing (CI build passes; not run in game)                          | `fabric-26.1.2/` + `common-26.1.2/` + the loader layer of `fabric-26.2/` (see `common-26.1.2/COMPAT.md`). Same adapted differences as Fabric 26.2                |
| NeoForge | 1.21.1    | Low       | Supported         | Needs Testing (CI build passes; not run in game)                          | `neoforge-1.21.1/` + `common-1.21.1/` (see `common-1.21.1/COMPAT.md`). Adapted: no mouse modifiers/double-click flag, JNA global hotkey                          |
| Fabric   | 1.21.1    | Low       | Supported         | Needs Testing (CI build passes; not run in game)                          | `fabric-1.21.1/` + `common-1.21.1/` + loader layer of `fabric-1.20.1/` (see `common-1.21.1/COMPAT.md`). Adapted: no config screen, key modifiers, frame hook     |
| Forge    | 1.20.1    | High      | Supported         | Needs Testing (CI build passes; not run in game)                          | `forge-1.20.1/` + `common-1.20.1/` (see `common-1.20.1/COMPAT.md`, "NOT verified"). Adapted: no config screen, no horizontal wheel                             |
| Fabric   | 1.20.1    | High      | Supported         | Needs Testing (CI build passes; not run in game)                          | `fabric-1.20.1/` + `common-1.20.1/` (see `common-1.20.1/COMPAT.md`, "NOT verified"). Adapted: no config screen, key modifiers, frame hook, no horizontal wheel |
| Cleanroom | 1.12.2   | Very High      | Supported         | Needs Testing (CI build passes; not run in game)        | `cleanroom-1.12.2/` + `common-1.12.2/` (see `common-1.12.2/COMPAT.md`). CleanroomModTemplate layout, Java 25 / LWJGL 3 + LWJGL 2 input shim, no GLFW (compat `GLFW` translates keys). Adapted: no config screen, no horizontal wheel, default-arrow cursor only, JEI 4.x glue, fluid lookup by block name |
| Forge    | 1.7.10    | Very High | Supported         | Needs Testing (CI build passes; not run in game)        | `forge-1.7.10/` + `common-1.7.10/` (see `common-1.7.10/COMPAT.md`). GTNH ExampleMod1.7.10 layout (RetroFuturaGradle), Java 8 bytecode through JVM Downgrader with shaded API stubs. Adapted: key chords kept by the mod, per-frame key polling over screens, NEI instead of JEI, no global hotkey, no config screen |

## Reusable compatibility patterns (found while porting Fabric 26.2)

- **Shim, not fork:** where shared code imports a small loader API (paths, mod list, config spec, events), give the other
  loader a class with the *same FQN* so the shared file compiles unchanged. Config semantics stay single-sourced.
- **Staged sources:** a loader build stages `../src/main/java` minus replaced classes, then applies exact-match seams that fail
  the build when the shared file changes.
- **NeoForge-only members on vanilla classes** (`KeyMapping` modifiers, `AbstractContainerScreen#getSlotUnderMouse`,
  `Fluid#getFluidType`) are the real porting surface: scan `neoforge/patches` and `common/extensions` for them before compiling.
- Future cleanup that would help every port but needs a NeoForge 26.2 change (so not done here): move the loader touch points
  (`IntegratedNTWiki`, `WikiKeys`, the two `WikiTargets` seams) behind a small interface.

- **Phase 11 (controls key map, `openDesktopShell`, xmpp/mail dispatch, bundled favicon):** shared code, so every target only needs its own `WikiKeys`. Fabric 26.2 and Forge/Fabric 1.20.1 have the updated `WikiKeys`; the 1.20.1 staging seam counts were re-simulated against the current sources and all match. Every target builds in GitHub Actions (run 40131378197 on `ports-26.1.2-1.21.1`); none has been run in game.

- **Version-common layer (1.20.1):** `common-1.20.1/` holds 26.x-shaped stand-in types (`compat/`), a `ScreenBridge` and count-checked staging seams so Forge and Fabric 1.20.1 compile the shared screens unchanged; reuse this pattern for 1.21.1.

- **Minecraft-version layers added for the low-priority targets:** `common-26.1.2/` (only the 26.2 `Minecraft#screen` -> `Gui#screen` seam pair: NeoForge compiles unchanged, Fabric stages the `fabric-26.2` loader layer) and `common-1.21.1/` (1.20.1 pattern; `ResourceLocation` is final since 1.21, so `Identifier` is a text seam instead of a subclass; identical 1.20.1 compat files and the Fabric 1.20.1 loader layer are staged from there, not copied). Both were checked against the NeoForge primers and the NeoForge 1.21.1 source; CI build passes, not run in game.
- **Legacy layer (1.12.2):** `common-1.12.2/compat/` is a larger stand-in set than 1.20.1's (`Screen` over `GuiScreen`, `Minecraft` facade, `Component`, `Font`, widgets, `GLFW`, `NativeImage`/`DynamicTexture`) because 1.12.2 has no `Component`/widget/`GuiGraphics` model. The loader layer replaces six shared classes (entry point, keys, events, world picking, JEI); everything else is shared and reached by 25 count-checked seams.
- **Java 8 via JVM Downgrader (1.7.10):** the shared Java 17+ sources are compiled with the Java 25 toolchain and downgraded to class version 52 with the `java.*` backports shaded in (`java.net.http` is used by `WikiSession`). `tools/audit-jar.sh` (CI) checks class versions and that the stubs are in the jar. `common-1.7.10` stages sixteen compat files unchanged from `common-1.12.2` instead of copying them.
