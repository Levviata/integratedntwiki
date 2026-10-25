# Bugs — status after the first test round
`[x]` = fixed on branch `fix/bugs-round-1` (CI-built, **not yet tested in game**), `[ ]` = open. Original logs are in git history (`git show 2b3d1e2:BUGS.md`).

# 26.2 NeoForge (the one and only)
Bugs AND features in the same category.

- [x] Shift+Wheel controls the desktop shell's size (5% per notch around the window centre, aspect kept). `DesktopShellWindow.wheelResize`.
- [x] CRITICAL: `integratedntwiki-cookies.txt` is no longer in `config/`. It is stored in the user's own data folder (`%APPDATA%\integratedntwiki`, `~/Library/Application Support/integratedntwiki`, `$XDG_DATA_HOME` or `~/.local/share/integratedntwiki`), owner-only where the OS supports it. An old file in `config/` is moved there on first load. `WikiCookies`.
- [x] Our keybinds do nothing in the Key Binds screen (the next key pressed there is the new binding, so no accidental lookup). `WikiEvents.textInput` (shared, plus Cleanroom 1.12.2 and Forge 1.7.10 copies).
- [x] Broken image in the wiki (`upload.wikimedia.org/.../Broken_link.png`): the URL policy blocked every image host except the wiki, Liberapay and u-group13. Wikimedia's image host is now allowed for images only (not pages, not scripts). `WikiUrls.IMAGE_ONLY_HOSTS` + self-test.
- [x] The F9 key bind description was too long for the Controls screen: now "Open browser window".
- [ ] Future cleanup (needs a NeoForge 26.2 change): move the loader touch points (`IntegratedNTWiki`, `WikiKeys`, the two `WikiTargets` seams) behind a small interface.

# 26.2 Fabric
- [x] "Needs `-Djava.awt.headless=false`" for the desktop browser. Fabric now sets it in a `preLaunch` entry point (before Minecraft loads AWT) and again in the client initializer. `fabric.AwtPreLaunch`.

# 26.1.2 NeoForge
- Desktop browser opens (the earlier note). The `RequestContext.php` notice and the `movePinnableElement` console lines come from the wiki's own server and skin scripts, not from this mod.
- [x] `Failed to download JCEF hash.` was logged as a warning on every first run although nothing failed (no stored checksum yet). Now an info line (MCEF-26.2 branch `fix/bugs-round-1`).

# 26.1.2 Fabric
- [x] Same headless AWT fix as 26.2 Fabric (this target compiles the 26.2 Fabric sources and has its own `fabric.mod.json`).

# 1.21.1 NeoForge
- [x] `Missing ModLoader in file` — the 26.x `neoforge.mods.toml` template has no `modLoader` / `loaderVersion` (optional there, mandatory in FML 4). The 1.21.1 build now adds `modLoader="javafml"` and `loaderVersion="[4,)"`.

# 1.21.1 Fabric
- [x] `jcef_commit is not set in gradle.properties` — this build never generated `jcef-commit.txt`, so MCEF could not pick the natives. `processResources` now generates it like the other targets.
- [x] Headless AWT fix (shares the 1.20.1 Fabric sources).

# 1.20.1 Forge
- [x] Headless AWT: `AwtMonitors.allowDesktop()` is now the first call of the mod constructor.

# 1.20.1 Fabric
- [x] Headless AWT: same `preLaunch` fix as the other Fabric targets.

# 1.12.2
- [ ] The browser page can't be clicked or interacted with at all (Cleanroom + Fugue + Scalar, latest). Cause not proven (nothing here runs the game). Two likely causes are fixed: the GUI scale is now derived from the open screen's own size (a GUI-scaling mod like Scalar can make `ScaledResolution.getScaleFactor()` disagree with the pointer mapping), and `GLFW_FOCUSED` no longer trusts `Display.isActive()` alone (SDL3 shim). **Needs a retest.** With `-Dintegratedntwiki.debug=true` the log prints every mouse event (`1.12.2 mouse event: ...`); if it is still broken, send `latest.log`.

# 1.7.10
- [x] Did not load (`ClassReader.<init>` on `META-INF/versions/21/.../LogPolicy.class`): FML's ASM 5 reads every class entry and cannot read Java 21 bytecode, so the jar was ignored. The multi-release tree and the `Multi-Release` manifest flag are now stripped from every built jar (`stripMultiRelease` in `forge-1.7.10/build.gradle`); the Java 8 classes at the root run everywhere.
