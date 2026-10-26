#!/usr/bin/env bash
# Runs the tests that need a real display: they drive the desktop window with real mouse events (java.awt.Robot).
# Needs a JDK (25 in CI) and either a display or Xvfb (xvfb-run). Run from the repository root.
# The pure logic behind the same rules is covered, without a display, by tools/run-selftests.sh (WindowResizeSelfTest).
set -euo pipefail
S=src/main/java/com/levviata/integratedntwiki
OUT="$(mktemp -d 2>/dev/null || mktemp -d -t ntwiki)"
trap 'rm -rf "$OUT"' EXIT

PURE=()
while IFS= read -r f; do
    if [ -n "$f" ]; then PURE+=("$f"); fi
done < <(grep -LE 'net\.minecraft|org\.cef|com\.mojang|org\.lwjgl|neoforged|WikiConfig|WikiLog' \
    $S/shell/*.java $S/shell/desktop/*.java $S/browser/*.java $S/LogPolicy.java \
    $S/mcef/AutoscrollCursor.java $S/mcef/MCEFPlatform.java $S/mcef/ArchiveSupport.java \
    | grep -v GlobalHotkey)
javac -d "$OUT" "${PURE[@]}"
javac -cp "$OUT" -d "$OUT" tools/DesktopWindowResizeRobotTest.java

if [ -n "${DISPLAY:-}" ]; then
    java -cp "$OUT" DesktopWindowResizeRobotTest
elif command -v xvfb-run >/dev/null 2>&1; then
    xvfb-run -a -s "-screen 0 1600x1000x24" java -cp "$OUT" DesktopWindowResizeRobotTest
else
    echo "no display and no xvfb-run: DesktopWindowResizeRobotTest not run" >&2
    exit 2
fi
