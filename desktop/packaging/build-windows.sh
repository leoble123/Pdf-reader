#!/usr/bin/env bash
# Builds the portable Windows app (Lumen-PC-<version>-windows-x64.zip) from Linux:
# runnable jar with Windows graphics, a jlinked Windows Java runtime, and Lumen.exe.
# Needs: x86_64-w64-mingw32-gcc / windres, curl, unzip, zip.
set -euo pipefail
cd "$(dirname "$0")/../.."
VERSION=$(grep -o 'const val Version = "[^"]*"' desktop/src/main/kotlin/app/lumen/desktop/Main.kt | cut -d'"' -f2)
JDK_REL="jdk-21.0.13.1%2B2"
JDK_VER="21.0.13.1_2"
WORK=desktop/build/windows
CACHE=desktop/build/jdk-cache
mkdir -p "$WORK" "$CACHE"

./gradlew -q :desktop:lumenJar -PlumenTargets=windows

# Windows JDK for its jmods, plus the same-version Linux JDK to run jlink here.
fetch() { [ -f "$CACHE/$2" ] || curl -fsSL -o "$CACHE/$2" "https://github.com/adoptium/temurin21-binaries/releases/download/$JDK_REL/$1"; }
fetch "OpenJDK21U-jdk_x64_windows_hotspot_$JDK_VER.zip" win.zip
fetch "OpenJDK21U-jdk_x64_linux_hotspot_$JDK_VER.tar.gz" lin.tgz
[ -d "$CACHE/win" ] || { mkdir -p "$CACHE/win" && unzip -q "$CACHE/win.zip" -d "$CACHE/win"; }
[ -d "$CACHE/lin" ] || { mkdir -p "$CACHE/lin" && tar xzf "$CACHE/lin.tgz" -C "$CACHE/lin"; }
WINJDK=$(ls -d "$CACHE"/win/jdk-*)
LINJDK=$(ls -d "$CACHE"/lin/jdk-*)

OUT="$WORK/Lumen"
rm -rf "${OUT:?}"
mkdir -p "$OUT/app"
"$LINJDK/bin/jlink" --module-path "$WINJDK/jmods" \
  --add-modules java.base,java.desktop,java.instrument,java.logging,jdk.unsupported,jdk.crypto.ec,jdk.accessibility,jdk.zipfs \
  --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output "$OUT/runtime"
cp desktop/build/dist/lumen.jar "$OUT/app/lumen.jar"

x86_64-w64-mingw32-windres -I desktop/packaging desktop/packaging/launcher.rc -O coff -o "$WORK/launcher.res"
x86_64-w64-mingw32-gcc -O2 -municode -mwindows -s -o "$OUT/Lumen.exe" desktop/packaging/launcher.c "$WORK/launcher.res"

cp desktop/packaging/README.txt "desktop/packaging/Add to Start menu.cmd" "$OUT/"
ZIP="$PWD/desktop/build/Lumen-PC-$VERSION-windows-x64.zip"
rm -f "$ZIP"
(cd "$WORK" && zip -qr9 "$ZIP" Lumen)
echo "$ZIP"
