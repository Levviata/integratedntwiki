# Cross-Version Porting Guidelines

## 1. Purpose

The project is **one feature set implemented across multiple Minecraft versions and loaders**, not separate mods.

Ports must be repeatable, maintainable, and behaviorally consistent. A port must not become an independent fork.

**NeoForge 26.2 is the authoritative behavioral reference.** Other targets are implementations of that behavior.

If no ports have been started, you can identify the current project as NeoForge 26.2.

---

## 2. Supported Targets

| Loader   | Minecraft Version | Priority | Role              |
|----------|-------------------|----------|-------------------|
| NeoForge | 26.2              | **Very High** | **Authoritative** |
| Fabric   | 26.2              | **High** | Supported         |
| NeoForge | 26.1.2            | Low      | Supported         |
| Fabric   | 26.1.2            | Low      | Supported         |
| NeoForge | 1.21.1            | Low      | Supported         |
| Fabric   | 1.21.1            | Low      | Supported         |
| Forge    | 1.20.1            | **High** | Supported         |
| Fabric   | 1.20.1            | **High** | Supported         |
| Cleanroom | 1.12.2           | **Very High** | Supported         |
| Forge    | 1.7.10            | **Very High** | Supported         |

This table is the authoritative supported-target list.

---

## 3. Authority and Behavioral Parity

The **NeoForge 26.2 implementation is authoritative** for:

- Feature behavior and workflows
- Keybind semantics
- UI/UX behavior
- Browser behavior
- Configuration concepts
- Data requirements
- Application logic
- Intended interactions

Ports must reproduce this behavior as closely as the target technically allows.

**Do not mechanically copy code. Adapt the implementation to the target API.**

When sources disagree, use this priority:

1. NeoForge 26.2 defines intended behavior.
2. Project documentation provides additional requirements.
3. Target Minecraft/loader APIs determine how that behavior can be implemented.
4. Existing target implementations are implementation references, not behavioral authorities.
5. Compilation convenience never justifies changing intended behavior.

If exact behavior is impossible, implement the closest technically appropriate equivalent and document the difference.

Do not silently remove functionality.

---

## 4. Protected Authoritative Target

> **Note (2026-10-28):** this rule is the policy for porting work. In practice NeoForge 26.2 `src/` has been edited directly by the maintainer's decision since Phase 11 (and in every 1.1.0 / 1.2.0 feature: snapping, scroll bars, compact tabs, cursors ...), with the other targets following through the shared sources and staging seams. The "Protected" label in `PORTING_MATRIX.md` was changed to "Reference (authoritative)" accordingly.

Before making changes, identify the files/directories belonging exclusively to NeoForge 26.2. Treat these paths as protected. Do not include them in edits, refactors, formatting changes, automated replacements, or generated changes unless the task explicitly targets 26.2.

When working on another target:

(NeoForge 26.2)
- Inspect 26.2 freely.
- Compare behavior against 26.2 freely.
- Use 26.2 as the behavioral reference.
- Do not modify 26.2 files.
- Do not refactor 26.2 to facilitate another target.
- Do not extract or reorganize 26.2 code to facilitate another target.
- Do not make unrelated 26.2 fixes as part of a port.

The shared porting architecture must be built around the protected implementation, not by changing it.

---

## 5. Architecture and Maintenance Hierarchy

Targets should share implementation where this reduces **total maintenance effort**. Minimum file count is not the goal.

Use this hierarchy by **specificity**, not as a mandatory dependency graph:

```text
Project-Wide Common
        ↓
Minecraft-Version Common
        ↓
Loader-Specific
        ↓
Target-Specific
```

Place code at the **highest layer that can contain it correctly without unnecessary coupling**.

### Project-Wide Common
Logic independent of Minecraft version and loader: feature/application logic, data handling, configuration semantics, browser/wiki and search logic, input semantics, and portable UI state/navigation.

### Minecraft-Version Common
Implementation shared by loaders using the same Minecraft version, including version-specific Minecraft APIs, rendering/screens/input, registries/networking, Minecraft integration, and Minecraft-version-specific MCEF integration.

### Loader-Specific
Functionality tied to Forge, Fabric, or NeoForge: initialization, events/keybinds, registries, lifecycle/networking, configuration, and client integration. Share across Minecraft versions only when APIs are sufficiently compatible.

### Target-Specific
Code tied to one exact Minecraft + loader combination that cannot reasonably be isolated above this layer, such as unique APIs, lifecycle/window integration, dependencies, workarounds, or MCEF integration. Keep this layer as small as practical.

### Placement Rule
Ask in order:
1. Can the code be independent of Minecraft and loader APIs?
2. If not, can it be shared by loaders for this Minecraft version?
3. If not, can it be shared by this loader across compatible versions?
4. If not, is it genuinely target-specific?

Do not force sharing when it makes compatibility fragile or harder to maintain. Do not duplicate logic merely because target-specific code is faster to write.

## 6. Version Sharing

Prefer a common implementation shared by closely related Minecraft versions when their APIs and behavior are sufficiently compatible.

If version differences make shared code fragile, overly complex, or likely to cause regressions, use a separate common layer per Minecraft version.

For example:

```text
Port Code
   │
   ├── 1.20.1 Common
   │      ├── Forge
   │      └── Fabric
   │
   ├── 1.21.1 Common
   │      ├── NeoForge
   │      └── Fabric
   │
   └── 26.1.2 Common
          ├── NeoForge
          └── Fabric
```

Do not force versions to share code merely because they are numerically close.

Do not introduce abstractions that make version differences harder to understand or maintain.

---

## 7.1 Porting Decision Rules

### A. Do Not Guess
Do not invent API behavior, dependency compatibility, or target capabilities. Inspect source, mappings, documentation, build configuration, or existing implementations first. If uncertainty remains, state it rather than guessing.

### B. Do Not Silently Fix NeoForge 26.2
During normal ports, preserve NeoForge 26.2 behavior. Do not silently fix suspected bugs or change the reference; report suspected issues separately unless a NeoForge 26.2 change is explicitly requested.

### C. Keep Port Scope Narrow
Modify only what is needed for the target. Avoid unrelated cleanup, modernization, formatting, renaming, refactoring, or dependency changes unless required or explicitly requested.

### D. Control Dependencies
Do not upgrade, downgrade, replace, or remove dependencies merely to match another target. Any dependency change needs a target-specific reason.

### E. Treat Build Configuration as Target Code
Build files, loader metadata, mappings, mixins, access/run configuration, generated resources, and dependency declarations are part of the target. Change them only when required and justified.

### F. Default Port Order
Unless the task specifies otherwise, prioritize:
1. NeoForge 26.2 — authoritative and protected.
2. Fabric 26.2.
3. Forge/Fabric 1.20.1.
4. Cleanroom 1.12.2 (the only 1.12.2 loader: CleanroomModTemplate layout).
5. Forge 1.7.10.
6. NeoForge/Fabric 26.1.2.
7. NeoForge/Fabric 1.21.1.

This is a default order, not a restriction on explicitly requested targets.

## 7. Compatibility Boundary

The preferred dependency direction is:

```text
Feature/Application Logic
          │
          ▼
     Common Layer
          │
          ▼
Version Compatibility
          │
          ▼
Loader / Target Integration
          │
          ▼
Minecraft / Loader API
```

The exact number of layers may vary by target.

The important rule is that version- or loader-specific APIs should not leak unnecessarily into shared feature logic.

When multiple targets perform the same conceptual operation through different APIs, use a small compatibility interface or adapter when it genuinely reduces duplication or isolates the API difference.

---

## 8. MCEF and Browser Runtime

MCEF is **Minecraft-version-specific** and must be ported for every supported Minecraft version.

The browser/wiki logic must communicate with MCEF through a browser runtime boundary rather than directly depending on a particular MCEF implementation.

Conceptually:

```text
Common Browser/Wiki Logic
          │
          ▼
Browser Runtime Interface
          │
          ▼
Minecraft-Version MCEF
          │
     ┌────┴────┐
     ▼         ▼
Loader      Loader
Integration Integration
```

A Minecraft-version MCEF implementation may support multiple loaders when technically appropriate.

MCEF itself should therefore be shared across loaders where possible, while loader-specific integration remains in the appropriate loader/target layer.

Do not assume MCEF from one Minecraft version is directly portable to another.

---

## 9. Target Priority

Very-high-priority targets are:

- NeoForge 26.2
- Cleanroom 1.12.2
- Forge 1.7.10

High-priority targets (all of the very-high ones count as high-priority wherever this guideline says "high-priority") are:

- NeoForge 26.2
- Fabric 26.2
- Forge 1.20.1
- Fabric 1.20.1
- Cleanroom 1.12.2
- Forge 1.7.10

Low-priority targets are:

- NeoForge 26.1.2
- Fabric 26.1.2
- NeoForge 1.21.1
- Fabric 1.21.1

Low-priority support must not require disproportionate architectural, maintenance, or development cost from high-priority targets.

If supporting a low-priority target would require disproportionate cost or architectural compromise that harms a high-priority target, the low-priority target may be marked `Unsupported` with the reason documented.

This does not permit omitting difficult work from high-priority targets.

---

## 10. Porting Workflow

When porting from NeoForge 26.2 to another target:

### 1. Inspect

Before editing:

- Inspect the repository structure.
- Identify the NeoForge 26.2 implementation.
- Identify existing compatibility layers.
- Identify the target version and loader.
- Check existing implementations of similar functionality.
- Read relevant porting documentation and the matrix.

Do not begin by modifying files simply because they fail to compile. First understand the failure in the context of the target architecture and authoritative implementation.

### 2. Understand Behavior

Determine:

- Inputs
- Outputs
- State
- Configuration
- User-facing behavior
- UI/UX
- Interactions with other features

### 3. Identify Dependencies

Determine:

- Minecraft-version APIs
- Loader APIs
- Client/server boundaries
- Rendering/input/networking/registry APIs
- Third-party dependencies
- MCEF dependencies

### 4. Map APIs

Find the appropriate target equivalents.

Do not assume similarly named APIs behave identically.

### 5. Implement

- Reuse common logic.
- Reuse existing compatibility solutions where appropriate.
- Add version/loader/target-specific code where necessary.
- Keep differences isolated.
- Do not modify the protected NeoForge 26.2 implementation.
- Do not rewrite unrelated working code.

### 6. Build and Test

- Build the target.
- Launch it where practical.
- Exercise the affected feature.
- Test relevant edge cases.
- Test keybinds and UI where applicable.
- Test configuration where applicable.
- Test interactions with related features.

Compilation is necessary but not sufficient.

### 7. Compare

Compare the target against NeoForge 26.2:

- Same operation?
- Same inputs?
- Same expected result?
- Same user-facing behavior?
- Any missing functionality?
- Any unintended behavioral changes?
- Any target workaround leaking into shared behavior?

### 8. Document

For unavoidable differences, record:

- Feature
- Intended NeoForge 26.2 behavior
- Target behavior
- Technical reason
- Whether the limitation may be solvable later

### 9. Update

Update the porting matrix and relevant documentation.

### 10. Review

Ask:

> "Will this make the next port easier or harder?"

Prefer changes that reduce future porting and maintenance cost.

---

## 11. Porting Matrix

Maintain a matrix covering every supported target.

Recommended statuses:

- `Complete` — implemented, builds, tested, and has no known unresolved behavioral differences.
- `Adapted` — implemented and tested, with documented target-required differences.
- `In Progress` — implementation underway.
- `Not Started` — not yet implemented.
- `Blocked` — cannot currently proceed because of a known technical, dependency, or project issue.
- `Unsupported` — cannot reasonably be implemented on the target because required functionality is technically unavailable or supporting it would impose disproportionate cost on higher-priority targets.
- `Needs Testing` — implementation exists but has not been sufficiently verified.

`Unsupported` must not mean merely difficult, inconvenient, or time-consuming.

> **Note (2026-10-28):** `PORTING_MATRIX.md` uses the status word `Tested` (builds in CI and was played in game, differences documented in the target's `COMPAT.md`); it is not in this list. All ten targets are `Tested`.

The matrix is both a progress tracker and a porting reference. Use it to find existing solutions, known limitations, and changes that may need to propagate.

---

## 12. Feature Classification

### Fully Portable

Effectively identical implementation and behavior across targets.

### Adaptable

Same intended behavior, but implementation differs between targets.

### Modern-Only

Depends fundamentally on functionality unavailable on one or more older targets.

If an equivalent implementation is technically reasonable, it should still be ported.

### Limited

Available on the target but with unavoidable reduced or different behavior.

Document classifications when they materially affect future porting.

---

## 13. Avoid Port Drift

A supported target must not become an independently developed version of the project.

Avoid:

- Different feature semantics without technical justification.
- Different keybind semantics without technical justification.
- Different configuration meanings.
- Unnecessary UI/UX divergence.
- Duplicated logic that can diverge.
- Target-specific code leaking into shared code.
- Removing functionality because it is inconvenient to port.

When NeoForge 26.2 behavior changes, determine whether the change must propagate to other targets.

When a target requires a workaround, isolate it to that target whenever possible.

Existing target code does not become authoritative merely because it is easier to reuse.

---

## 14. Dependencies and Data

Treat dependencies as target-specific when their APIs or availability differ.

For relevant dependencies, consider:

- Required version
- Loader compatibility
- Minecraft-version compatibility
- Optional/required status
- Equivalent alternatives
- Required compatibility adapters

Do not assume a dependency available on NeoForge 26.2 works on another target.

Configuration should preserve the same conceptual settings across targets.

If configuration formats must differ:

- Preserve the same setting meanings.
- Isolate serialization differences.
- Document format differences.
- Provide migration where practical.

Avoid unnecessary version-specific data formats when a common representation is practical.

---

## 15. Client, Server, and Environment Boundaries

Every implementation must be understood as:

- Client-only
- Server-only
- Common
- Loader-specific
- Minecraft-version-specific
- Target-specific

Do not introduce client-only classes into common/server code.

Do not make a client feature depend on a server implementation merely because a particular version makes it convenient.

---

## 16. AI-Assisted Porting Rules

### MUST
- Inspect the repository before editing; identify the target version/loader and read the porting documentation and matrix.
- Identify the authoritative NeoForge 26.2 implementation and treat it as read-only unless explicitly asked to change NeoForge 26.2.
- Understand feature behavior and inspect existing compatibility solutions before editing.
- Preserve NeoForge 26.2 behavior wherever technically possible.
- Place new code at the highest appropriate layer in the architecture hierarchy.
- Isolate version-, loader-, and target-specific differences.
- Build and test the affected target where possible; compare its behavior against NeoForge 26.2.
- Update the porting matrix and document significant unavoidable differences.

### SHOULD
- Reuse abstractions and compatibility solutions when appropriate.
- Share code when doing so reduces total maintenance effort.
- Prefer small interfaces over broad abstraction systems.
- Keep workarounds at the narrowest applicable layer.
- Leave the project at least as portable as before the port.

### MAY
- Create version-common, loader-specific, or target-specific implementations.
- Introduce adapters when they genuinely isolate API differences.
- Refactor target code when required for the port or explicitly requested.

### MUST NOT
- Blindly copy code or patch compilation errors without understanding the API difference.
- Modify protected NeoForge 26.2 code during a normal port or refactor it to facilitate another target.
- Rewrite unrelated working code, duplicate common logic unnecessarily, or create redundant abstractions.
- Silently remove functionality or change user-facing behavior.
- Treat another target as authoritative over NeoForge 26.2.
- Leave target-specific workarounds undocumented.
- Claim completion solely because the target compiles.
- Guess when relevant information can be inspected.
- Make unrelated dependency, build, or modernization changes.

### Conflict Rule
When target code conflicts with NeoForge 26.2 behavior, treat the target code as suspect until the difference is explained by a target limitation or documented design decision. If it cannot be explained, preserve NeoForge 26.2 behavior.

## 17. Port Completion Checklist

A port is complete only when:

- [ ] NeoForge 26.2 behavior was inspected.
- [ ] Target version and loader were identified.
- [ ] Target architecture was inspected.
- [ ] Existing compatibility solutions were checked.
- [ ] Project-common, version-common, loader-specific, and target-specific responsibilities were identified.
- [ ] API differences were handled deliberately.
- [ ] Behavior matches NeoForge 26.2 where technically possible.
- [ ] Unavoidable differences have documented technical reasons.
- [ ] The target builds successfully.
- [ ] The affected functionality was tested.
- [ ] Relevant interactions were tested.
- [ ] The porting matrix was updated.
- [ ] New reusable compatibility patterns were documented.
- [ ] No unnecessary duplication or port drift was introduced.
- [ ] The protected NeoForge 26.2 implementation was not modified.
- [ ] The resulting architecture remains suitable for future ports.

---

## 18. Guiding Principle

The project should be treated as a **single feature set implemented across multiple Minecraft environments**, not as several unrelated mods.

Do not ask:

> "How do I make this code compile on this version?"

Ask:

> "How do I reproduce the authoritative behavior of this feature on this version while keeping the implementation maintainable and making the next port easier?"

**NeoForge 26.2 defines what the project should do.  
The other targets determine how that behavior is implemented.**

Every port should leave the project at least as portable as it was before the port began.

Adding a supported target must update the supported-target list, porting matrix, and relevant documentation.