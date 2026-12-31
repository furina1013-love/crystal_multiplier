#!/usr/bin/env python3
"""2.0.12: loot tables for the advanced / elite / ultimate processing machines.

Only processing_machine.json existed, so breaking the three upgraded machines dropped nothing.
Run from the repository root.
"""
import io
import json
import os

TIERS = ["advanced", "elite", "ultimate"]
TREES = [("", "loot_tables"), ("versions/1.21.1/", "loot_table")]

TEMPLATE = {
    "type": "minecraft:block",
    "pools": [
        {
            "rolls": 1,
            "bonus_rolls": 0,
            "entries": [{"type": "minecraft:item", "name": "crystal_multiplier:processing_machine_%s"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]
        }
    ]
}


def main():
    for tree, folder in TREES:
        target = os.path.join(tree, "src/main/resources/data/crystal_multiplier", folder, "blocks")
        os.makedirs(target, exist_ok=True)
        for tier in TIERS:
            data = json.loads(json.dumps(TEMPLATE))
            data["pools"][0]["entries"][0]["name"] = "crystal_multiplier:processing_machine_" + tier
            path = os.path.join(target, "processing_machine_" + tier + ".json")
            with io.open(path, "w", encoding="utf-8") as handle:
                handle.write(json.dumps(data, indent=2) + "\n")
            print("wrote", path)


if __name__ == "__main__":
    main()
