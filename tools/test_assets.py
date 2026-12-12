#!/usr/bin/env python3
"""Validates the resource JSON of the mod, for both source trees.

Why this exists: three processing machine blockstate files had once been overwritten with tool
output text instead of JSON. A broken blockstate does not crash the game - the block just renders as
the missing model (a magenta cube) and becomes hard to interact with, which is very hard to diagnose
from a screenshot. These checks turn that class of bug into a build failure.

Checks per tree:
  * every .json file in assets/ parses
  * every blockstate variant points at a model that exists in this tree
  * every texture a model references (own namespace only) exists
  * no resource file starts with tool output ("<path>" / "<content>")
"""
import glob
import io
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TREES = [ROOT, os.path.join(ROOT, "versions", "1.21.1")]
BAD_PREFIXES = ("<path>", "<content", "</")


def resources(tree):
    return os.path.join(tree, "src", "main", "resources")


def load(path):
    with io.open(path, encoding="utf-8") as handle:
        return json.load(handle)


def check_tree(tree):
    base = resources(tree)
    problems = []
    assets = os.path.join(base, "assets")
    if not os.path.isdir(assets):
        return ["missing assets directory in " + tree]

    for path in glob.glob(os.path.join(assets, "**", "*.json"), recursive=True):
        with io.open(path, encoding="utf-8", errors="replace") as handle:
            head = handle.read(16)
        if head.startswith(BAD_PREFIXES):
            problems.append("corrupted (tool output inside): " + os.path.relpath(path, tree))
            continue
        try:
            load(path)
        except ValueError as exc:
            problems.append("invalid json %s: %s" % (os.path.relpath(path, tree), exc))

    models_dir = os.path.join(assets, "crystal_multiplier", "models")
    textures_dir = os.path.join(assets, "crystal_multiplier", "textures")

    for path in glob.glob(os.path.join(assets, "crystal_multiplier", "blockstates", "*.json")):
        try:
            data = load(path)
        except ValueError:
            continue
        for key, value in (data.get("variants") or {}).items():
            entries = value if isinstance(value, list) else [value]
            for entry in entries:
                model = entry.get("model", "")
                if not model.startswith("crystal_multiplier:"):
                    continue
                target = os.path.join(models_dir, model.split(":", 1)[1] + ".json")
                if not os.path.isfile(target):
                    problems.append("blockstate %s -> missing model %s"
                                    % (os.path.relpath(path, tree), model))

    for path in glob.glob(os.path.join(models_dir, "**", "*.json"), recursive=True):
        try:
            data = load(path)
        except ValueError:
            continue
        for value in (data.get("textures") or {}).values():
            if not isinstance(value, str) or not value.startswith("crystal_multiplier:"):
                continue
            target = os.path.join(textures_dir, value.split(":", 1)[1] + ".png")
            if not os.path.isfile(target):
                problems.append("model %s -> missing texture %s"
                                % (os.path.relpath(path, tree), value))
    return problems


def main():
    failures = []
    for tree in TREES:
        label = "1.20.1" if tree == ROOT else "1.21.1"
        problems = check_tree(tree)
        if problems:
            failures.extend(problems)
            for problem in problems:
                print("  FAIL  [%s] %s" % (label, problem))
        else:
            print("  PASS  [%s] resources are valid" % label)
    if failures:
        sys.exit(1)


if __name__ == "__main__":
    main()
