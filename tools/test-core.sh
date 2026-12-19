#!/usr/bin/env bash
# Compiles and tests the pure-Kotlin `core` module without the Android SDK or Maven access.
# Uses the Kotlin compiler bundled with a local Gradle install plus a system JUnit 4.
# The normal way to run these tests is `./gradlew :core:test`.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
lib="${GRADLE_LIB:-/opt/gradle/lib}"
junit="${JUNIT_JAR:-/usr/share/java/junit4.jar}"
hamcrest="${HAMCREST_JAR:-/usr/share/java/hamcrest-core.jar}"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT

pick() { ls "$lib"/$1 | head -1; }
stdlib="$(pick 'kotlin-stdlib-2*.jar')"
coroutines="$(pick 'kotlinx-coroutines-core-jvm-*.jar')"
compiler="$(pick 'kotlin-compiler-embeddable-*.jar'):$stdlib:$(pick 'kotlin-script-runtime-*.jar'):$(pick 'kotlin-reflect-*.jar'):$(pick 'kotlin-daemon-embeddable-*.jar'):$(pick 'trove4j-*.jar'):$(pick 'annotations-*.jar'):$coroutines"

java -cp "$compiler" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
  -no-stdlib -no-reflect -jvm-target 17 \
  -classpath "$stdlib:$coroutines:$junit" -d "$out" \
  "$root/core/src/main/kotlin" "$root/core/src/test/kotlin"

classes=$(cd "$out" && find . -name '*Test.class' | sed 's|^\./||; s|\.class$||; s|/|.|g' | sort)
java -cp "$out:$root/core/src/main/resources:$stdlib:$coroutines:$junit:$hamcrest" org.junit.runner.JUnitCore $classes
