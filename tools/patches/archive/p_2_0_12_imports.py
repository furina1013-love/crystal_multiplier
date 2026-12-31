#!/usr/bin/env python3
"""2.0.12: add the imports the getDestroyProgress override needs (1.20.1 tree).

The breakable patch inserted the method but the import replacement only matched the 1.21.1 tree,
so the 1.20.1 build failed on BlockGetter / BlockEntity / Nullable. Run from the repository root.
"""
import io
import os

NEEDED = [
    ("net.minecraft.world.level.BlockGetter", "import net.minecraft.world.level.Level;"),
    ("net.minecraft.world.level.block.entity.BlockEntity", "import net.minecraft.world.level.block.state.BlockState;"),
    ("org.jetbrains.annotations.Nullable", "import net.minecraft.world.level.material.MapColor;"),
]

for tree in ["", "versions/1.21.1/"]:
    path = os.path.join(tree, "src/main/java/cn/furina/crystalmultiplier/content/ProcessingMachineBlock.java")
    with io.open(path, encoding="utf-8") as handle:
        source = handle.read()
    for fqcn, anchor in NEEDED:
        simple = fqcn.rsplit(".", 1)[1]
        if "import %s;" % fqcn in source:
            continue
        if anchor not in source:
            raise SystemExit("anchor not found in " + path + ": " + anchor)
        source = source.replace(anchor, "import %s;\n%s" % (fqcn, anchor), 1)
        print("added import", fqcn, "to", path)
    with io.open(path, "w", encoding="utf-8") as handle:
        handle.write(source)
