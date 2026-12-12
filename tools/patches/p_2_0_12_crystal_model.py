#!/usr/bin/env python3
"""2.0.12: make the processing machine reuse the crystal machine's proven model and textures.

The processing machine never rendered correctly (magenta / "missing model"), while the crystal
multiplier next to it renders fine with crystal_multiplier:block/crystal_multiplier. Instead of
guessing further, this patch points the processing block at the exact same model file and the exact
same texture files the crystal machine uses. If the crystal machine renders, the processing machine
must render too - and if it still does not, the assets are proven innocent and the block/state
registration is the only thing left.

Run from the repository root:  python3 tools/patches/p_2_0_12_crystal_model.py
"""
import io
import json
import os

TREES = ["", "versions/1.21.1/"]

MODEL = {
    "parent": "crystal_multiplier:block/machine_base",
    "textures": {
        "sides": "crystal_multiplier:block/machine/side_crystal_a",
        "up": "crystal_multiplier:block/machine/side_crystal_b",
        "down": "crystal_multiplier:block/machine/side_crystal_c",
        "front": "crystal_multiplier:block/machine/basic_front"
    }
}

ACTIVE = {
    "parent": "crystal_multiplier:block/processing_machine",
    "textures": {
        "front": "crystal_multiplier:block/machine/basic_front_active"
    }
}


def main():
    for tree in TREES:
        base = os.path.join(tree, "src/main/resources/assets/crystal_multiplier/models/block")
        with io.open(os.path.join(base, "processing_machine.json"), "w", encoding="utf-8") as handle:
            handle.write(json.dumps(MODEL, indent=2) + "\n")
        with io.open(os.path.join(base, "processing_machine_active.json"), "w", encoding="utf-8") as handle:
            handle.write(json.dumps(ACTIVE, indent=2) + "\n")
        print("model rewritten in", tree or "1.20.1")


if __name__ == "__main__":
    main()
