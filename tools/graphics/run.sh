#!/usr/bin/env bash
# Draws the football designs without an Android device:
#   tools/graphics/run.sh <output.png> [width height time event prefix columns]
# With TACTICS=1 it draws the tactical elements instead (event and prefix are then ignored).
# A negative time is a fraction of each design's length (-0.5 is the middle).
# Needs Chrome, Playwright, Pillow and the Kotlin compiler bundled with a local Gradle install.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
lib="${GRADLE_LIB:-/opt/gradle/lib}"
output="${1:?output png}"
width="${2:-360}"; height="${3:-640}"; time="${4:--0.5}"; event="${5:--}"; prefix="${6:-}"; columns="${7:-5}"
cache="${GRAPHICS_CACHE:-$root/build/graphics}"
mkdir -p "$cache"

pick() { ls "$lib"/$1 | head -1; }
stdlib="$(pick 'kotlin-stdlib-2*.jar')"
coroutines="$(pick 'kotlinx-coroutines-core-jvm-*.jar')"
compiler="$(pick 'kotlin-compiler-embeddable-*.jar'):$stdlib:$(pick 'kotlin-script-runtime-*.jar'):$(pick 'kotlin-reflect-*.jar'):$(pick 'kotlin-daemon-embeddable-*.jar'):$(pick 'trove4j-*.jar'):$(pick 'annotations-*.jar'):$coroutines"

if [ -n "${REBUILD:-}" ] || [ ! -d "$cache/classes" ]; then
  java -cp "$compiler" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -nowarn \
    -no-stdlib -no-reflect -jvm-target 17 -classpath "$stdlib:$coroutines" -d "$cache/classes" \
    "$root/core/src/main/kotlin" "$root/tools/graphics/Dump.kt" "$root/tools/graphics/TacticsDump.kt" 2>&1 | grep -v "JAVA_OPTIONS\|JAVA_TOOL" || true
fi
main=DumpKt
[ -n "${TACTICS:-}" ] && main=TacticsDumpKt
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$cache/classes:$stdlib:$coroutines" "$main" "$width" "$height" "$time" "$event" "$prefix" > "$cache/scenes.json"
python3 -I "$root/tools/graphics/render.py" "$cache/scenes.json" "$output" "$width" "$height" "$columns" "$root/core-ui/src/main/res/font"
