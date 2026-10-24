# Cross-Version Porting Guidelines

## Purpose

The project must be designed so that porting between supported Minecraft versions and mod loaders can be performed repeatedly, predictably, and with minimal manual rediscovery.

A port is **not** a one-time migration and must not become an independent fork that gradually diverges from the authoritative implementation.

The goal is to maintain **one project with multiple implementations of the same functionality**, with the 26.2 NeoForge implementation serving as the authoritative behavioral reference.

---

## Supported Targets

### Authoritative Source

The original/authoritative implementations are:

- NeoForge 26.2

This version contains all the behaviour that all ports must follow, it is the mother source code that is passed down.

The project must support:

| Loader   | Minecraft Version | Role              |
|----------|-------------------|-------------------|
| NeoForge | 26.2              | **Authoritative** |
| Fabric   | 26.2              | Supported target  |
| NeoForge | 26.1.2            | Supported target  |
| Fabric   | 26.1.2            | Supported target  |
| NeoForge | 1.21.1            | Supported target  |
| Fabric   | 1.21.1            | Supported target  |
| Forge    | 1.20.1            | Supported target  |
| Fabric   | 1.20.1            | Supported target  |
| Forge    | 1.12.2            | Supported target  |
| Forge    | 1.7.10            | Supported target  |

The exact APIs and architecture may differ substantially between these versions and loaders. The implementation should therefore be adapted rather than mechanically copied.

# MCEF and Browser Runtime Porting

MCEF is a **version-specific component** and must be ported independently for each supported Minecraft/loader target. It is the main library of the mod so its importance is critical.

MCEF must never be assumed to be directly portable between Minecraft versions.

The project should treat MCEF as a compatibility boundary:

```text
                    Common Browser/Wiki Logic
                              │
                              ▼
                    Browser Runtime Interface
                              │
        ┌─────────────────────┼─────────────────────┐
        │                     │                     │
        ▼                     ▼                     ▼
   MCEF 26.2             MCEF 26.1.2           MCEF 1.21.1
   NeoForge                NeoForge                NeoForge
        │                     │                     │
        └───────────────┬─────┴─────────────────────┘
                        │
                  Target-specific MCEF
                        │
              ┌─────────┼──────────┐
              ▼         ▼          ▼
           Fabric     Forge      Legacy
```

### Normal Porting Direction

The normal development and porting direction is:

```text
                         26.2
                    ┌──────┴──────┐
                    │             │
                NeoForge        Fabric
                    │             │
          ┌─────────┴─────────────┴─────────┐
          │                                   │
       26.1.2                              1.21.1
          │                                   │
          └──────────────┬────────────────────┘
                         │
                      1.20.1
                    ┌────┴────┐
                  Forge     Fabric
                    │
                 1.12.2
                    │
                 1.7.10
```

This describes the general relationship between targets, not a mandatory technical implementation path. A direct port is preferable whenever it is more appropriate.

The 26.2 NeoForge implementation is the primary source, which all other ports should refer to.

A legacy implementation may contain version-specific workarounds, but those workarounds must not redefine the intended behavior unless the target platform makes the original behavior technically impossible.

---

# 1. Core Porting Principles

## 1.1 Porting Must Be Repeatable

Every port must be performed using a process that can be repeated later.

Do not solve a version-specific problem through undocumented changes that only make sense for the current port.

If a compatibility problem is likely to appear again, document the solution and, where practical, turn it into a reusable compatibility pattern.

A future developer or AI agent should be able to read this document and the repository's porting documentation and understand:

- What the authoritative implementation is.
- Where common code belongs.
- Where version-specific code belongs.
- How APIs are adapted.
- Which features have known limitations.
- How to verify that a port remains behaviorally equivalent.

---

## 1.2 The 26.2 NeoForge Implementation Is the Behavioral Source of Truth

The 26.2 NeoForge implementation defines:

- Feature behavior.
- User-facing functionality.
- Keybind behavior.
- UI/UX behavior.
- Browser behavior.
- Configuration concepts.
- Data and content requirements.
- Application logic.
- Intended interactions and workflows.

All supported targets should reproduce this behavior as closely as the target version and loader allow.

If the target version cannot support a behavior exactly, implement the closest technically appropriate equivalent and document the difference.

Do not silently remove functionality.

---

## 1.3 Do Not Port Blindly

Do not simply copy source code into another target(s) and repeatedly patch compilation errors until the project builds.

This applies equally to modern targets such as 26.1.2 and 1.21.1 and to older targets such as 1.20.1, 1.12.2, and 1.7.10.

Before porting a feature:

1. Understand what the NeoForge 26.2 source code does, as it's the main building block of all ports.
2. Identify the Minecraft APIs it depends on.
3. Identify the loader APIs it depends on.
4. Determine which parts are platform-independent.
5. Determine which parts are Minecraft-version-specific.
6. Find the appropriate target-version equivalent.
7. Implement the equivalent behavior using the target API.
8. Test the result.
9. Record any unavoidable differences.

Compilation is not proof of a successful port.

A port is successful when its behavior is correct for the target environment. Regressions mean the port is not successful, so they must be avoided.

---

# 2. Architecture

## 2.1 Separate Common and Version-Specific Code

Where practical, divide implementation into three conceptual layers.

### Common Logic

Common code should contain functionality such as:

- Feature behavior.
- Application/business logic.
- Data handling.
- Configuration semantics.
- Browser/wiki logic.
- Search logic.
- Input semantics.
- UI state and navigation logic where the underlying concepts are portable.
- Other logic that does not inherently depend on a specific Minecraft/loader API.

### Loader-Specific Code

Loader-specific implementations contain functionality tied to:

- NeoForge.
- Fabric.
- Forge.

Examples include, but not limited to:

- Mod initialization.
- Event registration.
- Keybind registration.
- Registry registration.
- Loader-specific lifecycle hooks.
- Loader-specific networking.
- Loader-specific configuration APIs.

### Minecraft-Version-Specific Code

Minecraft-version-specific implementations contain APIs or behavior that changed between Minecraft versions.

Examples include:

- Rendering.
- GUI/screen APIs.
- Input APIs.
- Registries.
- Items, blocks, entities, and fluids.
- Networking.
- Client/window integration.
- Rendering pipelines.
- Lifecycle APIs.
- Other APIs that fundamentally changed between target versions.

Do not duplicate common functionality merely because an API differs.

When appropriate, introduce a small compatibility interface, adapter, or implementation boundary.

---

# 3. Compatibility Layer

When multiple targets need to perform the same conceptual operation through different APIs, prefer a compatibility abstraction.

For example:

```text
                Common Feature
                      │
                      ▼
             Compatibility Interface
                      │
       ┌──────────────┼──────────────┐
       ▼              ▼              ▼
     26.2           26.1.2         1.21.1
     impl             impl            impl
                                      │
                                   1.20.1
                                      │
                                   1.12.2
                                      │
                                   1.7.10
```

The common layer should describe **what needs to happen**.

The version-specific implementation should describe **how that version of Minecraft/loader makes it happen**.

Avoid exposing version-specific APIs throughout the common codebase unless there is no practical alternative.

Compatibility layers should remain small and purposeful. Do not create abstractions solely for the sake of abstraction.

---

# 4. Porting Workflow

When porting from 26.2 NeoForge to another target, follow this workflow.

## Step 1 — Inspect Before Editing

Before making changes:

- Inspect the existing project structure.
- Identify the authoritative NeoForge 26.2 implementation.
- Identify existing compatibility layers.
- Identify the target loader/version.
- Identify whether the target is NeoForge, Fabric, or Forge.
- Check whether another supported target already contains an equivalent adaptation.
- Read relevant existing porting documentation.
- Search for existing implementations of similar functionality.

Do not begin by modifying files simply because they fail to compile, work with the whole context.

## Step 2 — Identify Behavioral Requirements

For the feature being ported, determine:

- What it is supposed to do.
- What inputs it accepts.
- What outputs it produces.
- What user-facing behavior is expected.
- What state it maintains.
- What configuration affects it.
- What interactions with other features it has.

The 26.2 NeoForge implementation is the primary behavioral reference.

## Step 3 — Identify API Dependencies

For every relevant implementation component, determine:

- Minecraft-version APIs used.
- Loader APIs used.
- Client-only APIs.
- Server/common APIs.
- Rendering APIs.
- Input APIs.
- Networking APIs.
- Registry APIs.
- Third-party/library dependencies.

Separate these dependencies from the actual feature logic.

## Step 4 — Map APIs to the Target

Find the appropriate target-version equivalents.

Do not assume that similarly named APIs behave identically.

Where APIs differ:

- Adapt the implementation.
- Preserve the intended behavior.
- Keep the difference isolated.
- Reuse an existing compatibility abstraction if one exists.

## Step 5 — Implement

Implement the target-specific portion without unnecessarily changing common logic.

Prefer:

```text
Common behavior
      ↓
Target-specific adapter
      ↓
Target API
```

over:

```text
Entire feature duplicated for every target
```

## Step 6 — Build and Test

After implementation:

- Build the target.
- Launch the target where practical.
- Exercise the affected feature.
- Test relevant edge cases.
- Verify interactions with existing features.
- Verify keybinds and UI behavior where applicable.
- Verify configuration behavior where applicable.

A successful build is necessary but not sufficient.

## Step 7 — Compare Against the Authoritative Version

Check the port against 26.2.

Ask:

- Does it perform the same operation?
- Does it respond to the same inputs?
- Does it produce the same expected result?
- Does it preserve the same user-facing behavior?
- Did any functionality accidentally disappear?
- Did a version-specific workaround leak into common behavior?

## Step 8 — Document Differences

If the target cannot exactly reproduce the 26.2 behavior, record:

- The feature.
- The intended 26.2 behavior.
- The target behavior.
- Why the difference is necessary.
- Whether the limitation is permanent or potentially solvable later.

## Step 9 — Update the Porting Matrix

Every meaningful port must update the porting matrix described below.

## Step 10 — Preserve Future Portability

Before finishing, review the implementation and ask:

> "Will this make the next port easier or harder?"

If a change makes future ports substantially harder without a compelling reason, reconsider the architecture.

---

# 5. Porting Matrix

The repository must maintain a **Porting Matrix** that tracks implementation status across every supported target.

The matrix should live in `PORTING.md` or an equivalent dedicated section of the project's documentation.

At minimum, track:

| Feature   | NeoForge 26.2 (Authoritative) | Fabric 26.2 | NeoForge 26.1.2 | Fabric 26.1.2 | NeoForge 1.21.1 | Fabric 1.21.1 | Forge 1.20.1 | Fabric 1.20.1 | Forge 1.12.2 | Forge 1.7.10 | Implementation Notes             |
|-----------|-------------------------------|-------------|-----------------|---------------|-----------------|---------------|--------------|---------------|--------------|--------------|----------------------------------|
| Feature A | Complete                      | Reference   | Complete        | Complete      | Adapted         | Adapted       | Complete     | Complete      | Adapted      | Adapted      | Version-specific API differences |
| Feature B | Complete                      | Reference   | Complete        | Complete      | Complete        | Complete      | Complete     | Complete      | Unsupported  | Unsupported  | Target API unavailable           |
| Feature C | Complete                      | Reference   | In Progress     | Not Started   | Not Started     | Not Started   | Not Started  | Not Started   | Not Started  | Not Started  | Pending port                     |

Use consistent status values.

Recommended statuses:

- `Complete` — implemented and tested.
- `Adapted` — implemented with documented target-specific differences.
- `In Progress` — implementation underway.
- `Not Started` — no target implementation yet.
- `Blocked` — work cannot currently proceed due to a known dependency or technical issue.
- `Unsupported` — technically unavailable or unreasonable on this target.
- `Needs Testing` — implementation exists but has not been sufficiently verified.

The matrix is not merely a progress tracker. It is a **porting reference**.

When implementing a feature, use the matrix to determine:

- Whether another target already solved the same compatibility problem.
- Whether an existing adapter should be reused.
- Whether the feature has known limitations.
- Whether changes need to be propagated to other targets.

---

# 6. Feature Classification

Each feature should be classified according to how it behaves across versions.

### Fully Portable

The feature can be implemented with effectively identical behavior across all targets.

### Adaptable

The behavior is shared, but the underlying implementation differs between versions or loaders.

### Modern-Only

The feature depends on functionality unavailable in older targets.

### Limited

The feature exists on the supported target but has unavoidable differences or reduced functionality.

The classification should be recorded in the porting documentation when it materially affects future work.

---

# 7. Avoiding Port Drift

A supported target must not become an independently developed version of the project.

Avoid:

- Different feature semantics without documentation.
- Different keybind behavior without a technical reason.
- Different configuration meanings.
- Different UI behavior without a target limitation.
- Duplicated business logic that has diverged.
- Target-specific changes being accidentally copied into common code.
- Removing a feature merely because it is inconvenient to port.

When a feature changes in 26.2 NeoForge, determine whether corresponding changes are required in every supported target. All features must be in the ports.

When a supported target requires a workaround, keep that workaround isolated to the target whenever possible.

---

# 8. Improvements Discovered During Porting

Porting may reveal problems in the architecture.

If a better abstraction, compatibility mechanism, or common implementation is discovered:

1. Determine whether it is genuinely applicable to the project.
2. Determine whether it should also be applied to 26.2 NeoForge.
3. Determine whether it improves future ports.
4. Implement it at the appropriate architectural layer.
5. Update the documentation and porting matrix.

Do not allow a target-specific workaround to silently become the new architectural standard.

Conversely, do not reject a useful architectural improvement merely because it was discovered while working on a supported target.

---

# 9. Dependency and Library Differences

Dependencies must be treated as version-specific when their APIs or availability differ.

For each dependency, document where relevant:

- Required version.
- Loader compatibility.
- Minecraft-version compatibility.
- Whether the dependency is optional.
- Whether an equivalent library is required on another target.
- Whether a compatibility adapter is necessary.

Do not assume that a library available on 26.2 NeoForge can simply be used on 26.1.2, 1.21.1, 1.20.1, 1.12.2, or 1.7.10.

When a dependency is unavailable, determine whether:

1. A compatible version exists.
2. The functionality can be implemented using the target's existing APIs.
3. A small internal compatibility layer can replace the dependency.
4. The feature must be classified as unsupported.

---

# 10. Configuration and Data Compatibility

Configuration concepts should remain consistent across versions.

If configuration files or formats must differ because of loader/version limitations:

- Preserve the same conceptual settings.
- Document format differences.
- Avoid changing the meaning of settings between targets.
- Provide migration logic where practical.
- Keep version-specific serialization isolated.

Data should likewise be designed with future ports in mind.

Do not introduce unnecessary version-specific data formats when a common representation is practical.

---

# 11. Input and Keybind Compatibility

Input behavior should be defined by its intended semantics rather than by a specific Minecraft API.

For example, if a feature is defined as:

```text
H
Ctrl+H
Alt+H
Ctrl+Alt+H
F9
```

the port should preserve those semantics even if keybind registration, modifier handling, or input events differ between versions.

If the target cannot support an input behavior exactly:

- Implement the closest equivalent.
- Document the limitation.
- Do not silently change the intended action.

---

# 12. Client, Server, and Environment Boundaries

Be explicit about whether code is:

- Client-only.
- Server-only.
- Common.
- Loader-specific.
- Minecraft-version-specific.

Avoid accidentally introducing client-only classes into common/server code.

Likewise, do not allow a client feature to become dependent on a server implementation merely because a particular version makes that implementation convenient.

---

# 13. Testing Requirements

Every supported target should have a reasonable verification procedure.

At minimum, test:

- Mod loading.
- Startup without crashes.
- Relevant feature functionality.
- Keybinds.
- GUI/screen behavior.
- Configuration behavior.
- Interaction with related features.
- Relevant edge cases.

For major features, compare the target implementation against the 26.2 reference.

Testing notes should be recorded when a feature has non-obvious compatibility requirements.

---

# 14. AI-Assisted Porting Rules

When an AI agent is asked to port, modify, or synchronize a target:

### The agent must:

- Inspect the repository before editing.
- Identify the authoritative NeoForge 26.2 implementation.
- Identify the target version and loader.
- Treat 26.2 NeoForge as authoritative even when another target has a more convenient implementation.
- Read the existing porting documentation.
- Check the porting matrix.
- Search for existing compatibility solutions.
- Understand the feature before changing it.
- Preserve intended behavior.
- Reuse existing abstractions.
- Keep version-specific code isolated.
- Build the affected target.
- Test the affected functionality where possible.
- Update the porting matrix.
- Document significant differences.
- Explain unavoidable deviations.

### The agent must not:

- Blindly copy source code into supported targets.
- Patch compilation errors without understanding the underlying API difference.
- Rewrite unrelated working code just to make a port easier.
- Duplicate common logic unnecessarily.
- Introduce a new compatibility abstraction when an existing one already solves the problem.
- Silently remove functionality.
- Silently change user-facing behavior.
- Make a supported target authoritative over the 26.2 NeoForge implementation.
- Leave undocumented version-specific workarounds.
- Claim a port is complete solely because it compiles.

---

# 15. Port Completion Checklist

A port should not be considered complete until:

- [ ] The authoritative NeoForge 26.2 implementation was inspected.
- [ ] The target version and loader were identified.
- [ ] The target architecture was inspected.
- [ ] Common and target-specific responsibilities were identified.
- [ ] Existing compatibility abstractions were checked.
- [ ] API differences were handled deliberately.
- [ ] The feature behavior matches 26.2 where technically possible.
- [ ] Target-specific limitations are documented.
- [ ] The target builds successfully.
- [ ] The affected functionality was tested.
- [ ] Relevant interactions were tested.
- [ ] The porting matrix was updated.
- [ ] New reusable compatibility patterns were documented.
- [ ] No unnecessary duplication or port drift was introduced.
- [ ] The resulting architecture remains suitable for future ports.

---

# 16. Guiding Principle

The project should be treated as a **single feature set implemented across multiple Minecraft environments**, not as several unrelated mods.

The important question during a port is not:

> "How do I make this code compile on this version?"

The important question is:

> "How do I reproduce the authoritative behavior of this feature on this version while keeping the implementation maintainable and making the next port easier?"

Every port should leave the project at least as portable as it was before the port began.

Adding support for a new target must also update the porting matrix and any documentation that describes the supported target set.
