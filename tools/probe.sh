#!/usr/bin/env bash
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
show() { for f in "$@"; do echo "=== $f"; head -c ${MAXB:-9000} "$f" 2>/dev/null || echo "(missing)"; done; }
clone() { git clone --quiet --depth 1 "$1" "$2" 2>&1 | tail -2; }
sec "RetroFuturaGradle"; clone https://github.com/GTNewHorizons/RetroFuturaGradle rfg
( cd rfg && MAXB=14000 show README.MD; show settings.gradle.kts gradle/wrapper/gradle-wrapper.properties gradle.properties; echo "=== example tree"; find example testmod1.12 docs -type f | head -60 )
( cd rfg && for f in $(find example -maxdepth 2 -name 'build.gradle*' -o -maxdepth 2 -name 'settings.gradle*' | head -4) testmod1.12/build.gradle* testmod1.12/settings.gradle* ; do MAXB=7000 show $f; done )
( cd rfg && for f in $(ls docs | head -20); do echo "doc: $f"; done )
sec "GTNHGradle jvmDowngrader wiring"; clone https://github.com/GTNewHorizons/GTNHGradle gg
( cd gg && grep -rIln "jvmdg\|jvmDowngrader\|JvmDowngrader" . 2>/dev/null | head -20; for f in $(grep -rIl "jvmdg" --include=*.kt --include=*.java --include=*.gradle --include=*.kts --include=*.toml . 2>/dev/null | head -4); do echo "=== $f"; grep -n -B3 -A12 "jvmdg\|jvmDowngrader" "$f" | head -150; done )
sec "GT CEu Buildscripts jabel doc"; clone https://github.com/GregTechCEu/Buildscripts bs
( cd bs && MAXB=5000 show docs/jabel.md; grep -n "jabel\|Jabel\|enableModernJavaSyntax\|toolchain\|languageVersion\|targetCompat\|sourceCompat\|release" build.gradle | head -50 )
sec "JvmDowngrader docs"; clone https://github.com/unimined/JvmDowngrader jd
( cd jd && ls docs gradle-plugin javac-plugin; grep -n "version" gradle.properties | head; MAXB=6000 show docs/gradle-plugin.md docs/javac-plugin.md; find docs -type f | head -30 )
sec "MCEF 1.12.2 reference (read-only structure)"; clone https://github.com/montoyo/mcef mcefref
( cd mcefref && git log -1 --format='%H %cd' ; find . -path ./.git -prune -o -name '*.java' -print | head -60; head -c 2500 README.md; cat LICENSE* 2>/dev/null | head -5 )
