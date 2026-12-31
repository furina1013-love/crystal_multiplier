package cn.furina.crystalmultiplier.compat.ae2;

import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * The machine surface the AE2 output facade ({@code Ae2Output}) actually needs: one input slot,
 * one output slot and the side hint. {@code Ae2Compat} / {@code Ae2Output} are written against
 * this interface so one implementation serves both the crystal multiplier and the processing
 * machine without the facade ever naming a concrete tile class.
 */
public interface AeOutputCapable {

    /** Slot holding the input; never {@code null} after construction (may be empty). */
    mekanism.common.inventory.slot.BasicInventorySlot getInputSlot();

    /** Slot holding the finished products; never {@code null} after construction (may be empty). */
    mekanism.common.inventory.slot.BasicInventorySlot getOutputSlot();

    /**
     * Every slot finished products may sit in. Machines with a whole row of output slots override
     * this; the single slot default keeps the crystal multiplier unchanged.
     */
    default java.util.List<? extends BasicInventorySlot> getOutputSlots() {
        BasicInventorySlot slot = this.getOutputSlot();
        return slot == null ? java.util.List.of() : java.util.List.of(slot);
    }

    /** Total items stored in the output slot. */
    int aeStoredCount();

    /** Removes up to amount stored items from the output slot; returns how many left. */
    int aeShrinkStored(int amount);


    /** Whether the per-machine AE output switch is on. */
    boolean isAeOutputEnabled();

    /** Level the machine lives in (for the AE2 neighbour scan). */
    @Nullable
    Level getLevel();

    /** Machine position (for the AE2 neighbour scan). */
    BlockPos getBlockPos();

    /** Side of the machine that last had a working ME network, or {@code null} when unknown. */
    @Nullable
    Direction getAeSideHint();

    /** Remembers (or clears) the side hint. */
    void setAeSideHint(@Nullable Direction side);
}
