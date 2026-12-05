#!/usr/bin/env python3
"""Run after a debug build: every injected class must have had its Hilt code generated.

A KSP task has been seen to finish without error and without writing anything for a module.
The app still builds and installs, and only fails when a screen of that module is opened.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
CLASS = re.compile(r"\bclass\s+(\w+)\s+@(?:Assisted)?Inject\s+constructor")
# An annotation, then anything but another class, up to the class it belongs to.
ANNOTATED = r"@{name}\b(?:(?!\bclass\b).)*?\bclass\s+(\w+)"
EXTRA = {"HiltViewModel": "_HiltModules", "HiltWorker": "_AssistedFactory"}


def expected(source):
    """The names of the files the processors have to write for one source file."""
    names = [f"{name}_Factory" for name in CLASS.findall(source)]
    for annotation, suffix in EXTRA.items():
        found = re.findall(ANNOTATED.format(name=annotation), source, re.DOTALL)
        names += [f"{name}{suffix}" for name in found]
    return names


def main():
    problems, checked = [], 0
    for build in sorted(ROOT.glob("*/build.gradle.kts")):
        module = build.parent
        if "ksp(libs.hilt.compiler)" not in build.read_text():
            continue
        generated = module / "build/generated/ksp/debug/java"
        for path in sorted((module / "src/main").rglob("*.kt")):
            source = path.read_text()
            package = re.search(r"^package\s+([\w.]+)", source, re.MULTILINE)
            for name in expected(source):
                checked += 1
                file = generated / package.group(1).replace(".", "/") / f"{name}.java"
                if not file.is_file():
                    problems.append(f"{module.name}: {name} was not generated")
    for problem in problems:
        print(problem)
    print(f"{checked} generated classes expected, {len(problems)} missing")
    return 1 if problems or not checked else 0


if __name__ == "__main__":
    sys.exit(main())
