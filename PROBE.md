# Frame-timing probe

Measures how smooth the browser really is, in the Minecraft-drawn shell and in the desktop window. **Off by default and free when off**
(one static-final boolean test per hook). Turn it on with the JVM argument

    -Dintegratedntwiki.probe=true

(or the environment variable `INTEGRATEDNTWIKI_PROBE=true`). Every 5 seconds the game log gets a block like this
(`logs/latest.log`, lines start with `[probe]`; no other logging flag is needed):

    [probe] ---- 5.0 s window ----
    [probe] paint desktop  30.5 fps  gap ms p50=33.0 p95=34.1 p99=50.2 max=83.0  copy ms p50=2.0 p95=3.1 p99=6.0 max=9.8  size 1000x600  resizes 0
    [probe] pump          61.2 /s  gap ms p50=16.1 p95=17.0 p99=21.4 max=40.2  cost ms p50=0.6 p95=3.3 p99=7.0 max=12.5
    [probe] queue        depth p50=2 p95=14 max=40
    [probe] latency      input->frame ms p50=38.0 p95=71.0 p99=90.0 max=95.0  n=41

| Line                         | Meaning                                                                                                                                                                                                                                          | What to look for                                                                                                                                                                                                                                    |
|------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `paint mc` / `paint desktop` | Frames Chromium delivered (`onPaint`) to the Minecraft texture / the desktop window. `fps` = frames per second, `gap` = time between frames, `copy` = time spent copying one frame on the render thread, `resizes` = size changes in the window. | `fps` stuck near 30 while Minecraft runs far faster = the 30 fps cap. `gap` p99/max far above p50 = stutter. `copy` p95 in the several-ms range = conversion/upload cost; it should be tiny. Many `resizes` while dragging = reallocation per step. |
| `pump`                       | How often `MCEF.pump()` runs (`/s`), the gap between runs and how long a run takes. Chromium's frame callbacks run inside the pump, so `cost` includes the `copy` above.                                                                         | `/s` is the real browser tick rate. In the desktop window with Minecraft minimised it should drop to about 20/s.                                                                                                                                    |
| `queue`                      | Desktop window only: events waiting for the render thread at the start of each tick.                                                                                                                                                             | Large `max` while moving the mouse = uncoalesced input backlog.                                                                                                                                                                                     |
| `latency`                    | Time from a wheel turn, key press or mouse press until the next frame was delivered (`n` = how many were matched). Stops after the copy: the Swing repaint or GPU presentation is not included, so real latency is a bit higher.                 | p50/p95 over ~50 ms feels laggy. Mouse moves are not measured (a page often does not repaint for them).                                                                                                                                             |

Lines for a channel that saw no activity in the window are left out; a window with nothing at all prints nothing.

> **Added since the first version (1.2.0):**
> - A **cursor latency** line (window -> Chromium -> cursor change -> shown) was added to find why the desktop cursor lagged; the cause was fixed (the desktop cursor no longer waits for the game's thread).
> - The report is also driven from the **paint callbacks**: the threaded Chromium loop (on by default on Windows) makes no `pump()` calls, so `pump` lines may be absent there.
> - `-Dintegratedntwiki.scrollBench=true` makes a page scroll itself from `requestAnimationFrame` and logs Chromium's own frame rate.
> - `-Dmcef.chromiumSwitches=...` passes extra Chromium switches (MCEF fork) for experiments.
> - The "pump drops to about 20/s with Minecraft minimised" figure above predates the pump boost; the desktop window now keeps Chromium pumped while the game is unfocused or minimized.

## Running the comparison

Same article, same window size each time; once in the Minecraft shell (F9), once in the desktop window (F10).

1. Idle on the page for 10 s (baseline `pump` rate and cost).
2. Scroll steadily for 10 s with the wheel, then 10 s with a touchpad if you have one.
3. Drag-resize the window for 10 s.
4. Repeat 2 with Minecraft capped to 30 fps, and again with it minimised (desktop window only).

Copy the `[probe]` blocks from the log for each step and note which step each belongs to.

Implementation: `shell/FrameProbe.java` (pure, covered by `tools/FrameProbeSelfTest.java`); hooks in the `mcef` submodule
(`MCEFBrowser.onPaint`, `MCEF.pump`, `BrowserInput`) and `DesktopShell` (queue depth, input stamps).
