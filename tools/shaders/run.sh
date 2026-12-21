#!/usr/bin/env bash
# Compiles and draws every shader without an Android device. Needs Chrome, Playwright and Pillow,
# and the Kotlin compiler bundled with a local Gradle install.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
lib="${GRADLE_LIB:-/opt/gradle/lib}"
output="${1:-$root/build/shaders}"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

pick() { ls "$lib"/$1 | head -1; }
stdlib="$(pick 'kotlin-stdlib-2*.jar')"
coroutines="$(pick 'kotlinx-coroutines-core-jvm-*.jar')"
compiler="$(pick 'kotlin-compiler-embeddable-*.jar'):$stdlib:$(pick 'kotlin-script-runtime-*.jar'):$(pick 'kotlin-reflect-*.jar'):$(pick 'kotlin-daemon-embeddable-*.jar'):$(pick 'trove4j-*.jar'):$(pick 'annotations-*.jar'):$coroutines"

java -cp "$compiler" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect -jvm-target 17 -classpath "$stdlib:$coroutines" -d "$work/classes" \
  "$root/core/src/main/kotlin" "$root/tools/shaders/Dump.kt"
java -cp "$work/classes:$stdlib:$coroutines" DumpKt > "$work/shaders.json"
python3 -I "$root/tools/shaders/render.py" "$work/shaders.json" "$output"
