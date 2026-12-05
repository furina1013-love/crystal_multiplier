package cn.furina.crystalmultiplier.content;

import cn.furina.crystalmultiplier.compat.ae2.Ae2Compat;
import java.util.LinkedHashSet;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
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

    /** GUI positions of the two slots (Mekanism default GUI, 176x166). */
    private static final int INPUT_SLOT_X = 26;
    private static final int INPUT_SLOT_Y = 40;
    private static final int OUTPUT_SLOT_X = 134;
    private static final int OUTPUT_SLOT_Y = 40;

    /** Never initialise slots here: super() calls getInitialInventory first. */
    private ProcessingSlot inputSlot;
    private ProcessingSlot outputSlot;

    private MachineEnergyContainer<ProcessingMachineBlockEntity> energyContainer;
    private TileComponentConfig configComponent;
    private TileComponentEjector ejectorComponent;

    /** Progress in the current operation, measured in "work ticks" (may be fractional when energy is short). */
    private double progress;
    private int ticksRequired;
    private int energyPerTick;
    /** Per-machine switch: hand every finished batch straight to an adjacent ME network. Default off. */
    private boolean aeOutput;
    /** Last AE2 side that accepted output; a runtime hint only, never serialised. */
    @Nullable
    private Direction aeSideHint;

    /** Whether finished batches go into an adjacent ME network instead of the output slot. */
    @Override
    public int aeStoredCount() {
        return this.getOutputSlot().getStoredCount();
    }

    @Override
    public int aeShrinkStored(int amount) {
        return this.getOutputSlot().shrinkStored(amount);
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

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        InventorySlotHelper builder = InventorySlotHelper.forSideWithConfig(this);
        this.inputSlot = ProcessingSlot.input(() -> this.getTier().getOutputStackLimit(), listener, INPUT_SLOT_X, INPUT_SLOT_Y);
        this.outputSlot = ProcessingSlot.output(() -> this.getTier().getOutputStackLimit(), listener, OUTPUT_SLOT_X, OUTPUT_SLOT_Y);
        builder.addSlot(this.inputSlot);
        builder.addSlot(this.outputSlot);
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
     * Components need the slots and the energy container, which only exist after super() has run.
     * They are created lazily on first access, registered on the tile so Mekanism saves their
     * side/ejector configuration together with the tile.
     */
    private void setupComponents() {
        if (this.configComponent != null) {
            return;
        }
        this.configComponent = new TileComponentConfig(this, new LinkedHashSet<>(List.of(
                TransmissionType.ITEM, TransmissionType.ENERGY)));
        ConfigInfo itemConfig = this.configComponent.getConfig(TransmissionType.ITEM);
        if (itemConfig != null) {
            // The machine only ever outputs items; the input slot must not appear as an item
            // output in the side configuration. Energy is handled by its own config below.
            List<IInventorySlot> outputs = List.of(this.outputSlot);
            itemConfig.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, outputs));
            // Expose item output on every side except the back, which stays the energy input
            // (1.21.1 ConfigInfo defaults every side to DataType.NONE, so only OUTPUT is needed).
            for (RelativeSide side : RelativeSide.values()) {
                if (side != RelativeSide.BACK) {
                    itemConfig.setDataType(DataType.OUTPUT, side);
                }
            }
            itemConfig.setEjecting(true);
        }
        ConfigInfo energyConfig = this.configComponent.setupInputConfig(TransmissionType.ENERGY, this.energyContainer);
        if (energyConfig != null) {
            // A freshly placed machine accepts energy on every face; players narrow it down
            // through the side configuration if they want to.
            for (RelativeSide side : RelativeSide.values()) {
                energyConfig.setDataType(DataType.INPUT, side);
            }
        }
        this.ejectorComponent = new TileComponentEjector(this).setOutputData(this.configComponent, TransmissionType.ITEM);
        // Registering them makes Mekanism persist the side/ejector configuration together with the
        // tile; neither component is ticked by TileEntityMekanism itself (see onUpdateServer).
        this.addComponent(this.configComponent);
        this.addComponent(this.ejectorComponent);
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

    public MachineEnergyContainer<ProcessingMachineBlockEntity> getEnergyContainer() {
        return this.energyContainer;
    }

    @Override
    public ProcessingSlot getInputSlot() {
        return this.inputSlot;
    }

    @Override
    public ProcessingSlot getOutputSlot() {
        return this.outputSlot;
    }

    /* --------------------------------------------------------------- processing */

    public double getScaledProgress() {
        return this.ticksRequired <= 0 ? 0.0D : Math.min(1.0D, this.progress / (double) this.ticksRequired);
    }

    public int getEnergyPerTick() {
        return this.energyPerTick;
    }

    public int getTicksRequired() {
        return this.ticksRequired;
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
        double progressFraction = this.ticksRequired > 0 ? this.progress / (double) this.ticksRequired : 0.0D;
        int progressLevel = (int) Math.round(Math.max(0.0D, Math.min(1.0D, progressFraction)) * 15.0D);
        int capacity = Math.max(1, ProcessingSlot.CAPACITY);
        int stored = this.inputSlot == null ? 0 : this.inputSlot.getStoredCount();
        int inputLevel = (int) Math.round(Math.max(0.0D, Math.min(1.0D, stored / (double) capacity)) * 15.0D);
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

        ProcessingRecipe recipe = this.findRecipe();
        boolean working = false;
        if (recipe != null && this.canFunction()) {
            ItemStack result = recipe.getResultItem(this.level.registryAccess());
            int amount = Math.max(1, result.getCount());
            if (this.canAccept(result, amount)) {
                this.ticksRequired = Math.max(1, (int) Math.round(recipe.getTicks() / this.getTier().getSpeedMultiplier()));
                this.energyPerTick = recipe.getEnergyPerTick();

                // 1.21.1: Mekanism energy is a long, so no FloatingLong conversion is needed.
                long charge = Math.min((long) this.energyPerTick, this.energyContainer.getEnergy());
                if (charge > 0) {
                    long paid = this.energyContainer.extract(charge, Action.EXECUTE, AutomationType.INTERNAL);
                    if (paid > 0) {
                        this.progress += (double) paid / (double) this.energyPerTick;
                        working = true;
                        if (this.progress >= this.ticksRequired) {
                            this.progress = 0.0D;
                            this.consumeInput();
                            this.pushResult(result, amount);
                        }
                    }
                }
            } else {
                this.progress = 0.0D;
            }
        } else {
            this.progress = 0.0D;
            this.ticksRequired = 0;
            this.energyPerTick = 0;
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
        // network does not take stays in the output slot for the ejector below.
        Ae2Compat.drainOutput(this);
        if (this.ejectorComponent != null) {
            this.ejectorComponent.tickServer();
        }
        return needsSync;
    }

    @Nullable
    public ProcessingRecipe findRecipe() {
        if (this.level == null || this.inputSlot == null) {
            return null;
        }
        ItemStack input = this.inputSlot.getStack();
        if (input.isEmpty()) {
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

    private boolean canAccept(ItemStack result, int amount) {
        if (result.isEmpty() || amount <= 0) {
            return false;
        }
        // With the AE output switch on, a connected network counts as free space, so the machine
        // keeps running even while the output slot is full.
        int remaining = amount - Ae2Compat.insert(this, result, amount, true);
        if (remaining <= 0) {
            return true;
        }
        return this.outputSlot.insertInternal(result.copyWithCount(remaining), Action.SIMULATE).getCount() <= 0;
    }

    /** Removes exactly one ingredient worth of items from the input slot (batch completion). */
    private void consumeInput() {
        int perStack = Math.max(1, this.inputSlot.getStack().getMaxStackSize());
        this.inputSlot.extractItem(Math.min(perStack, this.inputSlot.getStoredCount()), Action.EXECUTE, AutomationType.INTERNAL);
    }

    /**
     * Moves one finished batch into the output slot.
     */
    private void pushResult(ItemStack result, int amount) {
        // Products never touch the output slot when AE output is on and a network is reachable.
        int remaining = amount - Ae2Compat.insert(this, result, amount, false);
        if (remaining > 0) {
            this.outputSlot.insertInternal(result.copyWithCount(remaining), Action.EXECUTE);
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
        slots.add(this.inputSlot.serializeNBT(provider));
        slots.add(this.outputSlot.serializeNBT(provider));
        tag.put("Slots", slots);
        CompoundTag components = new CompoundTag();
        for (ITileComponent component : this.getComponents()) {
            component.write(components, provider);
        }
        tag.put("Components", components);
        tag.putDouble("ProcessingProgress", this.progress);
        tag.putInt("ProcessingTicksRequired", this.ticksRequired);
        tag.putInt("ProcessingEnergyPerTick", this.energyPerTick);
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
        this.progress = tag.getDouble("ProcessingProgress");
        this.ticksRequired = tag.getInt("ProcessingTicksRequired");
        this.energyPerTick = tag.getInt("ProcessingEnergyPerTick");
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
        return List.of(this.inputSlot, this.outputSlot);
    }

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableDouble.create(() -> this.progress, value -> this.progress = value));
        container.track(SyncableInt.create(() -> this.ticksRequired, value -> this.ticksRequired = value));
        container.track(SyncableInt.create(() -> this.energyPerTick, value -> this.energyPerTick = value));
        container.track(SyncableBoolean.create(() -> this.aeOutput, value -> this.aeOutput = value));
        // The hidden overflow of the processing slots lives outside the ItemStack, so it has to be
        // pushed to the client explicitly for the GUI to show the real stored amounts.
        for (ProcessingSlot slot : this.getMachineSlots()) {
            if (slot != null) {
                container.track(SyncableInt.create(slot::getStoredCount, slot::setSyncedStoredCount));
            }
        }
    }

    /* ----------------------------------------------------------------- saving */

    @Override
    public void saveAdditional(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.putDouble("ProcessingProgress", this.progress);
        tag.putInt("ProcessingTicksRequired", this.ticksRequired);
        tag.putInt("ProcessingEnergyPerTick", this.energyPerTick);
        tag.putBoolean("ProcessingAeOutput", this.aeOutput);
    }

    @Override
    public void loadAdditional(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.progress = tag.getDouble("ProcessingProgress");
        this.ticksRequired = tag.getInt("ProcessingTicksRequired");
        this.energyPerTick = tag.getInt("ProcessingEnergyPerTick");
        this.aeOutput = tag.getBoolean("ProcessingAeOutput");
    }
}
