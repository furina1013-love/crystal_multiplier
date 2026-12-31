#!/usr/bin/env python3
"""2.0.13: the processing machine gets its own textures back.

2.0.12 pointed the processing machine at the crystal machine's textures (side_crystal_* / basic_front)
to prove whether the assets were at fault. They were not - the blockstates were corrupted - so the
machine goes back to its own textures, still on the proven machine_base model.

Run from the repository root:  python3 tools/patches/p_2_0_13_own_textures.py
"""
import io
import json
import os

TREES = ["", "versions/1.21.1/"]

MODEL = {
    "parent": "crystal_multiplier:block/machine_base",
    "textures": {
        "sides": "crystal_multiplier:block/machine/processing_side",
        "up": "crystal_multiplier:block/machine/processing_top",
        "down": "crystal_multiplier:block/machine/processing_top",
        "front": "crystal_multiplier:block/machine/processing_front"
    }
}

ACTIVE = {
    "parent": "crystal_multiplier:block/processing_machine",
    "textures": {
        "front": "crystal_multiplier:block/machine/processing_front_active"
    }
}


def main():
    for tree in TREES:
        base = os.path.join(tree, "src/main/resources/assets/crystal_multiplier/models/block")
        for name, data in (("processing_machine", MODEL), ("processing_machine_active", ACTIVE)):
            path = os.path.join(base, name + ".json")
            with io.open(path, "w", encoding="utf-8") as handle:
                handle.write(json.dumps(data, indent=2) + "\n")
            with io.open(path, encoding="utf-8") as handle:
                assert json.load(handle)["textures"]["front"].endswith(("processing_front", "processing_front_active")), path
            print("wrote", path)


if __name__ == "__main__":
    main()
