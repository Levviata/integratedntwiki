#!/usr/bin/env bash
# Turns the first compiler / Gradle errors of a build log into GitHub annotations, so a failed build can be read without the raw log.
log="${1:-build.log}"
grep -n -E "error:|What went wrong|Execution failed|Could not (resolve|find|get|GET)|FAILURE:|Caused by|Cannot|Received status code|Connection|SSL|Read timed out" "$log" | head -40 | while IFS= read -r line; do
  echo "::error::${line:0:400}"
done
