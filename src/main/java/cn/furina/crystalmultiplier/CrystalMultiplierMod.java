package cn.furina.crystalmultiplier;

import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import cn.furina.crystalmultiplier.content.AutoCrystalRecipes;
import cn.furina.crystalmultiplier.content.AutoProcessingRecipes;
import cn.furina.crystalmultiplier.content.CrystalMultiplierBlock;
import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
import cn.furina.crystalmultiplier.content.CrystalMultiplicationRecipe;
import cn.furina.crystalmultiplier.content.CrystalTier;
import cn.furina.crystalmultiplier.content.CraftingMachineBlock;
import cn.furina.crystalmultiplier.content.CraftingMachineBlockEntity;
import cn.furina.crystalmultiplier.content.ProcessingMachineBlock;
import cn.furina.crystalmultiplier.content.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.content.ProcessingRecipe;
import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;
import cn.furina.crystalmultiplier.menu.CraftingMachineMenu;
import cn.furina.crystalmultiplier.menu.ProcessingMachineMenu;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import mekanism.api.Upgrade;
import mekanism.api.math.FloatingLong;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeStateFacing;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.block.attribute.Attributes;
import mekanism.common.content.blocktype.BlockTypeTile;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(CrystalMultiplierMod.MODID)
public class CrystalMultiplierMod {

    public static final String MODID = "crystal_multiplier";

    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(MODID);
    public static final TileEntityTypeDeferredRegister BLOCK_ENTITIES = new TileEntityTypeDeferredRegister(MODID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MODID);

    public static final List<BlockRegistryObject<CrystalMultiplierBlock, BlockItem>> TIER_BLOCKS = new ArrayList<>();
    public static final List<TileEntityTypeRegistryObject<CrystalMultiplierBlockEntity>> TIER_TILES = new ArrayList<>();
    /** Has to stay non final: the menu factory needs the registry object that is created with it. */
    public static ContainerTypeRegistryObject<CrystalMultiplierMenu> MULTIPLIER_CONTAINER;

    // ===== Generic processing machine (crystal_multiplier:processing) =====
    /** Transfer rate of the processing machine (FE/t). */
    private static final int PROCESSING_TRANSFER = 20_000;
    /** Energy buffer of the processing machine (FE). */
    private static final int PROCESSING_CAPACITY = 20_000;

    /** Registered in the static block below: the block type has to exist before the block. */
    public static final java.util.List<BlockRegistryObject<ProcessingMachineBlock, BlockItem>> PROCESSING_BLOCKS =
            new java.util.ArrayList<>();
    public static final java.util.List<TileEntityTypeRegistryObject<ProcessingMachineBlockEntity>> PROCESSING_TILES =
            new java.util.ArrayList<>();
    /** Basic tier block, kept for the places that only need one representative item. */
    public static BlockRegistryObject<ProcessingMachineBlock, BlockItem> PROCESSING_BLOCK;
    /** Has to stay non final: the menu factory needs the registry object that is created with it. */
    public static ContainerTypeRegistryObject<ProcessingMachineMenu> PROCESSING_CONTAINER;

    // ===== Crafting machine (no energy, vanilla crafting recipes only) =====
    public static BlockRegistryObject<CraftingMachineBlock, BlockItem> CRAFTING_BLOCK;
    public static TileEntityTypeRegistryObject<CraftingMachineBlockEntity> CRAFTING_TILE;
    /** Has to stay non final: the menu factory needs the registry object that is created with it. */
    public static ContainerTypeRegistryObject<CraftingMachineMenu> CRAFTING_CONTAINER;

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<RecipeSerializer<?>> MULTIPLICATION_SERIALIZER;
    public static final RegistryObject<RecipeSerializer<?>> PROCESSING_SERIALIZER;
    public static final RegistryObject<CreativeModeTab> TAB;

    static {
        CrystalTier[] tiers = CrystalTier.values();
        for (int index = 0; index < tiers.length; index++) {
            CrystalTier tier = tiers[index];
            int slot = index;
            Attribute[] attributes;
            if (slot + 1 < tiers.length) {
                attributes = new Attribute[]{
                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,
                        new AttributeStateFacing(),
                        new AttributeTier<>(tier),
                        new AttributeUpgradeable(() -> TIER_BLOCKS.get(slot + 1))
                };
            } else {
                attributes = new Attribute[]{
                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,
                        new AttributeStateFacing(),
                        new AttributeTier<>(tier)
                };
            }
            BlockTypeTile<CrystalMultiplierBlockEntity> type = BlockTypeTile.BlockTileBuilder
                    .<CrystalMultiplierBlockEntity>createBlock(() -> TIER_TILES.get(slot),
                            () -> "block.crystal_multiplier." + tier.getRegistryName())
                    .withGui(() -> MULTIPLIER_CONTAINER)
                    .with(attributes)
                    .withEnergyConfig(
                            () -> FloatingLong.create(tier.getBaseTransfer()),
                            () -> FloatingLong.create(tier.getEnergyCapacity()))
                    .withSupportedUpgrades(EnumSet.of(Upgrade.SPEED, Upgrade.ENERGY))
                    .build();
            BlockRegistryObject<CrystalMultiplierBlock, BlockItem> block =
                    BLOCKS.register(tier.getRegistryName(), () -> new CrystalMultiplierBlock(type, tier));
            TIER_BLOCKS.add(block);
            TIER_TILES.add(BLOCK_ENTITIES.register(block, CrystalMultiplierBlockEntity::new,
                    TileEntityMekanism::tickServer, TileEntityMekanism::tickClient));
        }
        MULTIPLIER_CONTAINER = CONTAINERS.register("crystal_multiplier", CrystalMultiplierBlockEntity.class,
                (id, inventory, tile) -> new CrystalMultiplierMenu(id, inventory, tile));



        // ===== Recipes =====
        MULTIPLICATION_SERIALIZER = RECIPE_SERIALIZERS.register("crystal_multiplication",
                CrystalMultiplicationRecipe.Serializer::new);
        RECIPE_TYPES.register("crystal_multiplication", () -> CrystalMultiplicationRecipe.TYPE);
        PROCESSING_SERIALIZER = RECIPE_SERIALIZERS.register("processing",
                ProcessingRecipe.Serializer::new);
        RECIPE_TYPES.register("processing", () -> ProcessingRecipe.TYPE);

        // ===== Generic processing machine (four tiers) =====
        // Same pattern as the crystal multiplier: the block type references the tile register and
        // the menu, the block takes the type, the tile takes the block. Every tier links to the next
        // one through AttributeUpgradeable, so Mekanism's tier installer can upgrade it in place.
        CrystalTier[] processingTiers = CrystalTier.values();
        for (int index = 0; index < processingTiers.length; index++) {
            CrystalTier tier = processingTiers[index];
            int slot = index;
            Attribute[] attributes;
            if (slot + 1 < processingTiers.length) {
                attributes = new Attribute[]{
                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,
                        new AttributeStateFacing(),
                        new AttributeTier<>(tier),
                        new AttributeUpgradeable(() -> PROCESSING_BLOCKS.get(slot + 1))
                };
            } else {
                attributes = new Attribute[]{
                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,
                        new AttributeStateFacing(),
                        new AttributeTier<>(tier)
                };
            }
            String name = "processing_machine" + (tier == CrystalTier.BASIC ? "" : "_" + tier.getSerializedName());
            BlockTypeTile<ProcessingMachineBlockEntity> processingType = BlockTypeTile.BlockTileBuilder
                    .<ProcessingMachineBlockEntity>createBlock(() -> PROCESSING_TILES.get(slot),
                            () -> "block.crystal_multiplier." + name)
                    .withGui(() -> PROCESSING_CONTAINER)
                    .with(attributes)
                    .withEnergyConfig(
                            () -> FloatingLong.create(tier.getBaseTransfer()),
                            () -> FloatingLong.create(tier.getEnergyCapacity()))
                    .withSupportedUpgrades(EnumSet.of(Upgrade.SPEED, Upgrade.ENERGY))
                    .build();
            BlockRegistryObject<ProcessingMachineBlock, BlockItem> processingBlock =
                    BLOCKS.register(name, () -> new ProcessingMachineBlock(processingType, tier));
            PROCESSING_BLOCKS.add(processingBlock);
            PROCESSING_TILES.add(BLOCK_ENTITIES.register(processingBlock, ProcessingMachineBlockEntity::new,
                    TileEntityMekanism::tickServer, TileEntityMekanism::tickClient));
        }
        PROCESSING_BLOCK = PROCESSING_BLOCKS.get(0);
        PROCESSING_CONTAINER = CONTAINERS.register("processing_machine", ProcessingMachineBlockEntity.class,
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

        TAB = TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.crystal_multiplier"))
                .icon(() -> TIER_BLOCKS.get(tiers.length - 1).getItemStack())
                .displayItems((params, output) -> {
                    TIER_BLOCKS.forEach(block -> output.accept(block.getItemStack()));
                    for (BlockRegistryObject<ProcessingMachineBlock, BlockItem> block : PROCESSING_BLOCKS) {
                        output.accept(block);
                    }
                    output.accept(CRAFTING_BLOCK);
                })
                .build());
    }

    public CrystalMultiplierMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CrystalMultiplierConfig.SPEC,
                "crystal_multiplier-common.toml");
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        CONTAINERS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        TABS.register(modBus);
        // Addon crystals (lattra / redstone) have no datapack json: the recipe is generated at
        // reload time whenever the addon mod and its item are actually present.
        MinecraftForge.EVENT_BUS.addListener(CrystalMultiplierMod::onAddReloadListeners);
        // Debug only: feeds a placed machine through the same item handler a hopper uses.
        MinecraftForge.EVENT_BUS.addListener(cn.furina.crystalmultiplier.content.ProcessingDebugCommand::register);
    }

    private static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new AutoCrystalRecipes(event.getServerResources().getRecipeManager()));
        event.addListener(new AutoProcessingRecipes(event.getServerResources().getRecipeManager()));
    }
}
