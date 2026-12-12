#!/usr/bin/env python3
"""Validate the shipped datapack example (docs/datapack_example).

The processing recipe is data driven, so the JSON shape is the contract with pack authors.
This checks that both example packs parse and that every recipe carries the keys the
serializer requires - a typo here would only show up as a silently missing recipe in game.
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "docs" / "datapack_example"

# folder name -> (recipe dir, result id key, pack format)
VERSIONS = {
    "1.20.1": ("recipes", "item", 15),
    "1.21.1": ("recipe", "id", 48),
}

errors = []

for version, (recipe_dir, id_key, pack_format) in VERSIONS.items():
    root = BASE / version
    meta_path = root / "pack.mcmeta"
    if not meta_path.is_file():
        errors.append(f"{version}: missing pack.mcmeta")
        continue
    try:
        meta = json.loads(meta_path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        errors.append(f"{version}: pack.mcmeta is not JSON ({exc})")
        continue
    if meta.get("pack", {}).get("pack_format") != pack_format:
        errors.append(f"{version}: pack_format should be {pack_format}")

    recipes = sorted(p for p in (root / "data").rglob("*.json") if p.parent.parent.name == recipe_dir)
    if not recipes:
        errors.append(f"{version}: no example recipe found")
    for path in recipes:
        rel = path.relative_to(root)
        try:
            recipe = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            errors.append(f"{rel}: not JSON ({exc})")
            continue
        if recipe.get("type") != "crystal_multiplier:processing":
            errors.append(f"{rel}: type must be crystal_multiplier:processing")
        if "input" not in recipe:
            errors.append(f"{rel}: missing input")
        result = recipe.get("result")
        if not isinstance(result, dict) or id_key not in result:
            errors.append(f"{rel}: result.{id_key} missing")
        for key in ("energy_per_tick", "ticks"):
            if not isinstance(recipe.get(key), int) or recipe.get(key) <= 0:
                errors.append(f"{rel}: {key} must be a positive integer")

if errors:
    for error in errors:
        print("  FAIL ", error)
    sys.exit(1)
print("  PASS  datapack example is valid for 1.20.1 and 1.21.1")
