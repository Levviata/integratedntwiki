# Porting Matrix

Targets and priorities are those of `PORTING_GUIDELINE.md` §2. Statuses: §11.

| Loader   | Minecraft | Priority  | Role              | Status                           | Location / notes                                                                                                                                               |
|----------|-----------|-----------|-------------------|----------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| NeoForge | 26.2      | Very High      | **Authoritative** | Reference (protected, unchanged) | `src/`, `build.gradle`                                                                                                                                         |
| Fabric   | 26.2      | High      | Supported         | Tested                           | `fabric-26.2/` — implemented (see `fabric-26.2/COMPAT.md`, "Not verified"). Adapted differences: no config screen, key modifiers, frame hook, fluid names      |
| NeoForge | 26.1.2    | Low       | Supported         | Tested                           | `neoforge-26.1.2/` + `common-26.1.2/` (see `common-26.1.2/COMPAT.md`). 2 seams, no adapted differences known                                                    |
| Fabric   | 26.1.2    | Low       | Supported         | Tested                           | `fabric-26.1.2/` + `common-26.1.2/` + the loader layer of `fabric-26.2/` (see `common-26.1.2/COMPAT.md`). Same adapted differences as Fabric 26.2                |
| NeoForge | 1.21.1    | Low       | Supported         | Tested                           | `neoforge-1.21.1/` + `common-1.21.1/` (see `common-1.21.1/COMPAT.md`). Adapted: no mouse modifiers/double-click flag, JNA global hotkey                          |
| Fabric   | 1.21.1    | Low       | Supported         | Tested                           | `fabric-1.21.1/` + `common-1.21.1/` + loader layer of `fabric-1.20.1/` (see `common-1.21.1/COMPAT.md`). Adapted: no config screen, key modifiers, frame hook     |
| Forge    | 1.20.1    | High      | Supported         | Tested                           | `forge-1.20.1/` + `common-1.20.1/` (see `common-1.20.1/COMPAT.md`, "NOT verified"). Adapted: no config screen, no horizontal wheel                             |
| Fabric   | 1.20.1    | High      | Supported         | Tested                           | `fabric-1.20.1/` + `common-1.20.1/` (see `common-1.20.1/COMPAT.md`, "NOT verified"). Adapted: no config screen, key modifiers, frame hook, no horizontal wheel |
| Cleanroom | 1.12.2   | Very High      | Supported         |  Tested                              | `cleanroom-1.12.2/` + `common-1.12.2/` (see `common-1.12.2/COMPAT.md`). CleanroomModTemplate layout, Java 25 / LWJGL 3 + LWJGL 2 input shim, no GLFW (compat `GLFW` translates keys). Adapted: no config screen, no horizontal wheel, system cursors through Cleanroom's SDL 3 (`CursorBackend`; fallbacks: Windows pixel cursors, drawn ones), JEI 4.x glue, fluid lookup by block name |
| Forge    | 1.7.10    | Very High | Supported         | Tested                     | `forge-1.7.10/` + `common-1.7.10/` (see `common-1.7.10/COMPAT.md`). GTNH ExampleMod1.7.10 layout (RetroFuturaGradle), Java 8 bytecode through JVM Downgrader with shaded API stubs. Adapted: key chords kept by the mod, per-frame key polling over screens, NEI instead of JEI, no global hotkey, no config screen, system cursors through bundled JNA on Windows (drawn ones elsewhere); desktop-above-fullscreen only with lwjgl3ify + Java 22+ (a no-op on plain LWJGL 2 / Java 8) |

Please read BUGS.md file for bugs list.

**Phase 7 (controller support)** (`PHASE7.md`): authoritative on NeoForge 26.2; ported in source to every other target (GLFW pad on the 26.x / 1.20.1 / 1.21.1 targets, **SDL 3** pad on Cleanroom 1.12.2, keyboard diagnostics only on Forge 1.7.10). The ports are unbuilt and unrun, and hardware-untested everywhere; see "Other targets" in `PHASE7.md`.

## Reusable compatibility patterns (found while porting Fabric 26.2)

- **Shim, not fork:** where shared code imports a small loader API (paths, mod list, config spec, events), give the other
  loader a class with the *same FQN* so the shared file compiles unchanged. Config semantics stay single-sourced.
- **Staged sources:** a loader build stages `../src/main/java` minus replaced classes, then applies exact-match seams that fail
  the build when the shared file changes.
- **NeoForge-only members on vanilla classes** (`KeyMapping` modifiers, `AbstractContainerScreen#getSlotUnderMouse`,
  `Fluid#getFluidType`) are the real porting surface: scan `neoforge/patches` and `common/extensions` for them before compiling.

- **Phase 11 (controls key map, `openDesktopShell`, xmpp/mail dispatch, bundled favicon):** shared code, so every target only needs its own `WikiKeys`. Fabric 26.2 and Forge/Fabric 1.20.1 have the updated `WikiKeys`; the 1.20.1 staging seam counts were re-simulated against the current sources and all match. Every target builds in GitHub Actions (run 40131378197 on `ports-26.1.2-1.21.1`); none has been run in game.

- **Version-common layer (1.20.1):** `common-1.20.1/` holds 26.x-shaped stand-in types (`compat/`), a `ScreenBridge` and count-checked staging seams so Forge and Fabric 1.20.1 compile the shared screens unchanged; reuse this pattern for 1.21.1.

- **Minecraft-version layers added for the low-priority targets:** `common-26.1.2/` (only the 26.2 `Minecraft#screen` -> `Gui#screen` seam pair: NeoForge compiles unchanged, Fabric stages the `fabric-26.2` loader layer) and `common-1.21.1/` (1.20.1 pattern; `ResourceLocation` is final since 1.21, so `Identifier` is a text seam instead of a subclass; identical 1.20.1 compat files and the Fabric 1.20.1 loader layer are staged from there, not copied). Both were checked against the NeoForge primers and the NeoForge 1.21.1 source; CI build passes, not run in game.
- **Legacy layer (1.12.2):** `common-1.12.2/compat/` is a larger stand-in set than 1.20.1's (`Screen` over `GuiScreen`, `Minecraft` facade, `Component`, `Font`, widgets, `GLFW`, `NativeImage`/`DynamicTexture`) because 1.12.2 has no `Component`/widget/`GuiGraphics` model. The loader layer replaces six shared classes (entry point, keys, events, world picking, JEI); everything else is shared and reached by 25 count-checked seams.
- **Java 8 via JVM Downgrader (1.7.10):** the shared Java 17+ sources are compiled with the Java 25 toolchain and downgraded to class version 52 with the `java.*` backports shaded in (`java.net.http` is used by `WikiSession`). `tools/audit-jar.sh` (CI) checks class versions and that the stubs are in the jar. `common-1.7.10` stages sixteen compat files unchanged from `common-1.12.2` instead of copying them.

## Session log: shell, cursors and window layering (2026-10)

Tested by the project owner in game unless marked otherwise.

| Change | NeoForge 26.2 | Other targets | Notes |
|--------|---------------|---------------|-------|
| Per-tab slowdown (hidden tabs told `WasHidden`, natives `mcef3`) | tested | shared (mcef) | natives revision bump: `jcef-patches/VERSION` + `MCEFDownloader.MCEF_NATIVES_REVISION` together |
| Compact tabs + all-tabs list button, scroll bars (click and drag), menu painted above the URL field | implemented | shared sources, no seam | the self-tests (`tools/ShellSelfTest.java`) cover the geometry only |
| `threadedChromiumLoop` default on for Windows only, `maxTabs` default 24 (max 48) | implemented | shared (`WikiConfig`) | |
| Desktop pump boost only when the game loop is measurably throttled | implemented | shared (`DesktopShell`) | the focus attribute is unreliable on Cleanroom (SDL) and the legacy shims: a wrong "unfocused" made the boost sleep in every frame |
| Chromium cursor shapes in the game window | GLFW (native) | 1.12.2: SDL 3 system cursors (tested); 1.7.10: user's Windows cursors through bundled JNA (tested); 1.20.1 / 1.21.1 / 26.1.2: GLFW | fallbacks everywhere else: Windows pixel cursors, then drawn `DrawnCursors` (original artwork). Text cursor on the image-cursor path picks a white or black variant from the page under the pointer |
| Desktop browser above a fullscreen game (Windows) | **not confirmed working on any target** (the owner reported it failing on 1.20.1, 1.21.1 and 26.1.2; 26.2 uses the same code as 26.1.2 and was not confirmed either). Now re-checks the real WS_EX_TOPMOST state and logs `Desktop browser above fullscreen: ...` lines; waiting for a log from a fullscreen test | see `common-<version>/COMPAT.md` and the task list of this session | 1.7.10 on plain LWJGL 2 / Java 8: no-op |

Owner's results (this session): Fabric 26.2 builds; NeoForge/Fabric 1.21.1 work; 1.7.10 works with its cursors; 1.12.2 cursors work. Reported, then changed in 551719d and later (compiled and self-tested only, not yet seen in game): the hand cursor over the *game* window while the desktop browser is open (the game window's cursor is reset when the desktop window takes the page); 1.20.1 repainting its background recursively (`ScreenBridge` now draws the vanilla background, as 1.12.2/1.7.10 do); fullscreen overlay on 1.20.1, 1.21.1 and 26.1.2 (diagnostics + re-demotion, cause not yet known); 26.2 NeoForge not logged in at start (session cookies are now persisted; cookie hand-over is logged).

