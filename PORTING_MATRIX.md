# Porting Matrix

Targets and priorities are those of `PORTING_GUIDELINE.md` §2. Statuses: §11.

| Loader   | Minecraft | Priority | Role              | Status                                                  | Location / notes                                                                                                                                               |
|----------|-----------|----------|-------------------|---------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| NeoForge | 26.2      | High     | **Authoritative** | Reference (protected, unchanged)                        | `src/`, `build.gradle`                                                                                                                                         |
| Fabric   | 26.2      | High     | Supported         | Levviata: Partially tested, but seems to work as normal | `fabric-26.2/` — implemented (see `fabric-26.2/COMPAT.md`, "Not verified"). Adapted differences: no config screen, key modifiers, frame hook, fluid names      |
| NeoForge | 26.1.2    | Low      | Supported         | Not Started                                             |                                                                                                                                                                |
| Fabric   | 26.1.2    | Low      | Supported         | Not Started                                             |                                                                                                                                                                |
| NeoForge | 1.21.1    | Low      | Supported         | Not Started                                             |                                                                                                                                                                |
| Fabric   | 1.21.1    | Low      | Supported         | Not Started                                             |                                                                                                                                                                |
| Forge    | 1.20.1    | High     | Supported         | Needs Testing (never compiled)                          | `forge-1.20.1/` + `common-1.20.1/` (see `common-1.20.1/COMPAT.md`, "NOT verified"). Adapted: no config screen, no horizontal wheel                             |
| Fabric   | 1.20.1    | High     | Supported         | Needs Testing (never compiled)                          | `fabric-1.20.1/` + `common-1.20.1/` (see `common-1.20.1/COMPAT.md`, "NOT verified"). Adapted: no config screen, key modifiers, frame hook, no horizontal wheel |
| Forge    | 1.12.2    | High     | Supported         | Not Started                                             |                                                                                                                                                                |
| Forge    | 1.7.10    | High     | Supported         | Not Started                                             |                                                                                                                                                                |

## Reusable compatibility patterns (found while porting Fabric 26.2)

- **Shim, not fork:** where shared code imports a small loader API (paths, mod list, config spec, events), give the other
  loader a class with the *same FQN* so the shared file compiles unchanged. Config semantics stay single-sourced.
- **Staged sources:** a loader build stages `../src/main/java` minus replaced classes, then applies exact-match seams that fail
  the build when the shared file changes.
- **NeoForge-only members on vanilla classes** (`KeyMapping` modifiers, `AbstractContainerScreen#getSlotUnderMouse`,
  `Fluid#getFluidType`) are the real porting surface: scan `neoforge/patches` and `common/extensions` for them before compiling.
- Future cleanup that would help every port but needs a NeoForge 26.2 change (so not done here): move the loader touch points
  (`IntegratedNTWiki`, `WikiKeys`, the two `WikiTargets` seams) behind a small interface.

- **Phase 11 (controls key map, `openDesktopShell`, xmpp/mail dispatch, bundled favicon):** shared code, so every target only needs its own `WikiKeys`. Fabric 26.2 and Forge/Fabric 1.20.1 have the updated `WikiKeys`; the 1.20.1 staging seam counts were re-simulated against the current sources and all match. Still never compiled against Minecraft/Forge/Fabric.

- **Version-common layer (1.20.1):** `common-1.20.1/` holds 26.x-shaped stand-in types (`compat/`), a `ScreenBridge` and count-checked staging seams so Forge and Fabric 1.20.1 compile the shared screens unchanged; reuse this pattern for 1.21.1.
