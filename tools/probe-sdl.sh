#!/usr/bin/env bash
# Research probe for the 1.12.2 SDL 3 pipeline: prints the real lwjgl-sdl / lwjgly (Cleanroom's LWJGL 2 layer) API to probe.out.
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
cp=$(cd cleanroom-1.12.2 && gradle -q printCompileClasspath 2>/dev/null | grep '^CP=' | cut -c4-)
sdl=$(echo "$cp" | tr ':' '\n' | grep 'lwjgl-sdl-' | head -1)
ly=$(echo "$cp" | tr ':' '\n' | grep 'lwjgly-' | head -1)
echo "sdl=$sdl"; echo "lwjgly=$ly"
sec "lwjgl-sdl classes"; unzip -l "$sdl" | awk '{print $4}' | grep -E '^org/lwjgl/sdl/[A-Za-z]+\.class$' | tr '\n' ' '
sec "lwjgl-sdl natives in jar?"; unzip -l "$sdl" | grep -i -E 'native|\.dll|\.so' | head
sec "lwjgly classes"; unzip -l "$ly" | awk '{print $4}' | grep class | tr '\n' ' '
for c in SDLVideo SDLMouse SDLEvents SDLClipboard SDLProperties SDLInit SDLError SDLCursor SDL_KeyboardEvent SDL_MouseWheelEvent SDL_Event SDLScancode SDLKeycode; do
  sec "javap -public org.lwjgl.sdl.$c"; javap -cp "$cp" -public "org.lwjgl.sdl.$c" 2>&1 | grep -v 'nSDL_\|java.nio.ByteBuffer\|Buffer;' | head -${MAXL:-400}
done
for c in org.lwjgl.opengl.Display org.lwjgl.input.Mouse org.lwjgl.input.Keyboard org.lwjgl.input.Cursor; do
  sec "javap -p $c (all members)"; javap -cp "$cp" -p "$c" 2>&1 | head -150
  sec "SDL calls inside $c"; javap -cp "$cp" -p -c "$c" 2>&1 | grep -o 'org/lwjgl/sdl/[A-Za-z_]*\.[A-Za-z_]*' | sort | uniq -c | sort -rn
done
sec "all SDL calls in lwjgly"; for cl in $(unzip -l "$ly" | awk '{print $4}' | grep '\.class$' | sed 's/\.class$//' | tr '/' '.'); do
  javap -cp "$cp" -p -c "$cl" 2>/dev/null | grep -o 'org/lwjgl/sdl/[A-Za-z_]*\.[A-Za-z_]*' | sed "s|^|$cl |"; done | sort | uniq -c | sort -rn | head -150
sec "Cleanroom source: SDL"; git clone --quiet --depth 1 https://github.com/CleanroomMC/Cleanroom.git cr 2>&1 | tail -2
( cd cr && grep -rIl "org.lwjgl.sdl" --include=*.java --include=*.patch . | head -40 )
