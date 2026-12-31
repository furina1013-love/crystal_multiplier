package cn.furina.crystalmultiplier.machine.processor;

import cn.furina.crystalmultiplier.compat.ae2.Ae2Compat;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.Upgrade;
import mekanism.api.functions.ConstantPredicates;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableDouble;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.ITileComponent;
import mekanism.common.tile.component.TileComponentConfig;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.tile.interfaces.IComparatorSupport;
import mekanism.common.tile.interfaces.IRedstoneControl;
import mekanism.common.tile.interfaces.ISideConfiguration;
import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import cn.furina.crystalmultiplier.compat.ae2.AeOutputCapable;
import cn.furina.crystalmultiplier.machine.common.CrystalTier;
import cn.furina.crystalmultiplier.recipe.ProcessingRecipe;

/**
 * The generic processing machine: a single batch in, a single batch out, FE powered.
 *
 * <p>Because this extends {@link TileEntityMekanism} the machine gets Mekanism's native GUI tabs
 * for upgrades, side configuration, energy and redstone control for free. Exactly one input slot
 * and one output slot are handled; the input ingredient is consumed, the recipe result is pushed
 * into the output slot (or straight into an adjacent ME network when the AE output switch is on).</p>
 *
 * <p>Progress model copied from the crystal multiplier: energy is paid per tick, the paid fraction
 * advances the progress and the batch finishes as soon as {@code progress} reaches
 * {@code ticksRequired}. No seed slot, no parallel lanes - one batch at a time.</p>
 *
 * <p>1.21.1 notes: energy is a plain {@code long} (Mekanism 10.7 dropped FloatingLong), all
 * serialisation takes a {@link HolderLookup.Provider}, the tile is built from a {@link Holder}
 * instead of an {@code IBlockProvider}, and comparator output goes through
 * {@code IComparatorSupport#getRedstoneLevel()} (the block carries {@code Attributes.COMPARATOR}).</p>
 */
public class ProcessingMachineBlockEntity extends TileEntityMekanism implements ISideConfiguration, AeOutputCapable {

    /** Fixed energy buffer of the machine: 20 kFE buffer, 20 kFE/t input rate. */
    public static final long ENERGY_CAPACITY = 20_000L;
    public static final long ENERGY_TRANSFER = 20_000L;

    /* --------------------------------------------------- production feedback */
    /** At most one chime per this many ticks, so 20 tps machines cannot spam the sound channel. */
    private static final int EJECT_SOUND_INTERVAL_TICKS = 40;
    /** Deliberately quiet: a hint, not a fanfare. */
    private static final float EJECT_SOUND_VOLUME = 0.25F;
    private static final float EJECT_SOUND_PITCH = 1.4F;

    /** Up to nine parallel columns, exactly like Mekanism's ultimate factory. */
    public static final int MAX_COLUMNS = 9;
    /** Slot rows copied from Mekanism's factories: input above, output below, arrow in between. */
    public static final int INPUT_SLOT_Y = 13;
    public static final int OUTPUT_SLOT_Y = 57;
    public static final int PROGRESS_Y = 33;
    /** Width of the arrow strip used as the JEI click area. */
    public static final int PROGRESS_CLICK_X = 27;
    public static final int PROGRESS_CLICK_WIDTH = 176;

    /** Never initialise slots here: super() calls getInitialInventory first. */
    @Nullable
    private java.util.List<ProcessingSlot> inputSlots;
    @Nullable
    private java.util.List<ProcessingSlot> outputSlots;

    /** Per column progress, in "work ticks"; each column runs its own operation like a factory. */
    private final double[] progress = new double[MAX_COLUMNS];
    private final int[] ticksRequired = new int[MAX_COLUMNS];
    private final int[] energyPerTick = new int[MAX_COLUMNS];

    /** Left edge of the first column, matching Mekanism's factory GUI for the same tier. */
    public static int baseX(CrystalTier tier) {
        return switch (tier) {
            case BASIC -> 55;
            case ADVANCED -> 35;
            case ELITE -> 29;
            case ULTIMATE -> 27;
        };
    }

    /** Distance between two columns, matching Mekanism's factory GUI for the same tier. */
    public static int baseXMult(CrystalTier tier) {
        return switch (tier) {
            case BASIC -> 38;
            case ADVANCED -> 26;
            case ELITE -> 19;
            case ULTIMATE -> 19;
        };
    }

    /** GUI width: Mekanism widens the ultimate factory by 34 px, and nine columns need it. */
    public static int guiWidth(CrystalTier tier) {
        return tier == CrystalTier.ULTIMATE ? 210 : 176;
    }

    /** X of the progress arrow of one column. */
    public static int progressX(CrystalTier tier, int column) {
        return 4 + baseX(tier) + column * baseXMult(tier);
    }

    private MachineEnergyContainer<ProcessingMachineBlockEntity> energyContainer;
    /** Charging slot, the same one every Mekanism machine has. */
    private EnergyInventorySlot energySlot;
    private TileComponentConfig configComponent;
    private TileComponentEjector ejectorComponent;

    /** Per-machine switch: hand every finished batch straight to an adjacent ME network. Default off. */
    private boolean aeOutput;
    /** Last AE2 side that accepted output; a runtime hint only, never serialised. */
    @Nullable
    private Direction aeSideHint;

    /** Whether finished batches go into an adjacent ME network instead of the output slot. */
    @Override
    public int aeStoredCount() {
        int total = 0;
        for (ProcessingSlot slot : this.getOutputSlots()) {
            total += slot.getStack().getCount();
        }
        return total;
    }

    @Override
    public int aeShrinkStored(int amount) {
        int left = amount;
        int moved = 0;
        for (ProcessingSlot slot : this.getOutputSlots()) {
            if (left <= 0) {
                break;
            }
            int taken = slot.extractItem(left, Action.EXECUTE, AutomationType.INTERNAL).getCount();
            moved += taken;
            left -= taken;
        }
        return moved;
    }

    @Override
    public boolean isAeOutputEnabled() {
        return this.aeOutput;
    }

    /** Toggled from the machine GUI; synced to the client through the container trackers. */
    public void setAeOutput(boolean enabled) {
        if (this.aeOutput != enabled) {
            this.aeOutput = enabled;
            this.setChanged();
        }
    }

    /** Side of the machine that last had a working ME network, or {@code null} when unknown. */
    @Override
    @Nullable
    public Direction getAeSideHint() {
        return this.aeSideHint;
    }

    /** Remembers (or clears) the side hint; see {@code Ae2Output}. */
    @Override
    public void setAeSideHint(@Nullable Direction side) {
        this.aeSideHint = side;
    }

    /** Game time of the last chime; {@code Long.MIN_VALUE / 2} so the very first batch always chimes. */
    private long lastEjectSoundTick = Long.MIN_VALUE / 2;

    /** Last comparator level handed back by {@link #getRedstoneLevel()}, only used to avoid pointless updates. */
    private int lastComparatorLevel = -1;

    /** Tier of this machine; drives speed, energy (block type) and slot size. */
    public CrystalTier getTier() {
        if (this.getBlockState().getBlock() instanceof ProcessingMachineBlock block) {
            return block.getTier();
        }
        return CrystalTier.BASIC;
    }

    public ProcessingMachineBlockEntity(Holder<Block> blockProvider, BlockPos pos, BlockState state) {
        super(blockProvider, pos, state);
        // Built right away (the slots and the energy container exist once super() returned) so the
        // side/ejector components are already registered when Mekanism reads the tile NBT - that is
        // what makes the side configuration survive a reload.
        this.setupComponents();
    }

    /**
     * Block entity type entry point. Mekanism 10.7 wants a {@code Holder<Block>}, which a modded
     * block always carries once it is registered, so no extra block lookup is needed here.
     */
    public ProcessingMachineBlockEntity(BlockPos pos, BlockState state) {
        this(state.getBlock().builtInRegistryHolder(), pos, state);
    }


    /* ------------------------------------------------------ input filter / split */

    /**
     * Input filter, exactly like a Mekanism factory: only items this machine has a recipe for, and
     * only while the product can still leave the machine. That is what makes the machine block
     * unusable items instead of swallowing them.
     */
    private boolean canInsertInput(ItemStack stack) {
        if (stack.isEmpty()) {
            // Clearing a slot must always be allowed, otherwise sorting and taking items out break.
            return true;
        }
        if (this.level == null) {
            return true;
        }
        ProcessingRecipe recipe = this.findRecipe(stack);
        if (recipe == null) {
            return false;
        }
        ItemStack result = recipe.getResultItem(this.level.registryAccess());
        int amount = Math.max(1, result.getCount());
        for (ProcessingSlot slot : this.getOutputSlots()) {
            if (slot.insertItem(result.copyWithCount(amount), Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
                return true;
            }
        }
        return Ae2Compat.insert(this, result, amount, true) >= amount;
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        CrystalTier tier = this.getTier();
        int columns = tier.getFactoryProcesses();
        int firstX = baseX(tier);
        int step = baseXMult(tier);
        this.inputSlots = new ArrayList<>(columns);
        this.outputSlots = new ArrayList<>(columns);
        // All inputs first, then all outputs: the container order must match getMachineSlots(),
        // which the GUI uses to map a menu slot back to its stored count.
        for (int i = 0; i < columns; i++) {
            this.inputSlots.add(ProcessingSlot.input(() -> tier.getOutputStackLimit(),
                    this::canInsertInput, null, listener, firstX + i * step, INPUT_SLOT_Y));
        }
        for (int i = 0; i < columns; i++) {
            this.outputSlots.add(ProcessingSlot.output(() -> tier.getOutputStackLimit(),
                    listener, firstX + i * step, OUTPUT_SLOT_Y));
        }
        // Charging slot, the same one every Mekanism machine has. It must exist before the side
        // configuration is built, because setupItemIOConfig registers it as the ENERGY entry.
        this.energySlot = EnergyInventorySlot.fillOrConvert(this.energyContainer,
                this::getLevel, listener, 7, 13);
        // The side configuration must know the real slot lists, so it is built only now: Mekanism's
        // slot helper asks for it while creating the slots, and an early call would register empty
        // lists, leaving the machine without an item handler (no hopper, no pipe, no AE insertion).
        this.setupComponents();
        InventorySlotHelper builder = InventorySlotHelper.forSideWithConfig(this);
        for (ProcessingSlot slot : this.inputSlots) {
            builder.addSlot(slot);
        }
        for (ProcessingSlot slot : this.outputSlots) {
            builder.addSlot(slot);
        }
        builder.addSlot(this.energySlot);
        return builder.build();
    }


    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener) {
        EnergyContainerHelper builder = EnergyContainerHelper.forSideWithConfig(this);
        this.energyContainer = builder.addContainer(MachineEnergyContainer.input(this, listener));
        return builder.build();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        this.setupComponents();
    }

    /**
     * Builds the Mekanism components.
     *
     * <p>Called both from {@code onLoad} and lazily from {@link #getConfig()}, and - crucially -
     * also from inside {@link #getInitialInventory}, because Mekanism's slot helper asks for the
     * side configuration while the slots are being created. Registering the slot info at that
     * moment would register an <em>empty</em> list (the fields are still null), so the machine would
     * never expose an item handler and hoppers, pipes and AE could not insert anything. The item
     * part therefore waits until the slot lists really exist.</p>
     */
    private void setupComponents() {
        if (this.configComponent == null) {
            this.configComponent = new TileComponentConfig(this, new LinkedHashSet<>(List.of(
                    TransmissionType.ITEM, TransmissionType.ENERGY)));
        }
        if (!this.itemConfigReady && this.inputSlots != null && !this.inputSlots.isEmpty()
                && this.energySlot != null) {
            // Exactly what a Mekanism factory does: one call builds the INPUT, OUTPUT and ENERGY
            // entries the side configuration window lists, and sets the default sides
            // (inputs everywhere but the back, products out of the back).
            this.configComponent.setupItemIOConfig(new ArrayList<>(this.getInputSlots()),
                    new ArrayList<>(this.getOutputSlots()), this.energySlot, false);
            this.itemConfigReady = true;
        }
        if (!this.energyConfigReady && this.energyContainer != null) {
            this.configComponent.setupInputConfig(TransmissionType.ENERGY, this.energyContainer);
            this.energyConfigReady = true;
        }
        if (!this.sidesInitialized && this.itemConfigReady && this.energyConfigReady) {
            this.applyDefaultSides();
            this.sidesInitialized = true;
        }
        if (this.ejectorComponent == null && this.itemConfigReady) {
            this.ejectorComponent = new TileComponentEjector(this).setOutputData(this.configComponent, TransmissionType.ITEM);
        }
    }


    /** Set once the default sides have been written into an empty side configuration. */
    private boolean sidesInitialized;

    /**
     * 1.21.1 moved the default side layout from {@code ConfigInfo#setDefaults} (removed) to the
     * block item's {@code SIDE_CONFIG} data component, which our plain block items do not carry.
     * Without this every side would stay {@code NONE}: no items and no energy could enter from any
     * side. Mirror the 1.20.1 defaults by hand: inputs on every side but the right, output on the
     * right, the item charging slot on the back, energy accepted from every side.
     */
    private void applyDefaultSides() {
        ConfigInfo itemConfig = this.configComponent.getConfig(TransmissionType.ITEM);
        if (itemConfig != null) {
            for (RelativeSide side : RelativeSide.values()) {
                DataType type = side == RelativeSide.RIGHT ? DataType.OUTPUT
                        : side == RelativeSide.BACK ? DataType.ENERGY : DataType.INPUT;
                itemConfig.setDataType(type, side);
            }
        }
        ConfigInfo energyConfig = this.configComponent.getConfig(TransmissionType.ENERGY);
        if (energyConfig != null) {
            for (RelativeSide side : RelativeSide.values()) {
                energyConfig.setDataType(DataType.INPUT, side);
            }
        }
    }

    /** Set once the item slot info has really been registered (see {@link #setupComponents()}). */
    private boolean itemConfigReady;
    /** Set once the energy config exists. */
    private boolean energyConfigReady;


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

    public MachineEnergyContainer<ProcessingMachineBlockEntity> getEnergyContainer() {
        return this.energyContainer;
    }

    /** First input slot; the AE2 output facade and the GUI use the full lists below. */
    @Override
    public ProcessingSlot getInputSlot() {
        return this.inputSlots == null || this.inputSlots.isEmpty() ? null : this.inputSlots.get(0);
    }

    @Override
    public ProcessingSlot getOutputSlot() {
        return this.outputSlots == null || this.outputSlots.isEmpty() ? null : this.outputSlots.get(0);
    }

    public List<ProcessingSlot> getInputSlots() {
        return this.inputSlots == null ? List.of() : this.inputSlots;
    }

    public List<ProcessingSlot> getOutputSlots() {
        return this.outputSlots == null ? List.of() : this.outputSlots;
    }

    /* --------------------------------------------------------------- processing */

    /** Progress of one column, 0-1; the GUI draws one arrow per column. */
    public double getScaledProgress(int column) {
        if (column < 0 || column >= MAX_COLUMNS || this.ticksRequired[column] <= 0) {
            return 0.0D;
        }
        return Math.min(1.0D, this.progress[column] / (double) this.ticksRequired[column]);
    }

    /** Progress of the busiest column, used for the comparator and the tab icon. */
    public double getScaledProgress() {
        double best = 0.0D;
        for (int i = 0; i < MAX_COLUMNS; i++) {
            best = Math.max(best, this.getScaledProgress(i));
        }
        return best;
    }

    /** Energy the whole machine pulls this tick: the sum of every running column. */
    public int getEnergyPerTick() {
        int total = 0;
        for (int value : this.energyPerTick) {
            total += value;
        }
        return total;
    }

    public int getEnergyPerTick(int column) {
        return column >= 0 && column < MAX_COLUMNS ? this.energyPerTick[column] : 0;
    }

    public int getTicksRequired(int column) {
        return column >= 0 && column < MAX_COLUMNS ? this.ticksRequired[column] : 0;
    }

    /**
     * Comparator output of the machine, 0-15: the larger of the current operation progress and
     * the input slot fill ratio, times 15. Hook chain identical to the crystal multiplier:
     * {@code Attributes.COMPARATOR} on the block type makes {@code BlockMekanism} read
     * {@code IComparatorSupport#getRedstoneLevel()}, which is overridden here.
     */
    @Override
    public int getRedstoneLevel() {
        if (!this.supportsComparator()) {
            return 0;
        }
        int capacity = Math.max(1, 64 * Math.max(1, this.getInputSlots().size()));
        int stored = 0;
        for (ProcessingSlot slot : this.getInputSlots()) {
            stored += slot.getStack().getCount();
        }
        int inputLevel = (int) Math.round(Math.max(0.0D, Math.min(1.0D, stored / (double) capacity)) * 15.0D);
        int progressLevel = (int) Math.round(Math.max(0.0D, Math.min(1.0D, this.getScaledProgress())) * 15.0D);
        return Math.max(0, Math.min(15, Math.max(progressLevel, inputLevel)));
    }

    @Override
    protected boolean onUpdateServer() {
        boolean needsSync = super.onUpdateServer();
        if (this.level == null || this.level.isClientSide) {
            return needsSync;
        }
        if (this.configComponent == null) {
            this.setupComponents();
        }
        // The redstone flag is normally refreshed from BlockTile#neighborChanged; doing it here too
        // means a machine that was loaded with a signal already applied still sees it on tick one.
        this.updatePower();
        this.refreshEnergyUpgrades();
        boolean canFunction = this.canFunction();
        boolean working = false;
        for (int column = 0; column < this.getColumnCount(); column++) {
            if (this.tickColumn(column, canFunction)) {
                working = true;
            }
        }
        if (this.getActive() != working) {
            this.setActive(working);
            this.setChanged();
            needsSync = true;
        }
        // Comparator: Mekanism only recomputes the signal when the tile asks for it, so the
        // progress ramp has to nudge it here (markDirtyComparator is a cheap boolean flag).
        int comparatorLevel = this.getRedstoneLevel();
        if (comparatorLevel != this.lastComparatorLevel) {
            this.lastComparatorLevel = comparatorLevel;
            this.markDirtyComparator();
        }
        // TileEntityMekanism only ticks the frequency and upgrade components, so the ejector has to
        // be ticked explicitly, exactly like TileEntityConfigurableMachine does for Mekanism machines.
        // AE2: hand finished products to an adjacent ME network first (产物回网); whatever the
        // network does not take stays in the output slots for the ejector below.
        Ae2Compat.drainOutput(this);
        if (this.ejectorComponent != null) {
            this.ejectorComponent.tickServer();
        }
        return needsSync;
    }


    /** Per column recipe memo: the last input stack and the recipe it resolved to. */
    private final ItemStack[] recipeMemoStack = new ItemStack[MAX_COLUMNS];
    private final ProcessingRecipe[] recipeMemoRecipe = new ProcessingRecipe[MAX_COLUMNS];
    /** The RecipeManager instance the memo was built against; a datapack reload replaces it. */
    private net.minecraft.world.item.crafting.RecipeManager recipeMemoManager;

    /**
     * Per column recipe lookup memo. Scanning every recipe for every column every tick is what
     * makes a wall of full machines eat server ticks: the recipe only depends on the input stack,
     * so the hit is remembered until the stack changes or the recipe manager is replaced.
     */
    @Nullable
    private ProcessingRecipe findRecipeMemoized(int column, ItemStack input) {
        net.minecraft.world.item.crafting.RecipeManager manager = this.level.getRecipeManager();
        if (manager != this.recipeMemoManager) {
            this.recipeMemoManager = manager;
            java.util.Arrays.fill(this.recipeMemoStack, null);
            java.util.Arrays.fill(this.recipeMemoRecipe, null);
        }
        ItemStack memoStack = this.recipeMemoStack[column];
        if (memoStack != null && ItemStack.isSameItemSameComponents(memoStack, input)) {
            return this.recipeMemoRecipe[column];
        }
        ProcessingRecipe recipe = this.findRecipe(input);
        this.recipeMemoStack[column] = input.isEmpty() ? ItemStack.EMPTY : input.copyWithCount(1);
        this.recipeMemoRecipe[column] = recipe;
        return recipe;
    }

    /** Installed speed cards, capped so the shift above cannot overflow. */
    private int speedUpgrades() {
        return this.supportsUpgrades() ? Math.min(8, this.getComponent().getUpgrades(Upgrade.SPEED)) : 0;
    }

    /** Last energy card count we applied, so the buffer is only recalculated when it changes. */
    private int lastEnergyUpgrades = -1;

    /** Energy cards raise the buffer and the input rate; Mekanism does the maths for us. */
    private void refreshEnergyUpgrades() {
        if (!this.supportsUpgrades() || this.energyContainer == null) {
            return;
        }
        int energy = this.getComponent().getUpgrades(Upgrade.ENERGY);
        if (energy != this.lastEnergyUpgrades) {
            this.lastEnergyUpgrades = energy;
            this.energyContainer.updateMaxEnergy();
            this.energyContainer.updateEnergyPerTick();
        }
    }

    /** How many parallel columns this machine has (3/5/7/9 by tier). */
    public int getColumnCount() {
        return Math.min(MAX_COLUMNS, this.getTier().getFactoryProcesses());
    }

    /**
     * Runs one column for a single tick: finds a recipe for its input slot, pays the energy and
     * advances its own progress. Every column is independent, so a factory works on up to nine
     * different items at the same time - exactly like a Mekanism factory.
     *
     * @return whether this column did work this tick
     */
    private boolean tickColumn(int column, boolean canFunction) {
        if (this.inputSlots == null || this.outputSlots == null
                || column >= this.inputSlots.size() || column >= this.outputSlots.size()) {
            return false;
        }
        ProcessingSlot input = this.inputSlots.get(column);
        ProcessingSlot output = this.outputSlots.get(column);
        ProcessingRecipe recipe = canFunction ? this.findRecipeMemoized(column, input.getStack()) : null;
        if (recipe == null) {
            this.progress[column] = 0.0D;
            this.ticksRequired[column] = 0;
            this.energyPerTick[column] = 0;
            return false;
        }
        ItemStack result = recipe.getResultItem(this.level.registryAccess());
        int amount = Math.max(1, result.getCount());
        if (!this.canAccept(output, result, amount)) {
            this.progress[column] = 0.0D;
            return false;
        }
        int speed = this.speedUpgrades();
        // Each speed card halves the work time and doubles the draw, like Mekanism's own machines:
        // the batch still costs the same total energy, it just finishes sooner. 纯算法在 ProcessingMath。
        this.ticksRequired[column] = ProcessingMath.ticksRequired(recipe.getTicks(),
                this.getTier().getSpeedMultiplier(), speed);
        this.energyPerTick[column] = ProcessingMath.energyPerTick(recipe.getEnergyPerTick(), speed);
        // 1.21.1: Mekanism energy is a long, so no FloatingLong conversion is needed.
        long charge = Math.min((long) this.energyPerTick[column], this.energyContainer.getEnergy());
        if (charge <= 0) {
            return false;
        }
        long paid = this.energyContainer.extract(charge, Action.EXECUTE, AutomationType.INTERNAL);
        if (paid <= 0) {
            return false;
        }
        this.progress[column] += (double) paid / (double) this.energyPerTick[column];
        if (this.progress[column] >= this.ticksRequired[column]) {
            this.progress[column] = 0.0D;
            // One operation eats exactly one ingredient and yields the recipe result.
            this.consumeInput(input);
            this.pushResult(output, result, amount);
        }
        return true;
    }

    /** First recipe matching {@code input}, or {@code null} when nothing can process it. */
    @Nullable
    public ProcessingRecipe findRecipe(ItemStack input) {
        if (this.level == null || input.isEmpty()) {
            return null;
        }
        // 1.21.1 hands out RecipeHolders instead of bare recipes.
        for (RecipeHolder<ProcessingRecipe> holder
                : this.level.getRecipeManager().getAllRecipesFor(ProcessingRecipe.TYPE)) {
            ProcessingRecipe recipe = holder.value();
            if (recipe.matchesInput(input)) {
                return recipe;
            }
        }
        return null;
    }

    /** Recipe of the first non-empty input slot; used by the debug dump and the GUI. */
    @Nullable
    public ProcessingRecipe findRecipe() {
        for (ProcessingSlot slot : this.getInputSlots()) {
            ProcessingRecipe recipe = this.findRecipe(slot.getStack());
            if (recipe != null) {
                return recipe;
            }
        }
        return null;
    }

    private boolean canAccept(ProcessingSlot output, ItemStack result, int amount) {
        if (result.isEmpty() || amount <= 0) {
            return false;
        }
        // With the AE output switch on, a connected network counts as free space, so the machine
        // keeps running even while every output slot is full.
        int remaining = amount - Ae2Compat.insert(this, result, amount, true);
        if (remaining <= 0) {
            return true;
        }
        ItemStack rest = output.insertItem(result.copyWithCount(remaining), Action.SIMULATE, AutomationType.INTERNAL);
        return rest.isEmpty();
    }

    /** Removes exactly one ingredient worth of items from the input slot (batch completion). */
    /** Consumes exactly one ingredient from the slot the operation was started from. */
    private void consumeInput(ProcessingSlot slot) {
        if (slot == null || slot.isEmpty()) {
            return;
        }
        slot.extractItem(1, Action.EXECUTE, AutomationType.INTERNAL);
    }

    /**
     * Moves one finished batch into the output slot.
     */
    private void pushResult(ProcessingSlot output, ItemStack result, int amount) {
        // Products never touch the output slot when AE output is on and a network is reachable.
        int remaining = amount - Ae2Compat.insert(this, result, amount, false);
        if (remaining > 0) {
            output.insertItem(result.copyWithCount(remaining), Action.EXECUTE, AutomationType.INTERNAL);
        }
        this.setChanged();
        if (remaining < amount) {
            // 产物真的离开机器才响一声：AE 直连和落进产物槽都算。
            this.playEjectChime();
        }
    }

    /**
     * Feedback for a finished batch: one quiet chime in front of the machine, at most once every
     * {@link #EJECT_SOUND_INTERVAL_TICKS} ticks.
     */
    private void playEjectChime() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        Direction facing = this.getDirection();
        if (facing == null) {
            facing = Direction.NORTH;
        }
        // 正面（产物弹出的那一面）靠外的位置。
        BlockPos front = this.worldPosition.relative(facing);
        long now = this.level.getGameTime();
        if (now - this.lastEjectSoundTick >= EJECT_SOUND_INTERVAL_TICKS) {
            this.lastEjectSoundTick = now;
            this.level.playSound(null, front, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS,
                    EJECT_SOUND_VOLUME, EJECT_SOUND_PITCH);
        }
    }

    /* ---------------------------------------------------------------- syncing */

    @Override
    public Component getName() {
        return this.getBlockState().getBlock().getName();
    }

    @Override
    public Component getDisplayName() {
        // TileEntityMekanism defaults nameable tiles to container.<registry name>; use the block name
        // so the GUI title matches the item name.
        return this.getName();
    }

    @Override
    public @NotNull IUpgradeData getUpgradeData(@NotNull HolderLookup.Provider provider) {
        if (this.configComponent == null) {
            this.setupComponents();
        }
        CompoundTag tag = new CompoundTag();
        tag.put("Energy", this.energyContainer.serializeNBT(provider));
        ListTag slots = new ListTag();
        for (ProcessingSlot slot : this.getMachineSlots()) {
            slots.add(slot.serializeNBT(provider));
        }
        tag.put("Slots", slots);
        CompoundTag components = new CompoundTag();
        for (ITileComponent component : this.getComponents()) {
            component.write(components, provider);
        }
        tag.put("Components", components);
        tag.put("ProcessingColumns", this.writeColumns());
        tag.putBoolean("ProcessingAeOutput", this.aeOutput);
        tag.putInt("ControlType", this.getControlType().ordinal());
        tag.putBoolean("Active", this.getActive());
        return new ProcessingUpgradeData(tag);
    }

    @Override
    public void parseUpgradeData(@NotNull HolderLookup.Provider provider, @NotNull IUpgradeData data) {
        if (!(data instanceof ProcessingUpgradeData upgrade)) {
            super.parseUpgradeData(provider, data);
            return;
        }
        CompoundTag tag = upgrade.getTag();
        this.readColumns(tag);
        this.aeOutput = tag.getBoolean("ProcessingAeOutput");
        if (tag.contains("ControlType", Tag.TAG_INT)) {
            this.setControlType(IRedstoneControl.RedstoneControl.BY_ID.apply(tag.getInt("ControlType")));
        }
        if (tag.contains("Energy", Tag.TAG_COMPOUND)) {
            this.energyContainer.deserializeNBT(provider, tag.getCompound("Energy"));
        }
        ListTag slots = tag.getList("Slots", Tag.TAG_COMPOUND);
        List<ProcessingSlot> machine = this.getMachineSlots();
        for (int i = 0; i < Math.min(slots.size(), machine.size()); i++) {
            machine.get(i).deserializeNBT(provider, slots.getCompound(i));
        }
        if (this.configComponent == null) {
            this.setupComponents();
        }
        CompoundTag components = tag.getCompound("Components");
        for (ITileComponent component : this.getComponents()) {
            component.read(components, provider);
        }
        this.setActive(tag.getBoolean("Active"));
    }

    /** The two machine slots in fixed order: input first, output second (save/upgrade order). */
    public List<ProcessingSlot> getMachineSlots() {
        List<ProcessingSlot> all = new ArrayList<>(this.getInputSlots().size() + this.getOutputSlots().size());
        all.addAll(this.getInputSlots());
        all.addAll(this.getOutputSlots());
        return all;
    }

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        for (int i = 0; i < MAX_COLUMNS; i++) {
            int column = i;
            container.track(SyncableDouble.create(() -> this.progress[column], value -> this.progress[column] = value));
            container.track(SyncableInt.create(() -> this.ticksRequired[column], value -> this.ticksRequired[column] = value));
            container.track(SyncableInt.create(() -> this.energyPerTick[column], value -> this.energyPerTick[column] = value));
        }
        container.track(SyncableBoolean.create(() -> this.aeOutput, value -> this.aeOutput = value));
    }

    /* ----------------------------------------------------------------- saving */

    @Override
    public void saveAdditional(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.put("ProcessingColumns", this.writeColumns());
        tag.putBoolean("ProcessingAeOutput", this.aeOutput);
    }

    /** Serialises the per column progress/energy state. */
    private ListTag writeColumns() {
        ListTag columns = new ListTag();
        for (int i = 0; i < MAX_COLUMNS; i++) {
            CompoundTag column = new CompoundTag();
            column.putDouble("Progress", this.progress[i]);
            column.putInt("Ticks", this.ticksRequired[i]);
            column.putInt("Energy", this.energyPerTick[i]);
            columns.add(column);
        }
        return columns;
    }

    /** Reads the per column state, falling back to the pre 2.0.3 single progress keys. */
    private void readColumns(CompoundTag tag) {
        if (tag.contains("ProcessingColumns", Tag.TAG_LIST)) {
            ListTag columns = tag.getList("ProcessingColumns", Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(columns.size(), MAX_COLUMNS); i++) {
                CompoundTag column = columns.getCompound(i);
                this.progress[i] = column.getDouble("Progress");
                this.ticksRequired[i] = column.getInt("Ticks");
                this.energyPerTick[i] = column.getInt("Energy");
            }
            return;
        }
        if (tag.contains("ProcessingProgress", Tag.TAG_DOUBLE)) {
            this.progress[0] = tag.getDouble("ProcessingProgress");
            this.ticksRequired[0] = tag.getInt("ProcessingTicksRequired");
            this.energyPerTick[0] = tag.getInt("ProcessingEnergyPerTick");
        }
    }

    @Override
    public void loadAdditional(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.readColumns(tag);
        this.aeOutput = tag.getBoolean("ProcessingAeOutput");
    }
}
