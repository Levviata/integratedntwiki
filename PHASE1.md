# Phase 1: Chromium inside Minecraft 26.2 (status: written, NOT yet proven)

## One-time setup (required, the java-cef sources were not in the uploaded MCEF zip)
1. In a full clone of CinemaMod/mcef at tag `2.1.6-1.21.4` run `git submodule status common/java-cef`; the hash it prints is the pinned java-cef commit.
2. `git clone https://github.com/CinemaMod/java-cef java-cef && git -C java-cef checkout <that hash>` (inside this project folder, so `java-cef/java/org/cef/CefApp.java` exists).
3. Put the same hash in `gradle.properties` as `jcef_commit=<hash>` (it selects which natives are downloaded from mcef-download.cinemamod.com).
4. `./gradlew runClient`, join a world, press **F9**.

## What the test does
F9 opens `ChromiumProofScreen`: downloads/extracts natives (progress shown), initializes CEF, creates one off-screen browser,
loads https://nucleartech.wiki/, draws it in the screen, forwards mouse/wheel/keys/chars. Esc closes it (browser closed in `removed()`).
Check latest.log: every open logs "Chromium browser created, live browsers: 1" and every close "...closed, live browsers: 0".

## Checklist to run (open/close twice, resize the window, click a link, type in the wiki search box, scroll, quit with it open)
After the run, confirm no `jcef_helper` process remains.

## Changes from MCEF 2.1.6
| MCEF | Here |
|---|---|
| 4 mixins (ClientPackSource, Minecraft.setScreen, GameRenderer.render, Minecraft.close) | none; lazy `MCEF.prepare()/initialize()`, pump from the screen, shutdown hook + Windows helper cleanup in `MCEF.shutdown()` |
| raw OpenGL texture upload (`MCEFRenderer`) | `NativeImage` + `DynamicTexture` registered in `TextureManager` |
| `getWindow().getWindow()` | `GLFW.glfwGetCurrentContext()` |
| `--disable-web-security`, widevine, autoplay switches | removed (Chromium isolation stays on) |
| `mod://` scheme, downloader menu screen, settings file, popup layer | not ported (popups return in the input phase) |
