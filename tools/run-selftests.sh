#!/usr/bin/env bash
# Compiles every source that needs no Minecraft / CEF / loader class and runs all tools/*SelfTest.java.
# Needs only a JDK (25 in CI). Run from the repository root.
set -euo pipefail
S=src/main/java/com/levviata/integratedntwiki
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT

# pure sources = files that import none of the game / CEF / loader / config types (GlobalHotkey needs the FFM native API)
mapfile -t PURE < <(grep -L "net.minecraft\|org.cef\|com.mojang\|org.lwjgl\|neoforged\|WikiConfig\|WikiLog" \
    $S/shell/*.java $S/shell/desktop/*.java $S/browser/*.java $S/client/SearchMode.java $S/LogPolicy.java $S/mcef/AutoscrollCursor.java \
    | grep -v "GlobalHotkey")
echo "compiling ${#PURE[@]} pure sources"
javac -d "$OUT" "${PURE[@]}"

fail=0
for t in tools/*SelfTest.java; do
    name="$(basename "$t" .java)"
    javac -cp "$OUT" -d "$OUT" "$t"
    echo "== $name"
    java -cp "$OUT" "$name" | tail -3 || fail=1
done
exit $fail
