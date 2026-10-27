#!/usr/bin/env bash
# Compiles every source that needs no Minecraft / CEF / loader class and runs all tools/*SelfTest.java.
# Needs only a JDK (25 in CI). Run from the repository root. Works with the bash 3.2 and BSD tools macOS ships (no mapfile, no GNU-only grep),
# with GNU tools on Linux, and in Git Bash on Windows.
set -euo pipefail
S=src/main/java/com/levviata/integratedntwiki
OUT="$(mktemp -d 2>/dev/null || mktemp -d -t ntwiki)"
trap 'rm -rf "$OUT"' EXIT

# pure sources = files that import none of the game / CEF / loader / config types (GlobalHotkey needs the FFM native API)
PURE=()
while IFS= read -r f; do
    if [ -n "$f" ]; then PURE+=("$f"); fi
done < <(grep -LE 'net\.minecraft|org\.cef|com\.mojang|org\.lwjgl|neoforged|WikiConfig|WikiLog' \
    $S/shell/*.java $S/shell/desktop/*.java $S/browser/*.java $S/client/SearchMode.java $S/LogPolicy.java \
    $S/mcef/AutoscrollCursor.java $S/mcef/NativeFeatures.java $S/mcef/SmoothWheel.java $S/mcef/MCEFPlatform.java $S/mcef/ArchiveSupport.java $S/wiki/WikiHtml.java \
    | grep -v GlobalHotkey)
echo "compiling ${#PURE[@]} pure sources"
javac -d "$OUT" "${PURE[@]}"

fail=0
for t in tools/*SelfTest.java; do
    name="$(basename "$t" .java)"
    javac -cp "$OUT" -d "$OUT" "$t"
    echo "== $name"
    # take the test's own exit status (a pipe into tail would hide it), then show the end of its output
    if ! java -cp "$OUT" "$name" > "$OUT/$name.log" 2>&1; then fail=1; echo "!! $name FAILED"; fi
    tail -3 "$OUT/$name.log"
done
exit $fail
