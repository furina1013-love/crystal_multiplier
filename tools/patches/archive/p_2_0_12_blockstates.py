#!/usr/bin/env python3
"""2.0.12: rebuild the four processing machine blockstate files.

The advanced / elite / ultimate blockstates had been overwritten with tool output text instead of
JSON, so those three machines had no model at all - the game rendered them as the missing model
(the magenta/black cube) and the client could not target them properly. This script writes all four
files from one template and validates the result.

Run from the repository root:  python3 tools/patches/p_2_0_12_blockstates.py
"""
import io
import json
import os

NAMES = ["processing_machine", "processing_machine_advanced", "processing_machine_elite",
         "processing_machine_ultimate"]
TREES = ["", "versions/1.21.1/"]
FACINGS = [("north", 0), ("east", 90), ("south", 180), ("west", 270)]


def build_variants():
    variants = {}
    for facing, rotation in FACINGS:
        for active in (False, True):
            variants["facing=%s,active=%s" % (facing, "true" if active else "false")] = {
                "model": "crystal_multiplier:block/processing_machine" + ("_active" if active else ""),
                "y": rotation
            }
    return {"variants": variants}


def main():
    for tree in TREES:
        folder = os.path.join(tree, "src/main/resources/assets/crystal_multiplier/blockstates")
        for name in NAMES:
            path = os.path.join(folder, name + ".json")
            data = build_variants()
            with io.open(path, "w", encoding="utf-8") as handle:
                handle.write(json.dumps(data, indent=2) + "\n")
            # read it back: a broken blockstate silently turns the block into the missing model
            with io.open(path, encoding="utf-8") as handle:
                assert json.load(handle)["variants"], path
            print("wrote", path)


if __name__ == "__main__":
    main()
