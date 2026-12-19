package cn.furina.crystalmultiplier.content;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.providers.IBlockProvider;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.TileComponentConfig;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.tile.interfaces.ISideConfiguration;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Containers;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The crafting machine: a vanilla crafting table turned into a machine.
 *
 * <p>It only runs vanilla crafting recipes (anything registered as {@code minecraft:crafting}, so
 * mod recipes work too), needs no energy, and does one craft every {@link #CRAFT_TICKS} ticks while
 * the 3x3 grid forms a recipe and the output slot can take the result. The player decides two
 * things from the GUI: whether the recipe is locked (only the recipe the grid formed when the lock
 * was switched on is crafted) and how many items one grid slot may hold (1 / 4 / 16 / 64, 64 by
 * default when placed).</p>
 */
public class CraftingMachineBlockEntity extends TileEntityMekanism implements ISideConfiguration {

    public static final int GRID_SIZE = 9;
    /** First grid slot; the 3x3 block matches Mekanism's Formulaic Assemblicator (26, 17) pitch 18. */
    public static final int GRID_X = 26;
    public static final int GRID_Y = 17;
    public static final int SLOT_PITCH = 18;
    /** Output slot, same place as the assemblicator's large output slot. */
    public static final int OUTPUT_X = 116;
    public static final int OUTPUT_Y = 17;
    /** Ticks per craft: short enough to feel instant, long enough for the progress arrow to show. */
    public static final int CRAFT_TICKS = 5;
    /** The four selectable grid limits, in cycle order. */
    public static final int[] SLOT_LIMITS = {1, 4, 16, 64};

    /** Never initialise slots here: super() calls getInitialInventory first. */
    @Nullable
    private List<CraftingSlot> gridSlots;
    @Nullable
    private CraftingSlot outputSlot;
    private TileComponentConfig configComponent;
    private TileComponentEjector ejectorComponent;
    private boolean itemConfigReady;

    /** Index into {@link #SLOT_LIMITS}; 3 (64) is the default when the machine is placed. */
    private int slotLimitIndex = 3;
    /** When on, only {@link #lockedRecipe} is crafted, even if the grid later forms another recipe. */
    private boolean recipeLocked;
    @Nullable
    private ResourceLocation lockedRecipe;
    /** Progress of the current craft, 0..{@link #CRAFT_TICKS}. */
    private int craftTicks;

    public CraftingMachineBlockEntity(IBlockProvider blockProvider, BlockPos pos, BlockState state) {
        super(blockProvider, pos, state);
    }

    public CraftingMachineBlockEntity(BlockPos pos, BlockState state) {
        this(CrystalMultiplierMod.CRAFTING_BLOCK, pos, state);
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        this.gridSlots = new ArrayList<>(GRID_SIZE);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.gridSlots.add(CraftingSlot.input(this::currentSlotLimit, listener,
                        GRID_X + col * SLOT_PITCH, GRID_Y + row * SLOT_PITCH));
            }
        }
        this.outputSlot = CraftingSlot.output(this::currentSlotLimit, listener, OUTPUT_X, OUTPUT_Y);
        // The side configuration has to see the real slot lists, so it is built only now (the
        // processing machine learned this the hard way: an early call registers empty lists).
        this.setupComponents();
        InventorySlotHelper builder = InventorySlotHelper.forSideWithConfig(this::getDirection, this::getConfig);
        for (CraftingSlot slot : this.gridSlots) {
            builder.addSlot(slot);
        }
        builder.addSlot(this.outputSlot);
        return builder.build();
    }

    /**
     * Builds the item side configuration from the real slot lists: the 3x3 grid is the input side,
     * the output slot the output side. There is no energy entry because the machine uses none.
     */
    private void setupComponents() {
        if (this.configComponent == null) {
            this.configComponent = new TileComponentConfig(this, TransmissionType.ITEM);
        }
        if (!this.itemConfigReady && this.gridSlots != null && !this.gridSlots.isEmpty() && this.outputSlot != null) {
            ConfigInfo itemConfig = this.configComponent.getConfig(TransmissionType.ITEM);
            if (itemConfig != null) {
                List<mekanism.api.inventory.IInventorySlot> inputs = new ArrayList<>(this.gridSlots);
                List<mekanism.api.inventory.IInventorySlot> io = new ArrayList<>(inputs);
                io.add(this.outputSlot);
                itemConfig.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, inputs));
                itemConfig.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, this.outputSlot));
                itemConfig.addSlotInfo(DataType.INPUT_OUTPUT, new InventorySlotInfo(true, true, io));
                itemConfig.setDefaults();
            }
            this.itemConfigReady = true;
        }
        if (this.ejectorComponent == null && this.itemConfigReady) {
            this.ejectorComponent = new TileComponentEjector(this).setOutputData(this.configComponent, TransmissionType.ITEM);
        }
    }

    @Override
    public TileComponentConfig getConfig() {
        if (this.configComponent == null) {
            this.setupComponents();
        }
        return this.configComponent;
    }

    @Override
    public TileComponentEjector getEjector() {
        if (this.ejectorComponent == null) {
            this.setupComponents();
        }
        return this.ejectorComponent;
    }

    public List<CraftingSlot> getGridSlots() {
        return this.gridSlots == null ? List.of() : this.gridSlots;
    }

    public CraftingSlot getOutputSlot() {
        return this.outputSlot;
    }

    /* ------------------------------------------------------------- settings */

    /** Current grid limit: 1, 4, 16 or 64. */
    public int getSlotLimit() {
        return SLOT_LIMITS[Math.max(0, Math.min(SLOT_LIMITS.length - 1, this.slotLimitIndex))];
    }

    public int getSlotLimitIndex() {
        return this.slotLimitIndex;
    }

    private int currentSlotLimit() {
        return this.getSlotLimit();
    }

    /**
     * Cycles 1 -> 4 -> 16 -> 64 -> 1. When the limit shrinks, items above the new limit are dropped
     * in front of the machine instead of being deleted.
     */
    public void cycleSlotLimit() {
        this.slotLimitIndex = (this.slotLimitIndex + 1) % SLOT_LIMITS.length;
        int limit = this.getSlotLimit();
        if (this.level != null && !this.level.isClientSide && this.gridSlots != null) {
            for (CraftingSlot slot : this.gridSlots) {
                ItemStack stack = slot.getStack();
                if (stack.getCount() > limit) {
                    ItemStack excess = slot.extractItem(stack.getCount() - limit, Action.EXECUTE, AutomationType.INTERNAL);
                    if (!excess.isEmpty()) {
                        Containers.dropItemStack(this.level, this.worldPosition.getX() + 0.5D,
                                this.worldPosition.getY() + 1.0D, this.worldPosition.getZ() + 0.5D, excess);
                    }
                }
            }
        }
        this.markForSave();
    }

    public boolean isRecipeLocked() {
        return this.recipeLocked;
    }

    /**
     * Switches the recipe lock. Locking snapshots the recipe the grid currently forms; while locked
     * only that recipe may run. Locking with no valid recipe keeps the lock armed so the first
     * recipe that appears gets pinned, which is what a player expects after pressing the button.
     */
    public void setRecipeLocked(boolean locked) {
        this.recipeLocked = locked;
        if (locked) {
            CraftingRecipe recipe = this.findMatchingRecipe();
            this.lockedRecipe = recipe == null ? null : recipe.getId();
        } else {
            this.lockedRecipe = null;
        }
        this.markForSave();
    }

    @Nullable
    public ResourceLocation getLockedRecipeId() {
        return this.lockedRecipe;
    }

    /** Progress of the current craft for the GUI arrow, 0-1. */
    public double getCraftProgress() {
        return Math.max(0.0D, Math.min(1.0D, this.craftTicks / (double) CRAFT_TICKS));
    }

    /* ------------------------------------------------------------ processing */

    @Override
    protected void onUpdateServer() {
        super.onUpdateServer();
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        if (this.configComponent == null) {
            this.setupComponents();
        }
        // Same redstone handling as the processing machine: refresh first, then ask Mekanism.
        this.updatePower();
        boolean working = this.tickCrafting(MekanismUtils.canFunction(this));
        if (this.getActive() != working) {
            this.setActive(working);
            this.markForSave();
        }
        if (this.ejectorComponent != null) {
            this.ejectorComponent.tickServer();
        }
    }

    /** One server tick: advance the current craft, finish it after {@link #CRAFT_TICKS} ticks. */
    private boolean tickCrafting(boolean canFunction) {
        if (!canFunction || this.level == null || this.gridSlots == null || this.outputSlot == null) {
            this.craftTicks = 0;
            return false;
        }
        CraftingRecipe recipe = this.resolveRecipe();
        if (recipe == null || !this.canAcceptOutput(recipe)) {
            this.craftTicks = 0;
            return false;
        }
        this.craftTicks++;
        if (this.craftTicks < CRAFT_TICKS) {
            return true;
        }
        this.craftTicks = 0;
        this.craft(recipe);
        return true;
    }

    /** A fresh 3x3 view over the grid slots; vanilla does the actual recipe matching. */
    private CraftingContainer buildGrid() {
        CraftingContainer grid = new TransientCraftingContainer(null, 3, 3);
        if (this.gridSlots != null) {
            for (int i = 0; i < Math.min(GRID_SIZE, this.gridSlots.size()); i++) {
                grid.setItem(i, this.gridSlots.get(i).getStack().copy());
            }
        }
        return grid;
    }

    /** The recipe the grid currently forms, or {@code null}. */
    @Nullable
    private CraftingRecipe findMatchingRecipe() {
        if (this.level == null || this.gridSlots == null) {
            return null;
        }
        Optional<CraftingRecipe> found = this.level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, this.buildGrid(), this.level);
        return found.orElse(null);
    }

    /**
     * The recipe that may run right now: the grid's recipe, filtered by the lock. With the lock on
     * and nothing pinned yet, the first recipe that appears gets pinned.
     */
    @Nullable
    private CraftingRecipe resolveRecipe() {
        CraftingRecipe recipe = this.findMatchingRecipe();
        if (recipe == null) {
            return null;
        }
        if (this.recipeLocked) {
            if (this.lockedRecipe == null) {
                this.lockedRecipe = recipe.getId();
                this.markForSave();
            } else if (!this.lockedRecipe.equals(recipe.getId())) {
                return null;
            }
        }
        return recipe;
    }

    private boolean canAcceptOutput(CraftingRecipe recipe) {
        if (this.level == null || this.outputSlot == null) {
            return false;
        }
        ItemStack result = recipe.assemble(this.buildGrid(), this.level.registryAccess());
        return !result.isEmpty()
                && this.outputSlot.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL).isEmpty();
    }

    /**
     * One craft: consume one item per ingredient, put the remainders back (bucket -> empty bucket),
     * then insert the result into the output slot. This is the vanilla crafting table's contract,
     * only applied to the machine's grid.
     */
    private void craft(CraftingRecipe recipe) {
        if (this.level == null || this.gridSlots == null || this.outputSlot == null) {
            return;
        }
        CraftingContainer grid = this.buildGrid();
        ItemStack result = recipe.assemble(grid, this.level.registryAccess());
        NonNullList<ItemStack> remaining = recipe.getRemainingItems(grid);
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) {
                continue;
            }
            for (CraftingSlot slot : this.gridSlots) {
                if (!slot.isEmpty() && ingredient.test(slot.getStack())) {
                    slot.extractItem(1, Action.EXECUTE, AutomationType.INTERNAL);
                    break;
                }
            }
        }
        for (int i = 0; i < Math.min(remaining.size(), this.gridSlots.size()); i++) {
            ItemStack rest = remaining.get(i);
            if (rest.isEmpty()) {
                continue;
            }
            ItemStack left = this.gridSlots.get(i).insertItem(rest, Action.EXECUTE, AutomationType.INTERNAL);
            if (!left.isEmpty()) {
                left = this.outputSlot.insertItem(left, Action.EXECUTE, AutomationType.INTERNAL);
            }
            if (!left.isEmpty()) {
                Containers.dropItemStack(this.level, this.worldPosition.getX() + 0.5D,
                        this.worldPosition.getY() + 1.0D, this.worldPosition.getZ() + 0.5D, left);
            }
        }
        if (!result.isEmpty()) {
            this.outputSlot.insertItem(result, Action.EXECUTE, AutomationType.INTERNAL);
        }
        this.markForSave();
    }

    /* -------------------------------------------------------------- syncing */

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> this.slotLimitIndex, value -> this.slotLimitIndex = value));
        container.track(SyncableBoolean.create(() -> this.recipeLocked, value -> this.recipeLocked = value));
        container.track(SyncableInt.create(() -> this.craftTicks, value -> this.craftTicks = value));
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("CraftingSlotLimit", this.slotLimitIndex);
        tag.putBoolean("CraftingRecipeLocked", this.recipeLocked);
        if (this.lockedRecipe != null) {
            tag.putString("CraftingLockedRecipe", this.lockedRecipe.toString());
        }
        tag.putInt("CraftingTicks", this.craftTicks);
    }

    @Override
    public void load(@NotNull CompoundTag tag) {
        super.load(tag);
        this.slotLimitIndex = Math.max(0, Math.min(SLOT_LIMITS.length - 1, tag.getInt("CraftingSlotLimit")));
        this.recipeLocked = tag.getBoolean("CraftingRecipeLocked");
        this.lockedRecipe = tag.contains("CraftingLockedRecipe", 8)
                ? ResourceLocation.tryParse(tag.getString("CraftingLockedRecipe")) : null;
        this.craftTicks = tag.getInt("CraftingTicks");
    }

    @Override
    public net.minecraft.network.chat.Component getName() {
        return this.getBlockState().getBlock().getName();
    }

    @Override
    public net.minecraft.network.chat.Component getDisplayName() {
        return this.getName();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.configComponent == null) {
            this.setupComponents();
        }
    }
}
