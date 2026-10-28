# Platform compatibility (Windows / Linux / macOS)

> **Update (2026-10-28):** this is the audit of 2026-10-26; the matrix below is unchanged. Since then: (corrected 2026-10-29 by the owner: only NeoForge 26.2 and NeoForge 26.1.2 are tested and working; the other eight targets, Fabric included, are not tested; the next sentence's earlier wording is superseded) all ten targets build with Gradle and were tested in game (GitHub Actions is currently not running because of a payment failure) (on the owner's setup; per-OS results are not recorded here, so the Linux and macOS rows keep their audit status). Windows now has real game launches, which closes the "Windows: launching Minecraft" item at the end; the line "other loaders: only read, not built here" is obsolete. Other changes that touch this file: the desktop browser staying above a fullscreen game (Windows) and the window closing when the client stops are implemented but **not yet tested**; page cursors now use the player's own OS cursors on Windows for Cleanroom 1.12.2 and Forge 1.7.10 (SDL 3 / bundled JNA), with drawn shapes as fallback. Issue 7 (macOS uses Ctrl, not Cmd) is unchanged.

Audit of 2026-10-26. Status words follow one rule: **Verified** = observed working on that real OS; **Partially verified** = some real
checks passed on that OS; **Likely** = code and dependencies look right but nothing was run there; **Blocked** = could not be tested;
**Incompatible** = a reproducible failure. Only NeoForge 26.2 (`src/`) was audited in depth; the other loaders share most of the code.

## Matrix (NeoForge 26.2)

Evidence: GitHub Actions run 40254529434 on branch `ports-platform-audit` (all 17 jobs green) plus the Linux checks listed below.

| Target | Build | Self-tests (real JVM) | Launch (Minecraft + mod) | Chromium runtime | Status |
|---|---|---|---|---|---|
| Windows x86_64 | **Verified** (CI, `windows-latest`) | **Verified** (CI) | Not run | Archive layout checked; not started | **Partially verified** |
| Linux x86_64 | **Verified** (CI and local, JDK 25) | **Verified** (CI and local) | Not run (no client, no GPU) | **Verified**: real runtime started and painted a page (JDK 25, Xvfb) | **Partially verified** |
| Linux ARM64 | Likely (same Java) | Not run | Not run | **Incompatible**: published archive holds x86-64 binaries | **Incompatible** (the mod now says so instead of downloading 128 MB) |
| macOS Intel x86_64 | **Verified** (CI, `macos-15-intel`) | **Verified** (CI) | Not run | Archive complete, `x86_64` binaries, not started | **Partially verified** |
| macOS Apple Silicon arm64 | **Verified** (CI, `macos-latest`) | **Verified** (CI) | Not run | Archive complete, `arm64` binaries, extraction tested; not started | **Partially verified** |
| Windows ARM64 | Likely | Not run | Not run | **Incompatible**: published archive holds x86-64 binaries | **Incompatible** |

Caveats:
1. The Linux build used the author's current sources except 7 files in `shell/desktop/` (+ `client/jei`, `client/screen`), which could not be
   copied from the Windows PC (folder depth limit). Those were taken from an older zip snapshot, and `DesktopShell.java` /
   `IntegratedNTWiki.java` from it too, with two stub methods. The result compiles; the desktop-window code itself was **not** compiled in its current state here.
2. "Runtime starts" means: the `linux_amd64` Chromium 116 / JCEF runtime from the mod's download host, loaded by the java-cef sources the mod
   bundles, started windowless like `CefUtil.init`, rendered a red test page (frame received, 400x300). It ran with `--no-sandbox` as root and
   again without it as an unprivileged user. It is not Minecraft, there is no GPU and no real display (Xvfb).

## What was run (Linux x86_64 container, Ubuntu 24.04, JDK 25.0.5 Temurin and JDK 21)

| Check | Result |
|---|---|
| `bash tools/run-selftests.sh` (JDK 25), 15 test classes | all pass, exit 0 (`Phase11SelfTest` and `HeadlessDiagnosticsSelfTest` were left out of this run because they need `shell/desktop` files that could not be copied; CI runs them) |
| `PlatformSelfTest` (new, 53 checks) against the old `WikiHtml` | 1 failure (Turkish-locale bug), fixed code: 53 pass |
| `gradle compileJava` (Gradle 9.2.0, JDK 25, NeoForge moddev 2.0.148) | BUILD SUCCESSFUL |
| `tools/check-natives.sh` against all six archives at the jcef commit in `gradle.properties` | 4 ok, 2 known-bad (ARM64 Linux / Windows) |
| Real `MCEFDownloader.extractJavaCefBuild` on the real `macos_arm64.tar.gz` | 17 executables restored (0 before the fix) |
| JCEF smoke test (see caveat 2) | page rendered, exit 0 |

## Issues found

| # | Severity | Platform | Finding | Where | Status |
|---|---|---|---|---|---|
| 1 | High | Linux ARM64, Windows ARM64 | The mirror's `linux_arm64` / `windows_arm64` archives hold **x86-64** binaries (`file`: `ELF 64-bit ... x86-64`, `PE32+ ... x86-64`; the `libcef.so` of both Linux archives has the same SHA-256). The mod would download ~128 MB and then fail to load them. | `MCEFPlatform`, `MCEF.prepare` | Mitigated: clear early error. Real fix needs ARM64 builds from the java-cef project. |
| 2 | Medium | macOS | Extraction ignored file modes, so every helper lost its executable bit; only 4 of the 5 macOS helpers were re-chmodded (`jcef Helper (Alerts)` missing). | `MCEFDownloader.extractTarGz`, `CefUtil.init` | Fixed, tested on the real archive |
| 3 | Medium | all | Archive entries were written without checking the path (`../x`, `/x`). Not exploitable by the current host, but the checksum file is only compared with the previous download, so nothing proves the archive is the intended one. | `MCEFDownloader.extractTarGz` | Path check added. **No integrity check exists** — see next steps. |
| 4 | Low | all (visible on Windows/Linux/macOS with a Turkish system language) | `name.toLowerCase()` without a locale turned `DIV`/`LI` into `dıv`/`lı`. | `wiki/WikiHtml.java:58` | Fixed, tested |
| 5 | Low | Linux, macOS (dev) | `tools/run-selftests.sh` used `mapfile` (bash 4+; macOS has bash 3.2) and GNU-only `grep \|`. | `tools/run-selftests.sh` | Fixed (checked on Linux; macOS/Windows by the new CI matrix) |
| 6 | Low | Linux, macOS (dev) | `.gitattributes` did not force LF for `*.sh` / `gradlew`; a CRLF checkout on Windows breaks them on Linux/macOS (files in the working tree here are CRLF). | `.gitattributes` | Fixed |
| 7 | Info | macOS | Shortcuts use the Control key only (`GLFW_MOD_CONTROL`); Cmd+C/T/W... do nothing. Ctrl-based shortcuts work. | `Shortcuts`, `BrowserInput`, `AwtKeys` | Not changed (a design decision) |

## Platform behaviour reviewed in the code, not run on that OS

| Area | What the code does | Risk |
|---|---|---|
| Desktop window (F10, AWT/Swing) | `AwtMonitors.allowDesktop()` sets `java.awt.headless=false` on Windows/Linux and deliberately leaves it alone on macOS (AWT and GLFW both want the first thread). | macOS: expected to report "AWT is headless" and keep the window disabled — graceful, but F10's desktop window is probably **unavailable on macOS**; if a user forces `-Djava.awt.headless=false` there, a hang or crash is possible. Linux: needs an X11/XWayland session; on pure Wayland, moving/snapping windows by code may be ignored. **Unverified.** |
| Global hotkey | `GlobalHotkey` calls `user32` and is a no-op elsewhere (`supported()` checks `windows`). | None on Linux/macOS; the feature simply does not exist there. |
| External links | `ExternalLaunch` uses `java.awt.Desktop`, else `open` (macOS) / `xdg-open` (Linux) / `rundll32` (Windows), argument arrays, no shell. Tested with simulated OS names. | `xdg-open` must exist on Linux. `Desktop.browse` under macOS `-XstartOnFirstThread` is untested. |
| User data / cookies | `WikiCookies.userDataDir`: `%APPDATA%`, `~/Library/Application Support`, `$XDG_DATA_HOME` or `~/.local/share`; mode `rw-------` where supported. | Not unit-testable (needs NeoForge `FMLPaths`); reviewed only. |
| Chromium cache / runtime | `<game dir>/integratedntwiki-cef/{libraries,cache}`; no hard-coded paths or drive letters found. | Case-sensitive file systems: the three resource lookups in code (`/assets/integratedntwiki/wiki_favicon.png`, `/jcef-commit.txt`, `gamecontrollerdb.txt`) match the file names exactly. |
| Process cleanup | `tasklist`/`taskkill` only on Windows; `macOSTerminationRequestRunnable` on macOS; shutdown hook on Linux/Windows. | Lingering `jcef_helper` on Linux after a crash: untested. |
| Clipboard, cursors, input | GLFW only. | Same code on every OS; needs a real run on Linux/macOS. |
| Linux system libraries | `libcef.so` needs glibc >= 2.17 (not Alpine/musl) and libnss3, libnspr4, libatk-1.0, libatk-bridge-2.0, libcups, libdrm, libgbm, libX11, libXcomposite, libXdamage, libXext, libXfixes, libXrandr, libxcb, libxkbcommon, libdbus-1, libpango-1.0, libcairo, libasound, libatspi, libglib-2.0 (from `readelf -d`). | Minimal distros need them installed. Ubuntu 24.04's AppArmor user-namespace restriction (affects Chromium's sandbox) was **not** reproducible in the test container. |
| Controller (Phase 7) | GLFW gamepad API on all NeoForge targets; SDL 3 on Cleanroom only. | Needs a physical pad on every OS (already stated in DEV_HISTORY.md (Phase 7)). |

## Dependency audit

* `net.neoforged.moddev` 2.0.148, `foojay-resolver-convention` 1.0.0 and NeoForge 26.2.0.93: resolved and ran on Linux x86_64. They are OS-independent Gradle plugins/artifacts; macOS and Windows are covered by the new CI jobs, not run here.
* NeoForge/Minecraft natives (LWJGL, GLFW, OpenAL, JNA) are chosen by Minecraft's launcher/NeoForge per OS and architecture; nothing in this repository pins an OS classifier.
* `com.hbm:ntm-next-neoforge`, `mezz.jei`: compile-only, OS independent.
* java-cef: the bundled Java sources compile and run on Linux (JDK 25). Natives are downloaded at run time from `mcef-download.cinemamod.com`; the request needs a non-default `User-Agent` (the code sends one; a bare `curl` got HTTP 403). Each archive is 116-128 MB.
* ARM64 on Linux/Windows: no working natives exist at this commit (issue 1).

## CI changes (pushed on `ports-platform-audit`; run 40254529434 green)

* `.github/workflows/build.yml`: `selftests` now runs on Ubuntu, Windows, macOS Intel (`macos-15-intel`) and macOS Apple Silicon (`macos-latest`); new `neoforge-os` job builds NeoForge 26.2 on Windows and both macOS architectures. Linux stays in the existing `neoforge` job.
* `.github/workflows/natives.yml` (new): weekly / manual / on `gradle.properties` change, runs `tools/check-natives.sh` on all six archives.
* Executed on GitHub: all jobs passed, including the self-tests on Windows, both macOS architectures and Linux, and the NeoForge 26.2 build on all of them. Branch runs start with a cold Gradle cache (setup-gradle only saves its cache from the default branch).

## Still needs a real Linux / macOS / Windows run

* Minecraft + the mod launching with the browser on any non-Windows OS (F9, H, F10, clipboard, cursor shapes, resize, HiDPI).
* macOS: Chromium start-up inside Minecraft (first-thread rules, Gatekeeper/notarisation quarantine of the downloaded helper apps), Retina scaling, the F10 desktop window.
* Linux: Wayland vs X11, the Chromium sandbox on distributions that restrict user namespaces, missing system libraries.
* Windows: launching Minecraft with this audit's changes (the CI build and self-tests passed on Windows).
* The other loaders (Fabric, Forge, NeoForge 1.21.1 / 26.1.2, Cleanroom 1.12.2, Forge 1.7.10): only read, not built here.
