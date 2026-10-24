# MCEF Version Comparison — Claude Guidelines

## 1. Purpose

Compare the **previous version of MCEF** with the **current version of MCEF** and produce a precise, evidence-based technical change report.

The supplied MCEF comparison example is the **authoritative reporting template**. It establishes the expected methodology and style. The actual previous and current source files are the primary evidence for what changed.

The goal is to reproduce the example's approach faithfully—not to redesign the comparison method.

## 2. Materials to Read

Before comparing, locate and read:

1. **Authoritative example:** the supplied MCEF comparison example.
2. **Previous version:** the complete previous MCEF source tree or repository snapshot.
3. **Current version:** the complete current MCEF source tree or repository snapshot.

If any material is missing, inaccessible, or incomplete, state that limitation. Do not claim to have compared files that were not available.

If the example is supplied separately from this guideline, treat that exact supplied example as authoritative. Do not substitute a remembered, reconstructed, or internet-found version.

## 3. Authority and Evidence

Use this order of authority:

1. The explicit instructions in this guideline.
2. The methodology and reporting conventions demonstrated by the authoritative example.
3. The actual previous and current source files, which determine factual findings.
4. Minimal, clearly qualified interpretation where the evidence does not fully resolve a question.

The example governs **how findings are organized and presented**. It does not override what the source code shows.

Do not copy the example's specific class names, methods, findings, paths, or conclusions into a new report unless they are independently supported by the versions being compared.

## 4. Mandatory Fidelity to the Example

Follow the example's established methodology, technical specificity, organization, terminology, and concise factual style wherever applicable.

The example demonstrates these reporting conventions:

- Organize the report into numbered sections grouped by meaningful technical component or area.
- Use tables with `Area`, `Original`, and `Modified` columns where appropriate to the demonstrated format.
- Retain useful technical identifiers, including class and method names, method signatures, configuration keys, paths, constants, flags, and behavior.
- Distinguish changes to existing components from added components, removed components, and organizational changes.
- Describe relevant new components that have no direct counterpart in the previous version.
- Report known gaps or missing functionality in the current version when supported by the evidence and appropriate to the example's approach.
- Keep descriptions concise, concrete, and implementation-oriented.
- Include unchanged details only when they provide necessary context or the example's method calls for them.

The example is a reporting template, not a list of findings to reproduce mechanically. Adapt section names and entries to the actual code while preserving the demonstrated method.

Minor formatting adjustments are acceptable when they improve readability or suit the output medium. They must not change the methodology, meaning, reporting logic, or emphasis.

## 5. Exception Rule

**Deviation from the example is permitted only when the example cannot adequately represent a specific difference.**

A difference being important, unusual, complicated, or interesting is not by itself permission to change the method.

When an exception is unavoidable:

1. Preserve the example's approach for everything it can adequately represent.
2. Make the smallest necessary deviation.
3. Explain briefly why the standard approach is insufficient for that specific finding.
4. Keep the exception clearly identifiable.
5. Do not use the exception to justify unrelated changes to the report.

If a material difference can be represented accurately using the example's conventions, use those conventions.

## 6. Comparison Procedure

### Step 1 — Inventory both versions

Identify the available source files, packages, modules, build or loader configuration, mixins, resources, and other relevant project components in each version.

Do not assume that files are comparable solely because their names match. Also look for renamed, moved, split, merged, or newly introduced components.

### Step 2 — Compare structure

Identify material changes to:

- Packages and namespaces.
- Modules, loaders, and project configuration.
- Added, removed, renamed, moved, or reorganized classes and files.
- Mixins and their configuration.
- Dependencies, resources, and relevant integration points.

Keep organizational changes distinct from behavioral changes unless they are directly related.

### Step 3 — Compare implementation and behavior

For relevant existing components, examine changes to:

- Public and internal APIs, method signatures, and constructors.
- Initialization, startup, lifecycle, and shutdown.
- State, callbacks, threading, and event handling.
- Rendering, input, resource management, and native integration.
- Configuration, paths, defaults, switches, and environment-dependent behavior.
- Error handling, fallbacks, compatibility, and failure cases.
- Removed behavior, newly introduced behavior, and changed limitations.

These are areas to inspect, not mandatory headings. Report only what applies to the supplied code and the example's methodology.

### Step 4 — Identify additions, removals, and gaps

Identify relevant new components without previous-version counterparts and removed components without current-version counterparts.

Do not assume that a removed class means its functionality was removed; trace whether its responsibilities were moved, replaced, merged, or eliminated.

Likewise, do not assume a new class introduces entirely new functionality if it extracts or relocates existing behavior.

Report known gaps in the current version only when supported by sufficient evidence. Distinguish verified absence from functionality that could not be located or conclusively assessed.

### Step 5 — Verify every finding

For each proposed finding:

- Check the relevant code in both versions.
- Compare the surrounding context when needed.
- Confirm whether the change is behavioral, structural, editorial, or a combination.
- Verify technical details such as names, signatures, paths, constants, and flags.
- Remove duplicate findings or combine them when the example's style supports a single coherent entry.
- Avoid claiming more than the source proves.

When possible, retain file paths and line references in working notes so findings can be audited. Include them in the final report only if the example's format supports them or they are needed to explain an ambiguity.

## 7. What Counts as Material

Prioritize differences that meaningfully affect functionality, behavior, APIs, lifecycle, compatibility, configuration, security, performance, resource handling, architecture, or other substantive characteristics of the project.

Do not automatically report every change in whitespace, formatting, comments, or wording as a material finding. Report such a change when it affects meaning, behavior, maintainability in a relevant way, or when the example explicitly requires that type of detail.

Do not infer impact from a change's appearance alone. Explain consequences only when supported by the code or clearly label them as potential implications.

## 8. Handling Ambiguity and Incomplete Evidence

Do not invent missing facts or silently resolve consequential uncertainty.

If the evidence supports multiple interpretations:

1. Prefer the interpretation most consistent with the code and the example.
2. Avoid assumptions that are not needed to state the finding.
3. Qualify uncertain conclusions.
4. Flag ambiguity when it could materially affect the comparison.
5. Ask for clarification only when the missing information prevents a reliable comparison or could change a material conclusion.

Do not treat a feature as absent merely because it is not mentioned in a summary, example, or limited file listing. Establish absence by examining the available relevant source or explicitly state that it could not be verified.

If source versions are incomplete, report the limitation and do not claim exhaustive coverage.

## 9. Required Report Structure

Use the authoritative example's structure as the default. In particular, follow its pattern of numbered technical sections and `Area` / `Original` / `Modified` tables where applicable.

The final report should, as supported by the actual changes, cover:

- Structural changes.
- Changes to existing components.
- New components without direct counterparts.
- Removed components or functionality.
- Known gaps in the current version.

These are coverage considerations, not a mandate to create headings that the example does not call for. Do not add generic executive summaries, scores, recommendations, risk rankings, or unrelated commentary unless the example establishes them or a narrowly justified exception is necessary.

Include unchanged items only when needed for context or required by the example's demonstrated method.

## 10. Final Quality Check

Before delivering the report, verify that:

- Both versions were examined to the extent the supplied materials allow.
- Every identifiable material difference was considered.
- Relevant additions, removals, moves, replacements, and reorganizations were checked.
- Each finding is supported by the actual source material.
- Structural changes are not incorrectly described as behavioral changes, or vice versa.
- Potential implications are not presented as proven facts.
- Unchanged items appear only when justified by the example or necessary context.
- The report follows the example's methodology and technical style.
- Any deviation is necessary because the example cannot adequately represent a specific difference, and the reason is stated.
- No unsupported claims or invented details remain.
- Any limitations on completeness are disclosed.

Do not claim exhaustive coverage if source access or evidence was incomplete.

## 11. Governing Principle

**The example governs the reporting method; the previous and current source files establish the facts.**

Prioritize material differences, include unchanged information where the example requires it, and preserve the example's structure and technical specificity. Minor formatting adjustments are allowed. Methodological deviation is allowed only when the example cannot adequately represent a specific difference, and then only to the minimum extent necessary.

Produce the comparison—not a redesign of the comparison process.
