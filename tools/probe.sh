#!/usr/bin/env bash
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
show() { for f in "$@"; do echo "=== $f"; head -c ${MAXB:-8000} "$f" 2>/dev/null || echo "(missing)"; done; }
clone() { git clone --quiet --depth 1 "$1" "$2" 2>&1 | tail -2; }
sec "CleanroomModTemplate"; clone https://github.com/CleanroomMC/CleanroomModTemplate.git tpl
( cd tpl && ls -a; find . -path ./.git -prune -o -type f -print | head -60; MAXB=9000 show README.md settings.gradle build.gradle gradle.properties gradle/wrapper/gradle-wrapper.properties; for w in .github/workflows/*.yml; do MAXB=3500 show $w; done; find src -type f | head -20 )
( cd tpl && for f in $(find src -name '*.java' -o -name 'mcmod.info' -o -name '*.json' | head -6); do MAXB=3000 show $f; done )
sec "CleanroomGradle readme"; clone https://github.com/CleanroomMC/CleanroomGradle.git cg
( cd cg && MAXB=6000 show README.md; ls )
