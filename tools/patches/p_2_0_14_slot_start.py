#!/usr/bin/env python3
"""2.0.14 (part 2): the machine slots are always the first slots of the container.

Adding the charging slot changed how many slots the tile registers, so the old formula
(slots - 36 - machineSlots) no longer pointed at the first machine slot. The tile registers its
slots first and MekanismTileContainer appends the player inventory afterwards, so the machine
slots start at index 0.

Run from the repository root:  python3 tools/patches/p_2_0_14_slot_start.py
"""
import io
import os

OLD = '''    /** Index of the first machine slot in {@link #slots}. Works for both the server and the client. */
    public int getMachineSlotStart() {
        return this.slots.size() - 36 - this.getMachineSlots().size();
    }'''

NEW = '''    /**
     * Index of the first machine slot in {@link #slots}.
     *
     * <p>The tile registers its slots first and {@code MekanismTileContainer} appends the 36 player
     * slots afterwards, so the machine slots always start at 0 - no arithmetic needed (the old
     * subtraction broke as soon as the machine gained its charging slot).</p>
     */
    public int getMachineSlotStart() {
        return 0;
    }'''

for tree in ["", "versions/1.21.1/"]:
    path = os.path.join(tree, "src/main/java/cn/furina/crystalmultiplier/menu/ProcessingMachineMenu.java")
    with io.open(path, encoding="utf-8") as handle:
        source = handle.read()
    if OLD not in source:
        if NEW in source:
            print("already patched:", path)
            continue
        raise SystemExit("anchor not found in " + path)
    source = source.replace(OLD, NEW, 1)
    with io.open(path, "w", encoding="utf-8") as handle:
        handle.write(source)
    print("patched", path)
