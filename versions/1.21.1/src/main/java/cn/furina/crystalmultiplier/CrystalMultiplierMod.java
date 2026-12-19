package cn.furina.crystalmultiplier;

import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import cn.furina.crystalmultiplier.content.AutoCrystalRecipes;
import cn.furina.crystalmultiplier.content.AutoProcessingRecipes;
import cn.furina.crystalmultiplier.content.CrystalMultiplicationRecipe;
import cn.furina.crystalmultiplier.content.CrystalMultiplierBlock;
import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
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
import java.util.List;
import mekanism.api.Upgrade;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Entry point of the Crystal Multiplier - NeoForge 1.21.1 port of the 1.20.1/Forge 47 build.
 * <p>
 * Registration summary (all on the mod bus):
 * <ul>
 *   <li>four Mekanism-style blocks + their block entity types (Mek's own deferred registers,
 *       so the block item, the tooltip item and the block entity type stay in sync),</li>
 *   <li>one menu type (Mek's container register),</li>
 *   <li>the {@code crystal_multiplication} recipe type and serializer,</li>
 *   <li>a creative tab,</li>
 *   <li>the common config spec and the recipe-manager reload listener.</li>
 * </ul>
 * 1.21.1 differences against the 1.20.1 source: {@code net.neoforged.*} packages, recipe
 * type/serializer keys from {@link Registries}, energy config is a {@code LongSupplier},
 * upgrade support uses the varargs overload, block entity types go through
 * {@code mekBuilder(...).serverTicker(...).clientTicker(...).build()}, and configs are
 * registered on the {@link ModContainer}. The two 1.20.1 mixins (ItemStack / FriendlyByteBuf)
 * are intentionally NOT ported.
 */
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
    private static final long PROCESSING_TRANSFER = 20_000L;
    /** Energy buffer of the processing machine (FE). */
    private static final long PROCESSING_CAPACITY = 20_000L;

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
            DeferredRegister.create(Registries.RECIPE_TYPE, MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final DeferredHolder<RecipeSerializer<?>, ?> MULTIPLICATION_SERIALIZER;
    public static final DeferredHolder<RecipeSerializer<?>, ?> PROCESSING_SERIALIZER;
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB;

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
                        // Required for comparator output: BlockMekanism#hasAnalogOutputSignal only asks
                        // the tile when the block carries Attributes.COMPARATOR.
                        Attributes.COMPARATOR,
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
                        Attributes.COMPARATOR,
                        new AttributeStateFacing(),
                        new AttributeTier<>(tier)
                };
            }
            // 1.21.1: the block description is a Mekanism ILangEntry (functional: getTranslationKey()),
            // energy config takes LongSuppliers, and supported upgrades are a varargs list.
            String descriptionKey = tier.getDescriptionKey();
            BlockTypeTile<CrystalMultiplierBlockEntity> type = BlockTypeTile.BlockTileBuilder
                    .<CrystalMultiplierBlockEntity>createBlock(() -> TIER_TILES.get(slot), () -> descriptionKey)
                    .withGui(() -> MULTIPLIER_CONTAINER)
                    .with(attributes)
                    .withEnergyConfig(
                            () -> (long) tier.getBaseTransfer(),
                            () -> (long) tier.getEnergyCapacity())
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)
                    .build();
            BlockRegistryObject<CrystalMultiplierBlock, BlockItem> block =
                    BLOCKS.register(tier.getRegistryName(), () -> new CrystalMultiplierBlock(type, tier));
            TIER_BLOCKS.add(block);
            // BlockEntityType.BlockEntitySupplier is (BlockPos, BlockState) -> BE, and that constructor exists
            //  on the block entity (the 1.20.1 IBlockProvider variant became a Holder<Block>).
            TIER_TILES.add(BLOCK_ENTITIES.mekBuilder(block, CrystalMultiplierBlockEntity::new)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .build());
        }
        MULTIPLIER_CONTAINER = CONTAINERS.register("crystal_multiplier", CrystalMultiplierBlockEntity.class,
                (id, inventory, tile) -> new CrystalMultiplierMenu(id, inventory, tile));



        // Recipes keep a single serializer instance: the 1.21.1 sync path looks the serializer up by
        // identity in BuiltInRegistries.RECIPE_SERIALIZER, so the one the recipes report must be the
        // registered one (the recipe class owns SERIALIZER with a private constructor).
        MULTIPLICATION_SERIALIZER = RECIPE_SERIALIZERS.register("crystal_multiplication",
                () -> CrystalMultiplicationRecipe.SERIALIZER);
        RECIPE_TYPES.register("crystal_multiplication", () -> CrystalMultiplicationRecipe.TYPE);
        PROCESSING_SERIALIZER = RECIPE_SERIALIZERS.register("processing",
                () -> ProcessingRecipe.SERIALIZER);
        RECIPE_TYPES.register("processing", () -> ProcessingRecipe.TYPE);

        // ===== Generic processing machine (four tiers) =====
        // Same pattern as the crystal multiplier: every tier links to the next one through
        // AttributeUpgradeable so Mekanism's tier installer can upgrade it in place.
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
                        Attributes.COMPARATOR,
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
                        Attributes.COMPARATOR,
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
                            () -> (long) tier.getBaseTransfer(),
                            () -> (long) tier.getEnergyCapacity())
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)
                    .build();
            BlockRegistryObject<ProcessingMachineBlock, BlockItem> processingBlock =
                    BLOCKS.register(name, () -> new ProcessingMachineBlock(processingType, tier));
            PROCESSING_BLOCKS.add(processingBlock);
            PROCESSING_TILES.add(BLOCK_ENTITIES.mekBuilder(processingBlock, ProcessingMachineBlockEntity::new)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .build());
        }
        PROCESSING_BLOCK = PROCESSING_BLOCKS.get(0);
        PROCESSING_CONTAINER = CONTAINERS.register("processing_machine", ProcessingMachineBlockEntity.class,
                (id, inventory, tile) -> new ProcessingMachineMenu(id, inventory, tile));

        // ===== Crafting machine =====
        // No energy attribute and no energy config: a vanilla crafting table turned into a block.
        BlockTypeTile<CraftingMachineBlockEntity> craftingType = BlockTypeTile.BlockTileBuilder
                .<CraftingMachineBlockEntity>createBlock(() -> CRAFTING_TILE,
                        () -> "block.crystal_multiplier.crafting_machine")
                .withGui(() -> CRAFTING_CONTAINER)
                .with(new Attribute[]{
                        Attributes.INVENTORY,
                        Attributes.ACTIVE,
                        Attributes.REDSTONE,
                        Attributes.SECURITY,
                        Attributes.COMPARATOR,
                        new AttributeStateFacing()
                })
                .build();
        CRAFTING_BLOCK = BLOCKS.register("crafting_machine", () -> new CraftingMachineBlock(craftingType));
        CRAFTING_TILE = BLOCK_ENTITIES.mekBuilder(CRAFTING_BLOCK, CraftingMachineBlockEntity::new)
                .serverTicker(TileEntityMekanism::tickServer)
                .clientTicker(TileEntityMekanism::tickClient)
                .build();
        CRAFTING_CONTAINER = CONTAINERS.register("crafting_machine", CraftingMachineBlockEntity.class,
                (id, inventory, tile) -> new CraftingMachineMenu(id, inventory, tile));

        TAB = TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.crystal_multiplier"))
                .icon(() -> new ItemStack(TIER_BLOCKS.get(tiers.length - 1).asItem()))
                // CreativeModeTab.Output#accept(ItemLike) - BlockRegistryObject is ItemLike.
                .displayItems((params, output) -> {
                    for (BlockRegistryObject<CrystalMultiplierBlock, BlockItem> block : TIER_BLOCKS) {
                        output.accept(block);
                    }
                    for (BlockRegistryObject<ProcessingMachineBlock, BlockItem> block : PROCESSING_BLOCKS) {
                        output.accept(block);
                    }
                    output.accept(CRAFTING_BLOCK);
                })
                .build());
    }

    public CrystalMultiplierMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CrystalMultiplierConfig.SPEC);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        CONTAINERS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        TABS.register(modBus);
        // Addon crystals (lattra / redstone) have no datapack json: the recipe is generated at
        // reload time whenever the addon mod and its item are actually present.
        NeoForge.EVENT_BUS.addListener(CrystalMultiplierMod::onAddReloadListeners);
    }

    private static void onAddReloadListeners(AddReloadListenerEvent event) {
        // TODO(1.21.1): ReloadableServerResources#getRecipeManager() could not be verified against the
        //  1.21.1 bytecode offline (the recipe manager got refactored only in 1.21.2, so this should be
        //  fine) - check on the first compile. AutoCrystalRecipes' constructor signature comes from the
        //  class port itself.
        event.addListener(new AutoCrystalRecipes(event.getServerResources().getRecipeManager()));
        event.addListener(new AutoProcessingRecipes(event.getServerResources().getRecipeManager()));
    }
}
