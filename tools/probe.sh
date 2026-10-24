#!/usr/bin/env bash
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
show() { for f in "$@"; do echo "=== $f"; head -c ${MAXB:-8000} "$f" 2>/dev/null || echo "(missing)"; done; }
clone() { git clone --quiet --depth 1 "$1" "$2" 2>&1 | tail -2; }
sec "Cleanroom"; clone https://github.com/CleanroomMC/Cleanroom.git cr
( cd cr && ls; MAXB=7000 show README.md; show gradle.properties build.gradle settings.gradle gradle/wrapper/gradle-wrapper.properties )
sec "Cleanroom template"; clone https://github.com/CleanroomMC/TemplateDevEnv.git tpl
( cd tpl && ls -a; find . -path ./.git -prune -o -type f -print | head -50; MAXB=7000 show README.md settings.gradle build.gradle gradle.properties gradle/wrapper/gradle-wrapper.properties .github/workflows/*.yml )
