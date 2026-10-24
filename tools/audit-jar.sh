#!/usr/bin/env bash
# Usage: tools/audit-jar.sh <jar> <out-file>
# Checks a legacy (Java 8) build: class-file major versions, and which classes still reference APIs a Java 8 runtime lacks.
set -u
jar="$1"; out="$2"
: > "$out"
tmp=$(mktemp -d); unzip -q -o "$jar" -d "$tmp" 2>>"$out" || { echo "cannot unzip $jar" >> "$out"; exit 0; }
echo "jar: $jar ($(du -h "$jar" | cut -f1))" >> "$out"
echo "== major versions (count per version, main tree)" >> "$out"
find "$tmp" -name '*.class' -not -path '*/META-INF/versions/*' | while read -r f; do
  printf '%d\n' $(( $(xxd -s 6 -l 2 -p "$f" | sed 's/^/0x/') )); done | sort | uniq -c >> "$out"
echo "== multi-release trees" >> "$out"
ls "$tmp/META-INF/versions" 2>/dev/null >> "$out"
for api in 'java/net/http' 'java/lang/foreign' 'java/lang/invoke/VarHandle' 'java/util/concurrent/Flow' 'java/lang/Record' 'java/lang/runtime/ObjectMethods'; do
  echo "== classes (main tree) referencing $api" >> "$out"
  grep -rl --include='*.class' -a "$api" "$tmp" 2>/dev/null | grep -v '/META-INF/versions/' | sed "s|$tmp/||" | head -30 >> "$out"
done
echo "== downgraded API stub packages shaded into the jar" >> "$out"
find "$tmp" -maxdepth 4 -type d \( -name 'jvmdg' -o -name 'downgraded' \) 2>/dev/null | sed "s|$tmp/||" | head >> "$out"
echo "== classes per package (top 40)" >> "$out"
find "$tmp" -name '*.class' -not -path '*/META-INF/versions/*' | sed "s|$tmp/||; s|/[^/]*$||" | sort | uniq -c | sort -rn | head -40 >> "$out"
echo "== top-level entries" >> "$out"
ls "$tmp" >> "$out"
echo "== WikiSession constant-pool http/downgrade references" >> "$out"
strings -a "$tmp/com/levviata/integratedntwiki/wiki/WikiSession.class" | grep -iE 'http|jvmdg|wagyourtail|stub' | sort -u | head -30 >> "$out"
echo "== any class path containing jvmdg/wagyourtail/stub" >> "$out"
find "$tmp" \( -iname '*jvmdg*' -o -iname '*wagyourtail*' \) | sed "s|$tmp/||" | head -20 >> "$out"
echo "== multi-release version 21 tree (package counts)" >> "$out"
find "$tmp/META-INF/versions" -name '*.class' 2>/dev/null | sed "s|$tmp/||; s|/[^/]*$||" | sort | uniq -c | sort -rn | head -15 >> "$out"
echo "== stub-looking classes in main tree (java/ or xyz/ prefixes)" >> "$out"
find "$tmp" -name '*.class' -not -path '*/META-INF/*' | sed "s|$tmp/||" | grep -E '^(java|javax|xyz)/' | head -20 >> "$out"
rm -rf "$tmp"
