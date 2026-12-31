package cn.furina.crystalmultiplier.registry;

import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import cn.furina.crystalmultiplier.recipe.auto.AutoCrystalRecipes;
import cn.furina.crystalmultiplier.recipe.auto.AutoProcessingRecipes;
import cn.furina.crystalmultiplier.machine.multiplier.CrystalMultiplierBlock;
import cn.furina.crystalmultiplier.machine.multiplier.CrystalMultiplierBlockEntity;
import cn.furina.crystalmultiplier.recipe.CrystalMultiplicationRecipe;
import cn.furina.crystalmultiplier.machine.common.CrystalTier;
import cn.furina.crystalmultiplier.machine.crafter.CraftingMachineBlock;
import cn.furina.crystalmultiplier.machine.crafter.CraftingMachineBlockEntity;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlock;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.recipe.ProcessingRecipe;
import cn.furina.crystalmultiplier.machine.multiplier.CrystalMultiplierMenu;
import cn.furina.crystalmultiplier.machine.crafter.CraftingMachineMenu;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineMenu;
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
import cn.furina.crystalmultiplier.debug.ProcessingDebugCommand;
import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * 全模组唯一的注册装配点：所有 DeferredRegister、方块 / 方块实体 / 菜单 / 配方类型 / 创造模式分页
 * 都在本类声明，并在类初始化时按固定顺序（增殖机 → 配方 → 处理机 → 合成机 → 创造页）完成登记。
 *
 * <p>为什么要集中在一个类里：Mekanism 的 BlockTypeTile 在构建时就要引用「方块实体注册对象」
 * 和「菜单注册对象」，这些对象只有在同一轮循环里先后创建才能拿到，拆成多个类会踩静态初始化顺序。</p>
 *
 * <p>外部只应该通过 register(IEventBus) 挂事件总线，以及读取这里的静态字段</p>
 */
public final class ModRegistry {

    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(CrystalMultiplierMod.MODID);
    public static final TileEntityTypeDeferredRegister BLOCK_ENTITIES = new TileEntityTypeDeferredRegister(CrystalMultiplierMod.MODID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(CrystalMultiplierMod.MODID);

    /** 水晶增殖机四档（按 CrystalTier 顺序）：方块 / 方块实体类型 / 菜单。 */
    public static final List<BlockRegistryObject<CrystalMultiplierBlock, BlockItem>> TIER_BLOCKS = new ArrayList<>();
    public static final List<TileEntityTypeRegistryObject<CrystalMultiplierBlockEntity>> TIER_TILES = new ArrayList<>();
    /** 菜单工厂里引用的注册对象，注册完才会有值，所以不能是 final。 */
    public static ContainerTypeRegistryObject<CrystalMultiplierMenu> MULTIPLIER_CONTAINER;

    /** 处理机四档：方块 / 方块实体类型 / 菜单。 */
    public static final List<BlockRegistryObject<ProcessingMachineBlock, BlockItem>> PROCESSING_BLOCKS = new ArrayList<>();
    public static final List<TileEntityTypeRegistryObject<ProcessingMachineBlockEntity>> PROCESSING_TILES = new ArrayList<>();
    /** 基础档处理机方块（某些地方只需要一个代表方块）。 */
    public static BlockRegistryObject<ProcessingMachineBlock, BlockItem> PROCESSING_BLOCK;
    public static ContainerTypeRegistryObject<ProcessingMachineMenu> PROCESSING_CONTAINER;

    /** 合成机（无能量）。 */
    public static BlockRegistryObject<CraftingMachineBlock, BlockItem> CRAFTING_BLOCK;
    public static TileEntityTypeRegistryObject<CraftingMachineBlockEntity> CRAFTING_TILE;
    public static ContainerTypeRegistryObject<CraftingMachineMenu> CRAFTING_CONTAINER;

    /** 配方类型 / 序列化器 / 创造模式分页。 */
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, CrystalMultiplierMod.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, CrystalMultiplierMod.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CrystalMultiplierMod.MODID);

    public static RegistryObject<RecipeSerializer<?>> MULTIPLICATION_SERIALIZER;
    public static RegistryObject<RecipeSerializer<?>> PROCESSING_SERIALIZER;
    public static RegistryObject<CreativeModeTab> TAB;

    static {
        registerCrystalMultipliers();
        registerRecipes();
        registerProcessingMachines();
        registerCraftingMachine();
        registerCreativeTab();
    }

    private ModRegistry() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        CONTAINERS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        TABS.register(modBus);
    }

    // ===== 水晶增殖机四档 + 菜单 =====
    private static void registerCrystalMultipliers() {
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
    }

    // ===== 配方类型 / 序列化器 =====
    private static void registerRecipes() {
    // ===== Recipes =====
        MULTIPLICATION_SERIALIZER = RECIPE_SERIALIZERS.register("crystal_multiplication",
                CrystalMultiplicationRecipe.Serializer::new);
        RECIPE_TYPES.register("crystal_multiplication", () -> CrystalMultiplicationRecipe.TYPE);
        PROCESSING_SERIALIZER = RECIPE_SERIALIZERS.register("processing",
                ProcessingRecipe.Serializer::new);
        RECIPE_TYPES.register("processing", () -> ProcessingRecipe.TYPE);
    }

    // ===== 处理机四档 + 菜单 =====
    private static void registerProcessingMachines() {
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
    }

    // ===== 合成机 =====
    private static void registerCraftingMachine() {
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
    }

    // ===== 创造模式分页 =====
    private static void registerCreativeTab() {
    TAB = TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.crystal_multiplier"))
                .icon(() -> TIER_BLOCKS.get(TIER_BLOCKS.size() - 1).getItemStack())
                .displayItems((params, output) -> {
                    TIER_BLOCKS.forEach(block -> output.accept(block.getItemStack()));
                    for (BlockRegistryObject<ProcessingMachineBlock, BlockItem> block : PROCESSING_BLOCKS) {
                        output.accept(block);
                    }
                    output.accept(CRAFTING_BLOCK);
                })
                .build());
    }
}
