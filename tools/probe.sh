#!/usr/bin/env bash
exec >probe.out 2>&1
sec() { echo; echo "######## $*"; }
clone() { git clone --quiet --depth 1 "$1" "$2" 2>&1 | tail -2; }
sec "GTNHGradle JVMDowngraderModule (full)"; clone https://github.com/GTNewHorizons/GTNHGradle gg
cat gg/src/main/java/com/gtnewhorizons/gtnhgradle/modules/JVMDowngraderModule.java | sed -n 200,520p
sec "GTNHGradle ModernJavaSyntaxMode + toolchain"
cat gg/src/main/java/com/gtnewhorizons/gtnhgradle/ModernJavaSyntaxMode.java | head -80
grep -rn "toolchain\|Toolchain" gg/src/main/java/com/gtnewhorizons/gtnhgradle/modules/*.java | head -40
sec "RFG docs/minecraft.md"; clone https://github.com/GTNewHorizons/RetroFuturaGradle rfg
head -c 9000 rfg/docs/minecraft.md
sec "RFG reobf task"
grep -rn "reobfJar\|ReobfuscatedJar" rfg/plugin/src/main/java --include=*.java | head -20
sed -n 1,80p rfg/plugin/src/main/java/com/gtnewhorizons/retrofuturagradle/mcp/ReobfuscatedJar.java
sec "JvmDowngrader coverage: net.http"
clone https://github.com/unimined/JvmDowngrader jd
grep -n -i "net/http\|java.net.http\|HttpClient" -r jd/docs jd/java-api/src 2>/dev/null | head -20
ls jd/java-api/src/main 2>/dev/null; find jd/java-api -maxdepth 6 -type d | head -40
