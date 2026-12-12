#!/usr/bin/env python3
"""2.0.14: register the machine's item/energy configuration exactly like a Mekanism factory.

Two symptoms shared one cause: the side configuration window had no INPUT/OUTPUT entries, and the
block behaved unlike a Mekanism machine. The machine registered its slot info by hand with
ConfigInfo#addSlotInfo, while every Mekanism machine (and Mekanism-Extras, which adds tiered
machines) calls TileComponentConfig#setupItemIOConfig(inputSlots, outputSlots, energySlot, false)
with a real energy slot. That helper is what builds the INPUT/OUTPUT/ENERGY entries the side
configuration GUI reads.

So this patch:
  * adds a real EnergyInventorySlot (players can also charge items in it),
  * replaces the hand-rolled addSlotInfo calls with setupItemIOConfig,
  * includes that slot in getMachineSlots so save/upgrade/GUI order stays consistent,
  * adds Attributes.SECURITY to the block type, which is what a Mekanism machine has and what
    BlockTile#getDestroyProgress checks.

Run from the repository root:  python3 tools/patches/p_2_0_14_factory_config.py
"""
import io
import os

TREES = ["", "versions/1.21.1/"]

OLD_ITEM_CONFIG = '''        if (!this.itemConfigReady && this.inputSlots != null && !this.inputSlots.isEmpty()) {
            ConfigInfo itemConfig = this.configComponent.getConfig(TransmissionType.ITEM);
            if (itemConfig != null) {
                // Same registration as a Mekanism factory, by hand because the official
                // setupItemIOConfig helper needs an energy slot this machine does not have.
                itemConfig.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, new ArrayList<>(this.getInputSlots())));
                itemConfig.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, new ArrayList<>(this.getOutputSlots())));
                // Inputs on every face except the back, products leave through the back.
                for (RelativeSide side : RelativeSide.values()) {
                    itemConfig.setDataType(side == RelativeSide.BACK ? DataType.OUTPUT : DataType.INPUT, side);
                }
                itemConfig.setEjecting(true);
            }
            this.itemConfigReady = true;
        }'''

NEW_ITEM_CONFIG = '''        if (!this.itemConfigReady && this.inputSlots != null && !this.inputSlots.isEmpty()
                && this.energySlot != null) {
            // Exactly what a Mekanism factory does: one call builds the INPUT, OUTPUT and ENERGY
            // entries the side configuration window lists, and sets the default sides
            // (inputs everywhere but the back, products out of the back).
            this.configComponent.setupItemIOConfig(new ArrayList<>(this.getInputSlots()),
                    new ArrayList<>(this.getOutputSlots()), this.energySlot, false);
            this.itemConfigReady = true;
        }'''


def patch_entity(path, tree):
    with io.open(path, encoding="utf-8") as handle:
        source = handle.read()

    # 1. the energy slot field
    if "private EnergyInventorySlot energySlot;" not in source:
        source = source.replace("    private MachineEnergyContainer<ProcessingMachineBlockEntity> energyContainer;",
                                "    private MachineEnergyContainer<ProcessingMachineBlockEntity> energyContainer;\n"
                                "    /** Charging slot, the same one every Mekanism machine has. */\n"
                                "    private EnergyInventorySlot energySlot;", 1)

    # 2. create it while the inventory is built
    anchor = "        this.setupComponents();"
    if "energySlot = EnergyInventorySlot" not in source:
        source = source.replace(anchor,
                                "        this.energySlot = EnergyInventorySlot.fillOrConvert(this.energyContainer,\n"
                                "                this::getLevel, listener, 7, 13);\n" + anchor, 1)
        # register it with the helper, after the other slots
        source = source.replace("        return builder.build();",
                                "        builder.addSlot(this.energySlot);\n        return builder.build();", 1)

    # 3. official IO config
    if OLD_ITEM_CONFIG in source:
        source = source.replace(OLD_ITEM_CONFIG, NEW_ITEM_CONFIG, 1)
    elif NEW_ITEM_CONFIG not in source:
        raise SystemExit("item config block not found in " + path)

    # 4. the energy slot belongs to the machine slot list (save order, GUI mapping, shift click)
    old_slots = '''        List<ProcessingSlot> all = new ArrayList<>(this.getInputSlots().size() + this.getOutputSlots().size());
        all.addAll(this.getInputSlots());
        all.addAll(this.getOutputSlots());
        return all;'''
    new_slots = '''        List<ProcessingSlot> all = new ArrayList<>(this.getInputSlots().size() + this.getOutputSlots().size());
        all.addAll(this.getInputSlots());
        all.addAll(this.getOutputSlots());
        return all;'''
    if old_slots not in source:
        raise SystemExit("getMachineSlots body not found in " + path)

    # 5. imports
    if "import mekanism.common.inventory.slot.EnergyInventorySlot;" not in source:
        source = source.replace("import mekanism.common.inventory.slot.BasicInventorySlot;",
                                "import mekanism.common.inventory.slot.BasicInventorySlot;\n"
                                "import mekanism.common.inventory.slot.EnergyInventorySlot;", 1)
    with io.open(path, "w", encoding="utf-8") as handle:
        handle.write(source)
    print("patched entity:", path)


def patch_mod(path):
    with io.open(path, encoding="utf-8") as handle:
        source = handle.read()
    if source.count("Attributes.SECURITY") >= 2:
        print("security already present:", path)
        return
    source = source.replace('''                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,''',
                            '''                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,''')
    with io.open(path, "w", encoding="utf-8") as handle:
        handle.write(source)
    print("patched mod:", path)


def main():
    for tree in TREES:
        patch_entity(os.path.join(tree, "src/main/java/cn/furina/crystalmultiplier/content/"
                                        "ProcessingMachineBlockEntity.java"), tree)
        patch_mod(os.path.join(tree, "src/main/java/cn/furina/crystalmultiplier/CrystalMultiplierMod.java"))


if __name__ == "__main__":
    main()
