#!/usr/bin/env bash
# Publishes a CI log to the orphan branch "ci-logs" (files ci-logs/<name>.log) so it can be read without the Actions log download.
# Usage: tools/push-ci-log.sh <name> <file>      Needs: permissions contents: write, GITHUB_TOKEN in the environment.
set -u
name="$1"; file="$2"
[ -f "$file" ] || { echo "no log file $file"; exit 0; }
work="$(mktemp -d)"
cp "$file" "$work/_log"
repo="https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git"
for attempt in 1 2 3 4 5; do
  rm -rf "$work/repo"
  if git ls-remote --exit-code --heads "$repo" ci-logs >/dev/null 2>&1; then
    git clone --quiet --depth 1 --branch ci-logs "$repo" "$work/repo"
  else
    git init --quiet "$work/repo"; git -C "$work/repo" checkout --quiet -b ci-logs
    git -C "$work/repo" remote add origin "$repo"
  fi
  mkdir -p "$work/repo/logs"
  # keep logs small: the tail is what matters
  tail -c 900000 "$work/_log" > "$work/repo/logs/$name.log"
  git -C "$work/repo" add -A
  git -C "$work/repo" -c user.name=ci -c user.email=ci@users.noreply.github.com commit --quiet -m "log: $name (run ${GITHUB_RUN_ID:-?})" || exit 0
  git -C "$work/repo" push --quiet origin ci-logs && { echo "log pushed: ci-logs/logs/$name.log"; exit 0; }
  sleep $((attempt * 3))
done
echo "could not push log"; exit 0
