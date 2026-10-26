#!/usr/bin/env bash
# Checks the Chromium runtime (java-cef natives) that the mod downloads at run time, for every platform it knows (MCEFPlatform):
#   * the archive exists on the download host,
#   * the files CefUtil / MCEF.runtimePresent expect are in it (libraries, jcef_helper, the macOS helper apps),
#   * the main binary really is built for that architecture (`file`).
# Linux ARM64 and Windows ARM64 are known to ship x86-64 binaries (see MCEFPlatform#hasMatchingNatives): they are reported as KNOWN-BAD
# and do not fail the script unless STRICT=1. Any other mismatch fails it.
# Usage: tools/check-natives.sh [commit]      (default: jcef_commit from gradle.properties)
#        NATIVES_DIR=/some/cache tools/check-natives.sh     reuse archives already downloaded there
# Needs curl, tar and file. Works with the BSD tools of macOS and with GNU tools.
set -uo pipefail
HOST="${MCEF_HOST:-https://mcef-download.cinemamod.com}"
UA="IntegratedNTWiki-MCEF/1.0 (Minecraft mod; +https://github.com/Levviata/integratedntwiki)"
COMMIT="${1:-$(sed -n 's/^jcef_commit=//p' gradle.properties | head -1)}"
[ -n "$COMMIT" ] || { echo "no jcef commit (give it as an argument or run from the repository root)"; exit 2; }
WORK="${NATIVES_DIR:-$(mktemp -d 2>/dev/null || mktemp -d -t ntnat)}"
mkdir -p "$WORK"
fails=0; known=0

check() { # platform  required-entry...  --  binary-entry  expected-file-pattern
    local p="$1"; shift
    local required=()
    while [ "$1" != "--" ]; do required+=("$1"); shift; done
    shift
    local binary="$1" pattern="$2"
    local tgz="$WORK/$p.tar.gz" list="$WORK/$p.list"
    if [ ! -s "$tgz" ]; then
        curl -fsSL -m 900 -A "$UA" -o "$tgz" "$HOST/java-cef-builds/$COMMIT/$p.tar.gz" || { echo "FAIL  $p: download failed"; fails=$((fails+1)); return; }
    fi
    tar tzf "$tgz" > "$list" || { echo "FAIL  $p: not a readable tar.gz"; fails=$((fails+1)); return; }
    local missing=""
    for r in "${required[@]}"; do grep -qxF "$p/$r" "$list" || missing="$missing [$r]"; done
    if [ -n "$missing" ]; then echo "FAIL  $p: missing$missing"; fails=$((fails+1)); return; fi
    local dir="$WORK/x_$p"; rm -rf "$dir"; mkdir -p "$dir"
    tar xzf "$tgz" -C "$dir" "$p/$binary" || { echo "FAIL  $p: cannot extract $binary"; fails=$((fails+1)); return; }
    local kind; kind="$(file -b "$dir/$p/$binary")"
    if echo "$kind" | grep -Eqi "$pattern"; then
        echo "ok    $p: layout complete, $binary is: $(echo "$kind" | cut -c1-60)"
    elif [ "$p" = linux_arm64 ] || [ "$p" = windows_arm64 ]; then
        echo "KNOWN-BAD $p: $binary is '$(echo "$kind" | cut -c1-60)', not ARM64"; known=$((known+1))
    else
        echo "FAIL  $p: $binary is '$(echo "$kind" | cut -c1-60)', expected /$pattern/"; fails=$((fails+1))
    fi
}

check linux_amd64   libjcef.so libcef.so jcef_helper -- libcef.so 'x86-64'
check linux_arm64   libjcef.so libcef.so jcef_helper -- libcef.so 'aarch64'
check windows_amd64 jcef.dll libcef.dll jcef_helper.exe -- libcef.dll 'x86-64'
check windows_arm64 jcef.dll libcef.dll jcef_helper.exe -- libcef.dll 'aarch64|arm64|ARM'
for a in macos_amd64:x86_64 macos_arm64:arm64; do
    p="${a%%:*}"; arch="${a##*:}"
    F="jcef_app.app/Contents/Frameworks"
    check "$p" libjcef.dylib "$F/Chromium Embedded Framework.framework/Chromium Embedded Framework" \
        "$F/jcef Helper.app/Contents/MacOS/jcef Helper" "$F/jcef Helper (GPU).app/Contents/MacOS/jcef Helper (GPU)" \
        "$F/jcef Helper (Plugin).app/Contents/MacOS/jcef Helper (Plugin)" "$F/jcef Helper (Renderer).app/Contents/MacOS/jcef Helper (Renderer)" \
        "$F/jcef Helper (Alerts).app/Contents/MacOS/jcef Helper (Alerts)" \
        -- "$F/jcef Helper.app/Contents/MacOS/jcef Helper" "Mach-O.*$arch"
done

echo "commit $COMMIT: $fails failed, $known known-bad"
if [ "$fails" -gt 0 ]; then exit 1; fi
if [ "$known" -gt 0 ] && [ "${STRICT:-0}" = 1 ]; then exit 1; fi
exit 0
