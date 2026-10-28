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
| 2026-10-27 | none in `java-cef/` (the submodule is untouched, its Java is compiled as is) | The native additions are patches applied at build time, kept in the MCEF repository: `src/main/java/com/levviata/integratedntwiki/mcef/jcef-patches/` (README there). Java side: `mcef/NativeExt.java`. | Built and run on Linux x86-64 only; see that README's table |

Summary of the four patches (details, license and build steps in `jcef-patches/README.md`): `native/mcef_ext.cpp` (build id + per-browser
`SetWindowlessFrameRate`), `native/context.cpp` (opt-in CEF multi-threaded message loop for off-screen browsers, chosen by the Java system
property `mcef.multiThreadedMessageLoop`), a build-only CMake fix, and `native/jni_scoped_helpers.cpp` (a Chromium thread attaches to the JVM once instead of around every callback; 1312 Java threads created in 8 s before, 0 after). They need MCEF's own `libjcef`: the mod downloads it from the release
`natives-mcef3-eaeb3d4` of `Levviata/MCEF-26.2` (config `nativesSource`); with the upstream natives everything below degrades to the old behaviour.

## Findings that decided this (from a real run, `latest.log` with `-Dintegratedntwiki.probe=true`, GTX 1650, 144 Hz)

- Minecraft-drawn shell: Chromium delivered **about 20 paints per second** (up to 28) while `MCEF.pump()` ran 100 to 120 times per second.
  Chromium's own cap for windowless pages is 30 fps (`cef_types.h`: "default value is 30; can be changed dynamically via
  CefBrowserHost::SetWindowlessFrameRate"), so the cap, not the pump, limits smoothness there.
- Each paint cost **about 7 ms** on the render thread (the BGRA to ABGR copy into the texture at 2510x1312), more than a 144 Hz frame (6.9 ms).
- The pump rate follows the game loop: 200 to 295 per second with Minecraft focused, **10 per second** while throttled, and one gap of
  35 seconds and another of 11 seconds (probably the game window being dragged, resized or minimized; not confirmed).
- Desktop window: its input queue (`queue depth`) reached 98 events while the game loop was slow. That is the choppiness.

## Frame rate (the 30 fps cap): implemented in MCEF's libjcef

`windowless_frame_rate` is a `CefBrowserSettings`/`CefBrowserHost` property, not a `CefSettings` one, and the pinned JCEF never sets it, so
Chromium paints off-screen pages at 30 fps (measured: 30.0 paints per second whenever the host pumps at 60 Hz or more). The patch exports
`NativeExt.setWindowlessFrameRate(browser, fps)` (1 to 60: CEF's own maximum, so the 144 Hz display cannot be matched this way). Config:
`browserFpsMinecraft` (default 30: every in-game frame costs the render thread about 7 ms of pixel copying, so 60 would cost the game a lot),
`browserFpsDesktop` (default 60: the desktop window's copy costs about 0.1 to 0.8 ms). It limits frame production only; the pump, input and
JavaScript are not limited. Measured on Linux: requests of 10, 15, 24, 45, 60 gave 10.0, 15.0, 24.0, 44.9, 60.0 paints per second with the
host pumping at 250 Hz. Needs MCEF's libjcef; the upstream one ignores the request (the log says which runtime is loaded).
Beyond 60 would need `external_begin_frame_enabled` and `SendExternalBeginFrame` driven from the display's refresh: not done.

## Threading: threaded loop (config `threadedChromiumLoop`, Windows only; was opt-in, now ON by default on Windows since 1.2.0)

> **Update (2026-10-28):** shipped in 1.2.0 as "Threaded Chromium loop, on by default on Windows". The `[probe]` report is now also driven from the paint callbacks, so it works in this mode. The "run once on 2026-10-27" sentence below is the record of the first test; the game has been used with it since.

Chromium can only be pumped from the thread that called `CefInitialize`, so a separate Java pump thread is not possible; the supported
alternative is CEF's own multi-threaded message loop (`multi_threaded_message_loop`), which the upstream JNI layer only enabled for windowed
browsers. The patch allows it for off-screen browsers. Callbacks (`onPaint`, handlers) then arrive on a CEF thread, so: `MCEFRenderer.offerFrame`
keeps the changed rows and `getTexture()` shows them on the render thread, `MCEF.onRenderThread` moves the shell's tab/state updates and the
cursor calls to the render thread, `MCEFClient` handler lists and the tab list are concurrent, and `queueTab` uses sampled modifier keys instead of
the window library's key state. **Run once on Windows in the game on 2026-10-27 (started, browsed, closed cleanly, no caveats reported by the user); not tested beyond that, no frame-rate numbers (the probe did not report in this mode then; fixed).** Linux is excluded (Xlib needs `XInitThreads` first, which the window
library does not call) and macOS has no such mode. Measured on Linux with the harness: under a 1.5 s host stall every 1.5 s the host-pumped loop
paints 30 per second with a 1516 ms gap and the threaded loop 60 per second with a 24 ms gap.
The earlier `shell/PumpBoost` (config `desktopPumpBoostMs`) stays: it is the safe improvement for the host-pumped loop.

## Scrolling (measured, Windows, GTX 1650)

The wiki scrolled at about 22 fps in both shells whatever the cap, and none of `--disable-gpu-vsync --disable-frame-rate-limit`,
`--disable-gpu --disable-gpu-compositing` or `--use-angle=gl` (all tried via `-Dmcef.chromiumSwitches`) changed that. With the page scrolling
itself (`-Dintegratedntwiki.scrollBench=true`) the shells reached their caps (30 and 60 fps), so the limit was the input: `sendMouseWheel`
sent one 96 px jump per notch and Chromium paints once per event (21.5 paints/s in the Linux harness; about 50/s when the same distance is
spread). `mcef/SmoothWheel` spreads each notch over small steps (config `smoothScrolling`, default on; not on macOS). Chromium truncates wheel
deltas to whole pixels (19.2 -> 19), so only whole pixels are sent and the fraction is carried.

## Other changes made on 2026-10-27 outside java-cef (for context)

- `MCEFBrowser.getDeviceScaleFactor` divided by a window width of 0 (minimized game window) and crashed; now `shell/DeviceScale`.
- Desktop window: the page's cursor is shown on the desktop window (`FrameSink.onCursor`, `shell/desktop/PageCursors`).
- Desktop window: frames are copied and drawn under one lock, so the AWT thread cannot draw half of a new frame.
- `shell/FrameProbe` (`-Dintegratedntwiki.probe=true`, see `PROBE.md`) measures all of the above.

## How to verify a change

- `bash tools/run-selftests.sh` (pure logic; no Minecraft needed).
- In game, with `-Dintegratedntwiki.probe=true`: read the `[probe]` lines in `latest.log` (see `PROBE.md`).
- The CI in `.github/workflows/build.yml` was not running on 2026-10-27 (GitHub: "recent account payments have failed"), so a green or
  absent CI says nothing; build with Gradle yourself (`gradle buildAll`, see `BUILD.md`). Check the Actions tab before relying on CI again.


## Background tabs (mcef3, patch 0005)

Hidden OSR browsers kept rendering at the full frame rate (harness, 8 tabs: 60 paints/s per background tab, 1.39 CPU cores vs 0.27 once hidden).
`NativeExt.setHidden` calls `CefBrowserHost::WasHidden` (feature `hide-browser`); `MCEFBrowser.setHidden` uses it, and with upstream natives
falls back to a windowless frame rate of 1 for hidden tabs (0.31 cores).
