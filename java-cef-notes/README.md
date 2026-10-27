# java-cef (JCEF) notes: license, modification log, and what to know before touching it

For the next person, or AI assistant, who works on the embedded browser. Read this before changing anything under `java-cef/`.

## What java-cef is here

- `java-cef/` is a git submodule of **CinemaMod/java-cef**, pinned in `.gitmodules` / the submodule pointer (at the time of writing
  `eaeb3d4370aa3526ee237ad1981ad59af3de4dd1`). Its **Java sources are compiled into the mod** (`build.gradle`: `srcDir 'java-cef/java'`).
- Its **native part (C++, JNI, Chromium) is not built here.** The mod downloads prebuilt natives at run time (see `MCEFDownloader`,
  `tools/check-natives.sh`). So a change to anything under `java-cef/native/` has no effect until natives are rebuilt from a fork and the
  downloader points at them. A change to `java-cef/java/` that calls a native method the downloaded natives do not have fails at run time.
- Chromium version: PLATFORMS.md says 116 (not independently verified).

## License (read from `java-cef/LICENSE.txt` on 2026-10-27)

BSD 3-clause ("Copyright (c) 2008-2013 Marshall A. Greenblatt. Portions Copyright (c) 2006-2009 Google Inc."). Modification and
redistribution, in source or binary form, are allowed provided that:

1. source redistributions keep the copyright notice, the conditions and the disclaimer;
2. binary redistributions reproduce them in the documentation or other materials shipped with the binary;
3. the names Google Inc. and Chromium Embedded Framework, and the names of contributors, are **not used to endorse or promote**
   derived products without written permission.

It comes "AS IS" with no warranty. The MCEF code in `src/main/java/com/levviata/integratedntwiki/mcef/` is a separate work under
**LGPL 2.1** (`LICENSE.txt` there). Keep the two licenses apart: do not move LGPL code into java-cef files or the reverse.

## Policy

- The owner prefers to keep JCEF unmodified ("if it's in JCEF code, it's implemented"). On 2026-10-27 they allowed changes where needed.
  Prefer a change in the MCEF layer or the mod first; touch JCEF only when nothing else can do it.
- Do not edit the submodule checkout in place and leave it uncommitted: the pointer would not carry the change. A JCEF change needs a fork
  of CinemaMod/java-cef, the submodule URL in `.gitmodules` pointed at it, and the pointer bumped.
- Every change to JCEF goes in the log below: date, files, why, how it was tested.

## Modification log

| Date | Files | What and why | Tested |
|------|-------|--------------|--------|
| 2026-10-27 | none | No JCEF source has been changed. See "Frame rate" and "Threading" for what was considered. | n/a |

## Findings that decided this (from a real run, `latest.log` with `-Dintegratedntwiki.probe=true`, GTX 1650, 144 Hz)

- Minecraft-drawn shell: Chromium delivered **about 20 paints per second** (up to 28) while `MCEF.pump()` ran 100 to 120 times per second.
  Chromium's own cap for windowless pages is 30 fps (`cef_types.h`: "default value is 30; can be changed dynamically via
  CefBrowserHost::SetWindowlessFrameRate"), so the cap, not the pump, limits smoothness there.
- Each paint cost **about 7 ms** on the render thread (the BGRA to ABGR copy into the texture at 2510x1312), more than a 144 Hz frame (6.9 ms).
- The pump rate follows the game loop: 200 to 295 per second with Minecraft focused, **10 per second** while throttled, and one gap of
  35 seconds and another of 11 seconds (probably the game window being dragged, resized or minimized; not confirmed).
- Desktop window: its input queue (`queue depth`) reached 98 events while the game loop was slow. That is the choppiness.

## Frame rate (the 30 fps cap): NOT changed, needs a native rebuild

`windowless_frame_rate` lives in `CefBrowserSettings`, not in `CefSettings`. `grep -ri windowless_frame_rate java-cef` finds nothing, so
the pinned JCEF never sets it. In `native/CefBrowser_N.cpp` (about line 1007) the browser is created with a default
`CefBrowserSettings settings;`, so Chromium uses 30. `CefBrowserHost::SetWindowlessFrameRate` is not exposed to Java either.

A design that would work (not written, because natives cannot be built or tested in the environment this was written in):

1. `java/org/cef/CefSettings.java`: add `public int windowless_frame_rate = 0;`.
2. `native/context.cpp`: read it with `GetJNIFieldInt` next to `windowless_rendering_enabled` and keep it in a static.
3. `native/CefBrowser_N.cpp`: after `CefBrowserSettings settings;` set `settings.windowless_frame_rate = <that value>` when it is above 0.
4. MCEF: a config option (for example `windowlessFrameRate`, 0 = Chromium default, up to 60) copied into the settings before `CefApp` starts.
5. Rebuild natives for all six platforms from the fork and make `MCEFDownloader` fetch them. Until step 5, steps 1 and 4 alone do nothing.

## Threading: NOT changed

Chromium can only be pumped (`N_DoMessageLoopWork`) from the thread that called `CefInitialize`, which here is the Minecraft render thread.
A separate pump thread therefore needs Chromium started on that thread too, and every handler callback (load, title, popups, downloads, the
context menu, `onPaint`) then arrives on it instead of the render thread, while `MCEFRenderer.onPaint` uploads to a GL texture. That is a
rewrite of the callback plumbing that could not be built or run where it was written. What was done instead is `shell/PumpBoost.java`:
while the game window is unfocused or minimized and the desktop window is up, the render thread keeps pumping Chromium (and answering the
window's input queue) every 4 ms for up to `desktopPumpBoostMs` of each game frame, instead of the game's frame limiter sleeping.
Config `desktopPumpBoostMs` (default 90, 0 = off). It cannot help when the game loop itself is blocked (for example while Windows runs the
move/resize loop of the game window).

## Other changes made on 2026-10-27 outside java-cef (for context)

- `MCEFBrowser.getDeviceScaleFactor` divided by a window width of 0 (minimized game window) and crashed; now `shell/DeviceScale`.
- Desktop window: the page's cursor is shown on the desktop window (`FrameSink.onCursor`, `shell/desktop/PageCursors`).
- Desktop window: frames are copied and drawn under one lock, so the AWT thread cannot draw half of a new frame.
- `shell/FrameProbe` (`-Dintegratedntwiki.probe=true`, see `PROBE.md`) measures all of the above.

## How to verify a change

- `bash tools/run-selftests.sh` (pure logic; no Minecraft needed).
- In game, with `-Dintegratedntwiki.probe=true`: read the `[probe]` lines in `latest.log` (see `PROBE.md`).
- The CI in `.github/workflows/build.yml` was not running on 2026-10-27 (GitHub: "recent account payments have failed"), so a green or
  absent CI says nothing; build with Gradle yourself.
