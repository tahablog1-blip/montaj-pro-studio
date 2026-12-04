#!/usr/bin/env python3
"""Static check of string resources; it needs no Android SDK.

Fails when code refers to a missing string, when the languages disagree on format
arguments, or when a call passes the wrong number of arguments to stringResource.
"""
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "core-ui/src/main/res"


def load(folder):
    tree = ET.parse(RES / folder / "strings.xml")
    return {node.get("name"): node.text or "" for node in tree.getroot()}


def arguments(text):
    return sorted(set(re.findall(r"%(\d+)\$[sd]", text)))


def call_arguments(source, start):
    """Counts the top-level commas of a call whose opening parenthesis is before start."""
    depth, commas, index, last = 0, 0, start, start
    while index < len(source):
        char = source[index]
        if char == '"':
            index += 1
            while source[index] != '"':
                index += 2 if source[index] == "\\" else 1
        elif char in "([{":
            depth += 1
        elif char in ")]}":
            if depth == 0:
                trailing = source[last:index].strip() == ""
                return commas - 1 if commas and trailing else commas
            depth -= 1
        elif char == "," and depth == 0:
            commas += 1
            last = index + 1
        index += 1
    return commas


def main():
    problems = []
    languages = {folder: load(folder) for folder in ("values", "values-ar", "values-en")}
    default = languages["values"]
    for folder, strings in languages.items():
        for name in sorted(set(default) ^ set(strings)):
            problems.append(f"{folder}: string set differs at {name}")
        for name, text in strings.items():
            if name in default and arguments(text) != arguments(default[name]):
                problems.append(f"{folder}: format arguments differ for {name}")
    if languages["values"] != languages["values-ar"]:
        problems.append("values and values-ar must be identical")

    used = set()
    sources = list(ROOT.glob("*/src/*/kotlin/**/*.kt")) + list(ROOT.glob("*/src/main/AndroidManifest.xml"))
    for path in sources:
        source = path.read_text(encoding="utf-8")
        used.update(re.findall(r"(?:R\.string\.|@string/)([a-z0-9_]+)", source))
        for match in re.finditer(r"(?:stringResource|getString)\(\s*R\.string\.([a-z0-9_]+)", source):
            name = match.group(1)
            if name not in default:
                continue
            expected = len(arguments(default[name]))
            given = call_arguments(source, match.end())
            # A string fetched without arguments may be formatted later with String.format.
            if given and given != expected:
                problems.append(f"{path.relative_to(ROOT)}: {name} takes {expected} arguments, got {given}")

    for name in sorted(used - set(default)):
        problems.append(f"missing string: {name}")
    for name in sorted(set(default) - used):
        problems.append(f"unused string: {name}")

    for problem in problems:
        print(problem)
    print(f"{len(default)} strings, {len(used)} referenced, {len(problems)} problems")
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
