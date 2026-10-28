# Minecraft 26.1.2 targets (NeoForge + Fabric): how they reuse the NeoForge 26.2 code

> **Test status update (2026-10-28):** NeoForge 26.1.2 and Fabric 26.1.2 builds with Gradle and was tested in game by the owner. The "NOT verified", "unbuilt", "nothing was run in game" and "no hardware" statements below describe the authoring environment and are kept as the record of the assumptions that were made then; they are not the current test state. The controller itself was only tried with a PS5 (DualSense) pad on NeoForge 26.2, so it is untested on this target; Xbox and Switch 2 are untested everywhere.

NeoForge 26.2 (`../src`, `../build.gradle`, ...) is authoritative and **not modified**. `neoforge-26.1.2/` and `fabric-26.1.2/` are
standalone Gradle builds (Java 25, like 26.2) that compile the same shared sources through `staging.gradle` with count-checked seams.
Build: `cd neoforge-26.1.2 && ./gradlew build` / `cd fabric-26.1.2 && ./gradlew build`. Both need `../java-cef` like the other targets.

> **CI update (2026-10-24):** the GitHub Actions workflow `build.yml` compiled and packaged this target successfully (run 40131378197), so the version numbers, plugin ids and seam counts below are confirmed to resolve and compile. Gameplay was not run; the "NOT verified" list below now applies to runtime behaviour only.

## Layer map (PORTING_GUIDELINE §5/§6)

| Layer                   | Where                                           | What                                                                                                                           |
|-------------------------|-------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| Project-wide common     | `../src/main/java` (staged)                     | browser shell, MCEF/JCEF, wiki logic, config definition, targets, events, screens                                              |
| Minecraft 26.1.2 common | `common-26.1.2/staging.gradle`                  | the 2 seams below; nothing else differs from 26.2                                                                              |
| Loader-specific         | NeoForge: none. Fabric: `../fabric-26.2/src`    | the NeoForge 26.2 loader classes compile unchanged; the Fabric 26.2 loader layer (entry, `WikiKeys`, `JeiHover`, bridge, mixins, `net.neoforged.*` shims) is staged unchanged |
| Target-specific         | `*/build.gradle`, `*/gradle.properties`, `fabric.mod.json` | versions, plugin setup, metadata                                                                                    |

## Seams (see `staging.gradle`)

| From                | To              | Count | Why                                                                                                                    |
|---------------------|-----------------|-------|------------------------------------------------------------------------------------------------------------------------|
| `.gui.screen()`     | `.screen`       | 10    | 26.2 moved the current screen from `Minecraft` to `Gui` (neoforged primers/26.2, "Gui Reorganization"); 26.1.x has `Minecraft#screen` |
| `.gui.setScreen(`   | `.setScreen(`   | 6     | same change: `Minecraft#setScreen` -> `Gui#setScreen`                                                                  |

The two former `WikiTargets` seams are now the `client.LoaderBridge` interface; Fabric replaces `client.WikiLoader` (see `fabric-26.2`).

## What was checked against the primers (and what was not)

Read in neoforged/.github `primers/26.1` and `primers/26.2`: everything the shared code imports from Minecraft (`GuiGraphicsExtractor`, `KeyEvent`,
`Identifier`, `RenderPipelines`, `KeyMapping`, `NativeImage`/`DynamicTexture`, `EditBox`, `Font` use) is either unchanged between 26.1 and 26.2 or only changed in a
way the mod does not call (Font draw methods, GPU formats, bind group layouts). `Minecraft#renderFrame` (Fabric mixin target) exists in 26.1 as a private method
(26.2 only made it public). The seam counts were simulated against the current sources (all match).

## Documented differences from NeoForge 26.2

None known. The Fabric differences of `fabric-26.2/COMPAT.md` (no config screen, key modifiers dropped after rebinding, frame hook, fluid names) apply unchanged.

## NOT verified (no network to Mojang/Maven hosts and no Minecraft/NeoForge/Fabric jars in the authoring environment)

Nothing has been compiled or run. Version numbers come from the NeoForgeMDKs MDK for 26.1.2 (`neo_version=26.1.2.107`), maven.fabricmc.net (Fabric API `0.155.3+26.1.2`),
the Fabric example mod "26.1" branch (`loom 1.17-SNAPSHOT`) and maven.blamejared.com (`jei-26.1.2-common-api:29.47.0.111`). To confirm by building:
- the primers are non-exhaustive: a 26.1.2-only API difference in a class the mod uses would show up as a compile error in the staged shared code;
- Loom `1.17-SNAPSHOT` vs the `1.18-SNAPSHOT` the 26.2 target uses, and `net.neoforged.moddev` `2.0.148` with NeoForge `26.1.2.107`;
- `jei-26.1.2-fabric-api` exists with the same version as the common API (the Fabric JEI hover variant needs it).
