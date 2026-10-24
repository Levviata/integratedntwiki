# `java.awt.headless` investigation (NeoForge 26.2)

Goal: find out why the desktop window still needs `-Djava.awt.headless=false`, so the mod can drop that requirement.
The constructor now logs one line (`AwtDiagnostics`, called from `IntegratedNTWiki`). It reads only the JVM launch arguments and
system properties; it loads no AWT class before the mod's own override, so it cannot change the result it reports.

## Runs (Windows, NeoForge 26.2 client, add `-Dintegratedntwiki.debug=true` so the info line is printed)

| Run | JVM arguments | What the log line tells you |
|---|---|---|
| A | none of the headless flag | `at mod construction=true` -> something sets it to true when it is unset. `=null` -> nothing did, look at the next field. |
| B | `-Djava.awt.headless=false` | `at mod construction=true` -> it is overwritten unconditionally (and the flag should not help). `=false` -> only set when unset. |
| C | A + `-Xlog:class+load:file=awt-load.log` | The first `java.awt.GraphicsEnvironment` / `java.awt.Toolkit` line in `awt-load.log`, and the lines just above it, show who touched AWT first. |

Reading the line:

* `AWT allows windows=true` -> the override worked in that run; F10 / pop-out should open the desktop window.
* `AWT is still headless although java.awt.headless is now false` (logged as a warning even without the debug flag) -> AWT cached
  `true` before the mod constructor ran. Setting the property in the constructor is too late, so it has to move earlier or whatever
  touches AWT first has to be stopped.
* On macOS the property is deliberately left alone (AWT and GLFW both want the first thread).

## Outcome decides the fix

* Set only when unset, AWT not yet read at construction: an `EarlyBootstrapper` (NeoForge early service, shipped as
  `META-INF/services/net.neoforged.neoforgespi.EarlyBootstrapper` in the mod jar) can set `false` before Minecraft's `Main`.
  It must be NeoForge-only: the shared sources are also compiled by the Fabric and 26.1.2 builds.
* Overwritten unconditionally, or AWT read before the constructor: find the first reader in `awt-load.log` first.
* The Fabric 26.2 entry point (`fabric-26.2/.../IntegratedNTWiki.java`) does not call `AwtMonitors.allowDesktop()` at all, so the
  flag is expected to be needed there today.
