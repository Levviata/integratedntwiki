#!/usr/bin/env bash
# Usage: tools/dump-api.sh <gradle-project-dir> <class-list-file> <out-file>
# Prints the public API (javap -public) of the listed classes from the project's compile classpath. CI publishes the result.
set -u
dir="$1"; list="$2"; out="$3"
cp=$(cd "$dir" && gradle -q printCompileClasspath 2>/dev/null | grep '^CP=' | cut -c4-)
: > "$out"
echo "classpath entries: $(echo "$cp" | tr ':' '\n' | wc -l)" >> "$out"
echo "$cp" | tr ':' '\n' | sed 's|.*/||' | head -80 >> "$out"
while read -r c; do
  case "$c" in ''|'#'*) continue;; esac
  echo "" >> "$out"; echo "##### $c" >> "$out"
  javap -cp "$cp" -public "$c" >> "$out" 2>&1
done < "$list"
