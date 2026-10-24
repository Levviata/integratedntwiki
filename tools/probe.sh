#!/usr/bin/env bash
# Research probe for the 1.12.2 / 1.7.10 ports. Output goes to probe.out, published by push-ci-log.sh.
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
show() { for f in "$@"; do echo "=== $f"; head -c 9000 "$f" 2>/dev/null || echo "(missing)"; done; }
clone() { git clone --quiet --depth 1 "$1" "$2" 2>&1 | tail -2; }
sec "GTNH ExampleMod1.7.10"; clone https://github.com/GTNewHorizons/ExampleMod1.7.10 ex17
( cd ex17 && show .java-version settings.gradle.kts build.gradle.kts gradle.properties dependencies.gradle repositories.gradle gradle/wrapper/gradle-wrapper.properties; echo "=== tree"; find . -path ./.git -prune -o -type f -print | head -60; for w in .github/workflows/*.yml; do echo "=== $w"; head -c 3500 "$w"; done )
sec "GregTechCEu Buildscripts"; clone https://github.com/GregTechCEu/Buildscripts bs
( cd bs && show settings.gradle gradle.properties buildscript.properties gradle/wrapper/gradle-wrapper.properties; echo "=== build.gradle head"; head -c 5000 build.gradle; echo "=== tree"; find . -path ./.git -prune -o -type f -print | head -40 )
sec "RetroFuturaGradle"; clone https://github.com/GTNewHorizons/RetroFuturaGradle rfg
( cd rfg && head -c 9000 README.md; echo "=== ls"; ls; echo "=== 1.12.2 mentions"; grep -rIn "1\.12\.2" --include=*.java --include=*.md --include=*.gradle . 2>/dev/null | head -30 )
sec "JvmDowngrader"; clone https://github.com/unimined/JvmDowngrader jd
( cd jd && head -c 6000 README.md; ls )
sec "Maven metadata"
meta() { echo "--- $1"; curl -sS -m 40 "$1" | tr -d '\n' | grep -o '<version>[^<]*' | sed 's/<version>//' | tail -${2:-25} | tr '\n' ' '; echo; }
meta https://nexus.gtnewhorizons.com/repository/public/com/gtnewhorizons/retrofuturagradle/com.gtnewhorizons.retrofuturagradle.gradle.plugin/maven-metadata.xml 15
meta https://nexus.gtnewhorizons.com/repository/public/com/gtnewhorizons/retrofuturagradle/maven-metadata.xml 15
meta https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml 400 | tr ' ' '\n' | grep -E '^1\.(12\.2|7\.10)' | tail -8 | tr '\n' ' '
meta https://maven.blamejared.com/mezz/jei/jei_1.12.2/maven-metadata.xml 10
meta https://plugins.gradle.org/m2/xyz/wagyourtail/jvmdowngrader/xyz.wagyourtail.jvmdowngrader.gradle.plugin/maven-metadata.xml 10
