#!/usr/bin/env bash
# Turns the first compiler / Gradle errors of a build log into GitHub annotations, so a failed build can be read without the raw log.
log="${1:-build.log}"
grep -E "error:|What went wrong|Execution failed|Could not (resolve|find)|FAILURE:" -A2 "$log" | head -60 | tr '\n' '\r' | sed 's/\r--\r/\n/g' | tr '\r' ' ' | head -10 | while IFS= read -r line; do
  echo "::error::${line:0:900}"
done
