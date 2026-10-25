#!/usr/bin/env bash
# Research probe for the 1.12.2 SDL 3 pipeline: prints Cleanroom's own SDL 3 API (com.cleanroommc.client.sdl) to probe.out.
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
cp=$(cd cleanroom-1.12.2 && gradle -q printCompileClasspath 2>/dev/null | grep '^CP=' | cut -c4-)
git clone --quiet --depth 1 https://github.com/CleanroomMC/Cleanroom.git cr 2>&1 | tail -2
d=cr/module/cleanroom/src/main/java/com/cleanroommc/client/sdl
sec "classes of com.cleanroommc.client.sdl on the compile classpath"
for j in $(echo "$cp" | tr ':' '\n'); do unzip -l "$j" 2>/dev/null | awk '{print $4}' | grep '^com/cleanroommc/client/sdl/' | sed "s|^|$(basename $j) |"; done | head -150
sec "files"; find "$d" -type f | sort
sec "Cleanroom version / sdl uses"; (cd cr && git log -1 --format='%H %cd %s'; grep -rn "version" gradle.properties | head)
for f in Window.java SDL.java Desktop.java Compositor.java LegacyInputQueues.java input/Keyboard.java input/Mouse.java input/SystemCursor.java input/Scancode.java input/KeyModifier.java input/MouseButton.java events/MouseEvent.java input/Keycode.java RuntimeInfo.java; do
  sec "SOURCE $f"; head -c 16000 "$d/$f"
done
sec "who initialises SDL / owns the window / event pump"
(cd cr && grep -rn "SDL_PollEvent\|SDL_PumpEvents\|SDL_Init(\|SDL_CreateWindow\|SDL_WaitEvent" --include=*.java . | head -40)
sec "How mods are meant to reach it (docs)"; (cd cr && grep -rIl "client.sdl" --include=*.md --include=*.txt --include=*.cfg --include=*.json . | head; find . -iname '*.md' | head -30)
