#!/usr/bin/env python3
"""2.0.14 (part 3): create the charging slot inside getInitialInventory, not in the constructor.

The first attempt inserted the creation before the first "this.setupComponents();", which in the
1.21.1 tree sits in the constructor where the slot listener does not exist. The slot has to be built
while the inventory is assembled, exactly like a Mekanism factory does.

Run from the repository root:  python3 tools/patches/p_2_0_14_energy_slot.py
"""
import io
import os

BAD = '''        this.energySlot = EnergyInventorySlot.fillOrConvert(this.energyContainer,
                this::getLevel, listener, 7, 13);
        this.setupComponents();
    }'''

GOOD = '''        this.setupComponents();
    }'''

INVENTORY_ANCHOR = '''        // The side configuration must know the real slot lists, so it is built only now: Mekanism's
        // slot helper asks for it while creating the slots, and an early call would register empty
        // lists, leaving the machine without an item handler (no hopper, no pipe, no AE insertion).
        this.setupComponents();'''

INVENTORY_NEW = '''        // Charging slot, the same one every Mekanism machine has. It must exist before the side
        // configuration is built, because setupItemIOConfig registers it as the ENERGY entry.
        this.energySlot = EnergyInventorySlot.fillOrConvert(this.energyContainer,
                this::getLevel, listener, 7, 13);
        // The side configuration must know the real slot lists, so it is built only now: Mekanism's
        // slot helper asks for it while creating the slots, and an early call would register empty
        // lists, leaving the machine without an item handler (no hopper, no pipe, no AE insertion).
        this.setupComponents();'''

for tree in ["", "versions/1.21.1/"]:
    path = os.path.join(tree, "src/main/java/cn/furina/crystalmultiplier/content/"
                              "ProcessingMachineBlockEntity.java")
    with io.open(path, encoding="utf-8") as handle:
        source = handle.read()
    changed = False
    if BAD in source:
        source = source.replace(BAD, GOOD, 1)
        changed = True
    if INVENTORY_ANCHOR in source:
        head, sep, tail = source.partition(INVENTORY_ANCHOR)
        if "this.energySlot = EnergyInventorySlot" not in head:
            pass
            source = head + INVENTORY_NEW + tail
            changed = True
    if changed:
        with io.open(path, "w", encoding="utf-8") as handle:
            handle.write(source)
        print("fixed", path)
    else:
        print("nothing to do:", path)
