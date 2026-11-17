# Building every target from the root

The root `build.gradle` (the NeoForge 26.2 project) applies `tools/targets.gradle`, which makes it the entry point for all ten targets.
Each target stays its own Gradle build (own plugins, mappings, Gradle version); the root runs each one in a **separate Gradle process**
with the Gradle and Java it needs, so nothing is merged and the per-folder commands (`cd forge-1.7.10 && gradle build`) still work.

| Command (from the repository root) | What it does |
|---|---|
| `gradle listTargets` | Every target, its task name, required Gradle and Java, and whether this machine can build it (`ready` / `BLOCKED: why`) |
| `gradle buildAll` | `build` in every target, then a summary. Fails if any target failed **or could not be built here** |
| `gradle buildAllRelease` | Same as `buildAll`: the targets have no separate release flavour. The jars are collected in `build/targets/<id>/` |
| `gradle buildAllDebug` | `classes` in every target: compile only, no packaging, no checks |
| `gradle buildForge1710` | One target. Names: `buildNeoforge262`, `buildFabric262`, `buildNeoforge2612`, `buildFabric2612`, `buildNeoforge1211`, `buildFabric1211`, `buildForge1201`, `buildFabric1201`, `buildCleanroom1122`, `buildForge1710` |
| `-Ptargets=forge-1.7.10,fabric-26.2` | Restrict an aggregate task to these ids |
| `-PtargetArgs="--offline"` | Extra arguments for every target's Gradle |

Every jar collected in `build/targets/<id>/` has the target id and the checked-out commit (7 characters) in its name, e.g. `integratedntwiki-fabric-26.2-1.1.0-e60559f.jar`.
Every target's console output is also written to `build/targets/<id>/<task>.log`. A failure prints the Gradle "What went wrong" text in the
summary. A target that cannot be built here (missing JDK, Gradle or submodule) is reported as `BLOCKED` with the reason, counts as a failure,
and never as a success; the other targets still run.

## What each target needs

| Target | Folder | Gradle | Java to run it |
|---|---|---|---|
| neoforge-26.2 | `.` | 9.2.0 | 25 |
| fabric-26.2 | `fabric-26.2` | 9.8.1 (Loom 1.18.4 needs 9.7.0 or newer) | 25 |
| neoforge-26.1.2 | `neoforge-26.1.2` | own wrapper (9.8.2) | 25 |
| fabric-26.1.2 | `fabric-26.1.2` | own wrapper (9.8.2) | 25 |
| neoforge-1.21.1 | `neoforge-1.21.1` | own wrapper (9.8.2) | 21 |
| fabric-1.21.1 | `fabric-1.21.1` | own wrapper (9.8.2) | 25 |
| forge-1.20.1 | `forge-1.20.1` | own wrapper (8.8) | 17 |
| fabric-1.20.1 | `fabric-1.20.1` | own wrapper (9.8.2) | 25 |
| cleanroom-1.12.2 | `cleanroom-1.12.2` | 9.8.1 (no wrapper in the repository) | 25 |
| forge-1.7.10 | `forge-1.7.10` | 9.8.1 (no wrapper in the repository) | 25 |

* **Gradle.** A target with a wrapper uses it. Targets without one (the repository has no wrapper jar for them) use the required version from
  `~/.gradle/wrapper/dists`, from the environment variable `GRADLE_HOME_9_8_1` (the version with `_`), or the Gradle running the root build when
  the requirement is `current` or equals its version. Nothing is downloaded by the root.
* **Java.** `JAVA_HOME` or `JAVA<n>_HOME` when it is the required major version, else a JDK in the usual folders (`/usr/lib/jvm`, `~/.jdks`,
  `~/.sdkman`, `C:\Program Files\Java`, `\Eclipse Adoptium`, `\Microsoft`, `\Zulu`...). The child process gets that `JAVA_HOME`; your system-wide Java is
  not changed. The Gradle that runs the root can be any Java 17+.
* **Submodules.** `git submodule update --init --recursive` (java-cef and mcef). The forge-1.7.10 build also reads git tags: use a full clone.
* `tools/deploy-instances.ps1` (README) can build with `-Local -Build`: it finds the Gradle each target needs (it passes it on as `GRADLE_HOME_<version>`), or downloads a missing one with `-InstallGradle`. The jar it installs is the newest one built from the checked-out commit. `tools/reset-instance-configs.ps1` deletes `integratedntwiki-client.toml` from the PolyMC instances.
* The root project (neoforge-26.2) is built by a child process with its own `--project-cache-dir`, so it does not fight the running build for locks.

## Publishing to CurseForge

`tools/publish-curseforge.py` (Python 3, standard library only) uploads the jars `gradle buildAll` collected in `build/targets/<id>/`, one file per target.
Set `CURSEFORGE_TOKEN` (API token) and `CURSEFORGE_PROJECT_ID` in the environment, then:

| Command | What it does |
|---|---|
| `python3 tools/publish-curseforge.py --dry-run` | Prints the plan (file, name, loader / Minecraft / Java tags); sends nothing, needs no token |
| `python3 tools/publish-curseforge.py --dry-run --check` | Same, and asks CurseForge whether every game version name exists |
| `python3 tools/publish-curseforge.py` | Uploads every target as a release (release types: alpha, beta, release (default)) |
| `--targets fabric-26.2,forge-1.7.10` / `--allow-missing` | Only these targets / skip targets without a jar |

It refuses to upload when a jar was not built from the checked-out commit (`--allow-stale` lifts that), when a target has no jar, or when CurseForge does
not list one of the tag names; the changelog is the newest section of `changelog.txt`. The tag names (`NeoForge`, `Java 25`, `26.2`...; Cleanroom is tagged `Forge`)
are in the `TARGETS` table at the top of the script. Fabric uploads also declare Fabric API as a required dependency (`RELATIONS` in the script): CurseForge rejects a project whose required mods are neither bundled nor declared that way. Not run against the real API yet: use `--dry-run --check` first.
