#!/usr/bin/env bash
# Research probe for the 1.12.2 SDL 3 pipeline (3): Cleanroom's SDL API surface a mod can use, and the threading of its event pump.
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
cp=$(cd cleanroom-1.12.2 && gradle -q printCompileClasspath 2>/dev/null | grep '^CP=' | cut -c4-)
git clone --quiet --depth 1 https://github.com/CleanroomMC/Cleanroom.git cr 2>&1 | tail -2
d=cr/module/cleanroom/src/main/java/com/cleanroommc/client/sdl
for c in SDL Window Clipboard input.Cursor input.Keyboard input.Mouse input.MouseButton input.KeyModifier input.Scancode events.WindowEvent events.WindowEvent\$Focus events.MouseEvent\$Wheel events.MouseEvent\$Button Pump Lifecycle SDLHooks NativeWindow input.Cursor\$Frame; do
  sec "javap -public com.cleanroommc.client.sdl.$c"; javap -cp "$cp" -public "com.cleanroommc.client.sdl.$c" 2>&1 | head -120
done
for f in Clipboard.java input/Cursor.java Pump.java Lifecycle.java SDLHooks.java events/WindowEvent.java; do sec "SOURCE $f"; grep -v '^ \*\|^/\*\|^import' "$d/$f" | head -c 12000; done
sec "Window.java: event handling / posting / threads"; grep -n "void pump\|post(\|Thread\|synchronized void\|SDL_PollEvent\|SDL_PumpEvents\|private void on\|handle(" "$d/Window.java" | head -80
sec "Window.java: first 80 lines of event dispatch"; awk '/SDL_PollEvent|void pump|void dispatch/{f=1} f{print; n++} n>140{exit}' "$d/Window.java"
sec "who calls the pump"; (cd cr && grep -rn "Pump\.\|Window.*pump\|\.pump(" --include=*.java . | head -30)
sec "Display.update / processMessages implementation (lwjgly bridge)"; (cd cr && grep -rn "class CleanroomWindowBridge" -A60 module/cleanroom/src/main/java/com/cleanroommc/client/sdl/CleanroomWindowBridge.java | head -140)
sec "dev/runtime notes"; (cd cr && ls; grep -rn "main thread\|render thread" --include=*.java -i module/cleanroom/src/main/java/com/cleanroommc/client | head -20)
