#!/usr/bin/env python3
"""2.1.0 (1.20.1 tree): register the crafting machine (block, tile, container, tab entry)."""
import io

P = "src/main/java/cn/furina/crystalmultiplier/CrystalMultiplierMod.java"
s = io.open(P, encoding="utf-8").read()

def rep(old, new):
    global s
    if old not in s:
        raise SystemExit("anchor missing: " + old[:60])
    s = s.replace(old, new, 1)

rep("import cn.furina.crystalmultiplier.content.CrystalTier;",
    "import cn.furina.crystalmultiplier.content.CrystalTier;\nimport cn.furina.crystalmultiplier.content.CraftingMachineBlock;\nimport cn.furina.crystalmultiplier.content.CraftingMachineBlockEntity;")
rep("import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;",
    "import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;\nimport cn.furina.crystalmultiplier.menu.CraftingMachineMenu;")

rep("""    /** Has to stay non final: the menu factory needs the registry object that is created with it. */
    public static ContainerTypeRegistryObject<ProcessingMachineMenu> PROCESSING_CONTAINER;
""",
    """    /** Has to stay non final: the menu factory needs the registry object that is created with it. */
    public static ContainerTypeRegistryObject<ProcessingMachineMenu> PROCESSING_CONTAINER;

    // ===== Crafting machine (no energy, vanilla crafting recipes only) =====
    public static BlockRegistryObject<CraftingMachineBlock, BlockItem> CRAFTING_BLOCK;
    public static TileEntityTypeRegistryObject<CraftingMachineBlockEntity> CRAFTING_TILE;
    /** Has to stay non final: the menu factory needs the registry object that is created with it. */
    public static ContainerTypeRegistryObject<CraftingMachineMenu> CRAFTING_CONTAINER;
""")

rep("""        PROCESSING_CONTAINER = CONTAINERS.register("processing_machine", ProcessingMachineBlockEntity.class,
                (id, inventory, tile) -> new ProcessingMachineMenu(id, inventory, tile));
""",
    """        PROCESSING_CONTAINER = CONTAINERS.register("processing_machine", ProcessingMachineBlockEntity.class,
                (id, inventory, tile) -> new ProcessingMachineMenu(id, inventory, tile));

        // ===== Crafting machine =====
        // No energy attribute and no energy config: the machine is a vanilla crafting table turned
        // into a block. Attributes.SECURITY keeps the usual Mekanism access tab and, just as
        // important, makes BlockTile#getDestroyProgress work like every other Mekanism machine.
        BlockTypeTile<CraftingMachineBlockEntity> craftingType = BlockTypeTile.BlockTileBuilder
                .<CraftingMachineBlockEntity>createBlock(() -> CRAFTING_TILE,
                        () -> "block.crystal_multiplier.crafting_machine")
                .withGui(() -> CRAFTING_CONTAINER)
                .with(new Attribute[]{
                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,
                        new AttributeStateFacing()
                })
                .build();
        CRAFTING_BLOCK = BLOCKS.register("crafting_machine", () -> new CraftingMachineBlock(craftingType));
        CRAFTING_TILE = BLOCK_ENTITIES.register(CRAFTING_BLOCK, CraftingMachineBlockEntity::new,
                TileEntityMekanism::tickServer, TileEntityMekanism::tickClient);
        CRAFTING_CONTAINER = CONTAINERS.register("crafting_machine", CraftingMachineBlockEntity.class,
                (id, inventory, tile) -> new CraftingMachineMenu(id, inventory, tile));
""")

rep("""                    for (BlockRegistryObject<ProcessingMachineBlock, BlockItem> block : PROCESSING_BLOCKS) {
                        output.accept(block);
                    }
""",
    """                    for (BlockRegistryObject<ProcessingMachineBlock, BlockItem> block : PROCESSING_BLOCKS) {
                        output.accept(block);
                    }
                    output.accept(CRAFTING_BLOCK);
""")

io.open(P, "w", encoding="utf-8").write(s)
print("registered")
