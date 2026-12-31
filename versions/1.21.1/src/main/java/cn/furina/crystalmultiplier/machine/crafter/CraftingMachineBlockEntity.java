package cn.furina.crystalmultiplier.machine.crafter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The crafting machine: a vanilla crafting table turned into a machine.
 *
 * <p>It only runs vanilla crafting recipes (anything registered as {@code minecraft:crafting}, so
 * mod recipes work too), needs no energy, and does one craft every {@link #CRAFT_TICKS} ticks while
 * the 3x3 grid forms a recipe and the output slot can take the result. The player decides three
 * things from the GUI: whether the recipe is locked (only the recipe the grid formed when the lock
 * was switched on is crafted), how many items one grid slot may hold (1 / 4 / 16 / 64, 64 by
 * default when placed) and whether ingredients are pulled in from adjacent containers.</p>
 *
 * <p>Performance: the recipe lookup and the assembled result are memoised per grid version, so a
 * machine holding items does no recipe scanning at all until one of its grid slots changes.</p>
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
    /** Ticks between two auto-input passes. */
    public static final int AUTO_INPUT_INTERVAL = 10;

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
    /** Grid snapshot taken when the lock was switched on: the item that belongs in each slot. */
    private final ItemStack[] lockedTemplate = new ItemStack[GRID_SIZE];
    private int craftTicks;
    /** Per-machine switch: pull ingredients from adjacent containers into the grid. On by default. */
    private boolean autoInput = true;
    private int autoInputCooldown;

    /** Bumped by the grid slots' listener whenever any grid cell changes. */
    private int gridVersion;
    /** {@link #gridVersion} the cached recipe was resolved for; -1 forces a lookup. */
    private int recipeVersion = -1;
    @Nullable
    private RecipeHolder<CraftingRecipe> cachedRecipe;
    private ItemStack cachedResult = ItemStack.EMPTY;

    public CraftingMachineBlockEntity(Holder<Block> blockProvider, BlockPos pos, BlockState state) {
        super(blockProvider, pos, state);
        for (int i = 0; i < GRID_SIZE; i++) {
            this.lockedTemplate[i] = ItemStack.EMPTY;
        }
        this.setupComponents();
    }

    public CraftingMachineBlockEntity(BlockPos pos, BlockState state) {
        this(state.getBlock().builtInRegistryHolder(), pos, state);
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        IContentsListener gridListener = () -> {
            this.gridVersion++;
            listener.onContentsChanged();
        };
        this.gridSlots = new ArrayList<>(GRID_SIZE);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.gridSlots.add(CraftingSlot.input(this::currentSlotLimit, gridListener,
                        GRID_X + col * SLOT_PITCH, GRID_Y + row * SLOT_PITCH));
            }
        }
        this.outputSlot = CraftingSlot.output(this::currentSlotLimit, listener, OUTPUT_X, OUTPUT_Y);
        this.setupComponents();
        InventorySlotHelper builder = InventorySlotHelper.forSideWithConfig(this);
        for (CraftingSlot slot : this.gridSlots) {
            builder.addSlot(slot);
        }
        builder.addSlot(this.outputSlot);
        return builder.build();
    }

    private void setupComponents() {
        if (this.configComponent == null) {
            this.configComponent = new TileComponentConfig(this, new LinkedHashSet<>(List.of(TransmissionType.ITEM)));
        }
        if (!this.itemConfigReady && this.gridSlots != null && !this.gridSlots.isEmpty() && this.outputSlot != null) {
            ConfigInfo itemConfig = this.configComponent.getConfig(TransmissionType.ITEM);
            if (itemConfig != null) {
                List<IInventorySlot> inputs = new ArrayList<>(this.gridSlots);
                List<IInventorySlot> io = new ArrayList<>(inputs);
                io.add(this.outputSlot);
                itemConfig.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, inputs));
                itemConfig.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, this.outputSlot));
                itemConfig.addSlotInfo(DataType.INPUT_OUTPUT, new InventorySlotInfo(true, true, io));
                // 1.21.1 has no ConfigInfo#setDefaults (Mekanism takes defaults from the block item's
                // SIDE_CONFIG component, which our plain items do not carry), so set them by hand:
                // inputs on every side except the right one, the output on the right.
                for (mekanism.api.RelativeSide side : mekanism.api.RelativeSide.values()) {
                    itemConfig.setDataType(side == mekanism.api.RelativeSide.RIGHT ? DataType.OUTPUT : DataType.INPUT, side);
                }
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

    public int getSlotLimit() {
        return SLOT_LIMITS[Math.max(0, Math.min(SLOT_LIMITS.length - 1, this.slotLimitIndex))];
    }

    public int getSlotLimitIndex() {
        return this.slotLimitIndex;
    }

    private int currentSlotLimit() {
        return this.getSlotLimit();
    }

    /** Cycles 1 -> 4 -> 16 -> 64 -> 1; items above a shrinking limit are dropped, never deleted. */
    public void cycleSlotLimit() {
        this.slotLimitIndex = (this.slotLimitIndex + 1) % SLOT_LIMITS.length;
        int limit = this.getSlotLimit();
        if (this.level != null && !this.level.isClientSide && this.gridSlots != null) {
            for (CraftingSlot slot : this.gridSlots) {
                ItemStack stack = slot.getStack();
                if (stack.getCount() > limit) {
                    this.dropInFront(slot.extractItem(stack.getCount() - limit, Action.EXECUTE, AutomationType.INTERNAL));
                }
            }
        }
        this.setChanged();
    }

    public boolean isRecipeLocked() {
        return this.recipeLocked;
    }

    public void setRecipeLocked(boolean locked) {
        this.recipeLocked = locked;
        if (locked) {
            this.captureTemplate();
            RecipeHolder<CraftingRecipe> recipe = this.findMatchingRecipe();
            this.lockedRecipe = recipe == null ? null : recipe.id();
        } else {
            this.lockedRecipe = null;
            for (int i = 0; i < GRID_SIZE; i++) {
                this.lockedTemplate[i] = ItemStack.EMPTY;
            }
        }
        this.recipeVersion = -1;
        this.setChanged();
    }

    @Nullable
    public ResourceLocation getLockedRecipeId() {
        return this.lockedRecipe;
    }

    public boolean isAutoInput() {
        return this.autoInput;
    }

    public void setAutoInput(boolean enabled) {
        if (this.autoInput != enabled) {
            this.autoInput = enabled;
            this.autoInputCooldown = 0;
            this.setChanged();
        }
    }

    public double getCraftProgress() {
        return Math.max(0.0D, Math.min(1.0D, this.craftTicks / (double) CRAFT_TICKS));
    }

    /* ------------------------------------------------------------ processing */

    @Override
    protected boolean onUpdateServer() {
        boolean needsSync = super.onUpdateServer();
        if (this.level == null || this.level.isClientSide) {
            return needsSync;
        }
        if (this.configComponent == null) {
            this.setupComponents();
        }
        this.updatePower();
        if (this.autoInput && --this.autoInputCooldown <= 0) {
            this.autoInputCooldown = AUTO_INPUT_INTERVAL;
            this.autoImport();
        }
        boolean working = this.tickCrafting(this.canFunction());
        if (this.getActive() != working) {
            this.setActive(working);
            this.setChanged();
        }
        if (this.ejectorComponent != null) {
            this.ejectorComponent.tickServer();
        }
        return needsSync;
    }

    private boolean tickCrafting(boolean canFunction) {
        if (!canFunction || this.level == null || this.gridSlots == null || this.outputSlot == null) {
            this.craftTicks = 0;
            return false;
        }
        this.refreshRecipeCache();
        if (this.cachedRecipe == null || this.cachedResult.isEmpty() || !this.canAcceptOutput()) {
            this.craftTicks = 0;
            return false;
        }
        this.craftTicks++;
        if (this.craftTicks < CRAFT_TICKS) {
            return true;
        }
        this.craftTicks = 0;
        this.craft();
        return true;
    }

    /** Recipe lookup memoised by grid version; only a changed grid triggers another lookup. */
    private void refreshRecipeCache() {
        if (this.recipeVersion == this.gridVersion) {
            return;
        }
        this.recipeVersion = this.gridVersion;
        this.cachedRecipe = null;
        this.cachedResult = ItemStack.EMPTY;
        if (this.level == null || this.gridSlots == null) {
            return;
        }
        CraftingInput grid = this.buildGrid();
        Optional<RecipeHolder<CraftingRecipe>> found = this.level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, grid, this.level);
        if (found.isEmpty()) {
            return;
        }
        RecipeHolder<CraftingRecipe> recipe = found.get();
        if (this.recipeLocked) {
            if (this.lockedRecipe == null) {
                this.lockedRecipe = recipe.id();
                if (!this.hasTemplate()) {
                    this.captureTemplate();
                }
                this.setChanged();
            } else if (!this.lockedRecipe.equals(recipe.id())) {
                return;
            }
        }
        ItemStack result = recipe.value().assemble(grid, this.level.registryAccess());
        if (result.isEmpty()) {
            return;
        }
        this.cachedRecipe = recipe;
        this.cachedResult = result;
    }

    /** A fresh 3x3 crafting input over the grid slots; vanilla does the actual recipe matching. */
    private CraftingInput buildGrid() {
        List<ItemStack> items = new ArrayList<>(GRID_SIZE);
        for (int i = 0; i < GRID_SIZE; i++) {
            items.add(this.gridSlots != null && i < this.gridSlots.size()
                    ? this.gridSlots.get(i).getStack().copy() : ItemStack.EMPTY);
        }
        return CraftingInput.of(3, 3, items);
    }

    @Nullable
    private RecipeHolder<CraftingRecipe> findMatchingRecipe() {
        if (this.level == null || this.gridSlots == null) {
            return null;
        }
        return this.level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, this.buildGrid(), this.level).orElse(null);
    }

    private boolean canAcceptOutput() {
        return this.outputSlot != null && !this.cachedResult.isEmpty()
                && this.outputSlot.insertItem(this.cachedResult, Action.SIMULATE, AutomationType.INTERNAL).isEmpty();
    }

    /**
     * One craft: take one item from every non-empty cell (the vanilla crafting table contract),
     * put the remainders back, then place the result in the output slot.
     */
    private void craft() {
        if (this.level == null || this.gridSlots == null || this.outputSlot == null || this.cachedRecipe == null) {
            return;
        }
        CraftingInput grid = this.buildGrid();
        NonNullList<ItemStack> remaining = this.cachedRecipe.value().getRemainingItems(grid);
        for (CraftingSlot slot : this.gridSlots) {
            if (!slot.isEmpty()) {
                slot.extractItem(1, Action.EXECUTE, AutomationType.INTERNAL);
            }
        }
        this.dropInFront(this.outputSlot.insertItem(this.cachedResult.copy(), Action.EXECUTE, AutomationType.INTERNAL));
        for (int i = 0; i < Math.min(remaining.size(), this.gridSlots.size()); i++) {
            ItemStack rest = remaining.get(i);
            if (rest.isEmpty()) {
                continue;
            }
            ItemStack left = this.gridSlots.get(i).insertItem(rest, Action.EXECUTE, AutomationType.INTERNAL);
            if (!left.isEmpty()) {
                left = this.outputSlot.insertItem(left, Action.EXECUTE, AutomationType.INTERNAL);
            }
            this.dropInFront(left);
        }
        this.setChanged();
    }

    private void dropInFront(ItemStack stack) {
        if (!stack.isEmpty() && this.level != null) {
            Containers.dropItemStack(this.level, this.worldPosition.getX() + 0.5D,
                    this.worldPosition.getY() + 1.0D, this.worldPosition.getZ() + 0.5D, stack);
        }
    }

    /* ------------------------------------------------------------ auto input */

    private void captureTemplate() {
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = this.gridSlots != null && i < this.gridSlots.size()
                    ? this.gridSlots.get(i).getStack() : ItemStack.EMPTY;
            this.lockedTemplate[i] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        }
    }

    private boolean hasTemplate() {
        for (ItemStack stack : this.lockedTemplate) {
            if (!stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Pulls recipe ingredients from adjacent containers into the grid: with the recipe locked the
     * template decides which item goes in which slot, otherwise each non-empty slot is topped up
     * with its own item. Never sucks random items into the grid.
     */
    private void autoImport() {
        if (this.level == null || this.level.isClientSide || this.gridSlots == null || this.gridSlots.isEmpty()) {
            return;
        }
        boolean useTemplate = this.recipeLocked && this.hasTemplate();
        for (int i = 0; i < Math.min(GRID_SIZE, this.gridSlots.size()); i++) {
            CraftingSlot slot = this.gridSlots.get(i);
            ItemStack want = useTemplate ? this.lockedTemplate[i] : (slot.isEmpty() ? ItemStack.EMPTY : slot.getStack().copyWithCount(1));
            if (want.isEmpty()) {
                continue;
            }
            if (!slot.isEmpty() && !ItemStack.isSameItemSameComponents(slot.getStack(), want)) {
                continue;
            }
            this.pullInto(slot, want);
        }
    }

    private void pullInto(CraftingSlot target, ItemStack want) {
        int room = this.getSlotLimit() - target.getCount();
        if (room <= 0 || this.level == null) {
            return;
        }
        for (Direction side : Direction.values()) {
            if (room <= 0) {
                return;
            }
            BlockPos neighbour = this.worldPosition.relative(side);
            IItemHandler handler = this.level.getCapability(Capabilities.ItemHandler.BLOCK, neighbour, side.getOpposite());
            if (handler == null) {
                continue;
            }
            for (int j = 0; j < handler.getSlots() && room > 0; j++) {
                ItemStack present = handler.getStackInSlot(j);
                if (present.isEmpty() || !ItemStack.isSameItemSameComponents(present, want)) {
                    continue;
                }
                ItemStack offered = handler.extractItem(j, Math.min(room, present.getCount()), true);
                if (offered.isEmpty()) {
                    continue;
                }
                ItemStack leftover = target.insertItem(offered.copy(), Action.EXECUTE, AutomationType.INTERNAL);
                int moved = offered.getCount() - leftover.getCount();
                if (moved > 0) {
                    handler.extractItem(j, moved, false);
                    room -= moved;
                }
            }
        }
    }

    /* -------------------------------------------------------------- syncing */

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(() -> this.slotLimitIndex, value -> this.slotLimitIndex = value));
        container.track(SyncableBoolean.create(() -> this.recipeLocked, value -> this.recipeLocked = value));
        container.track(SyncableInt.create(() -> this.craftTicks, value -> this.craftTicks = value));
        container.track(SyncableBoolean.create(() -> this.autoInput, value -> this.autoInput = value));
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putInt("CraftingSlotLimit", this.slotLimitIndex);
        tag.putBoolean("CraftingRecipeLocked", this.recipeLocked);
        tag.putBoolean("CraftingAutoInput", this.autoInput);
        if (this.lockedRecipe != null) {
            tag.putString("CraftingLockedRecipe", this.lockedRecipe.toString());
        }
        for (int i = 0; i < GRID_SIZE; i++) {
            ItemStack stack = this.lockedTemplate[i];
            if (!stack.isEmpty()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (id != null) {
                    tag.putString("CraftingTemplate" + i, id.toString());
                }
            }
        }
        tag.putInt("CraftingTicks", this.craftTicks);
    }

    @Override
    public void loadAdditional(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.slotLimitIndex = Math.max(0, Math.min(SLOT_LIMITS.length - 1, tag.getInt("CraftingSlotLimit")));
        this.recipeLocked = tag.getBoolean("CraftingRecipeLocked");
        this.autoInput = !tag.contains("CraftingAutoInput") || tag.getBoolean("CraftingAutoInput");
        this.lockedRecipe = tag.contains("CraftingLockedRecipe", 8)
                ? ResourceLocation.tryParse(tag.getString("CraftingLockedRecipe")) : null;
        for (int i = 0; i < GRID_SIZE; i++) {
            String key = "CraftingTemplate" + i;
            ItemStack stack = ItemStack.EMPTY;
            if (tag.contains(key, 8)) {
                ResourceLocation id = ResourceLocation.tryParse(tag.getString(key));
                if (id != null) {
                    net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.get(id);
                    if (item != null) {
                        stack = new ItemStack(item);
                    }
                }
            }
            this.lockedTemplate[i] = stack;
        }
        this.craftTicks = tag.getInt("CraftingTicks");
        this.recipeVersion = -1;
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
