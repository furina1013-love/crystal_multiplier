package cn.furina.crystalmultiplier.machine.crafter;

import java.util.function.IntSupplier;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * One cell of the crafting machine's 3x3 grid (or its output slot).
 *
 * <p>The capacity is read from the machine on every call, so the GUI button that cycles the grid
 * limit (1 / 4 / 16 / 64) takes effect immediately without rebuilding any slot. The grid accepts
 * anything from players and pipes; the output slot only accepts the machine's own internal insert,
 * exactly like the processing machine's output slot.</p>
 */
public class CraftingSlot extends BasicInventorySlot {

    private final IntSupplier capacity;
    private final boolean output;

    private CraftingSlot(IntSupplier capacity, boolean output, @Nullable IContentsListener listener, int x, int y) {
        super(64,
                // Pipes must not pull ingredients back out of the grid; players and the machine can.
                (stack, type) -> output || type != AutomationType.EXTERNAL,
                (stack, type) -> !output || type == AutomationType.INTERNAL,
                BasicInventorySlot.alwaysTrue, listener, x, y);
        this.capacity = capacity;
        this.output = output;
        // The stack keeps its vanilla size; the slot enforces the limit through getLimit.
        this.obeyStackLimit = false;
        this.setSlotType(output ? ContainerSlotType.OUTPUT : ContainerSlotType.INPUT);
    }

    public static CraftingSlot input(IntSupplier capacity, @Nullable IContentsListener listener, int x, int y) {
        return new CraftingSlot(capacity, false, listener, x, y);
    }

    public static CraftingSlot output(IntSupplier capacity, @Nullable IContentsListener listener, int x, int y) {
        return new CraftingSlot(capacity, true, listener, x, y);
    }

    public boolean isOutput() {
        return this.output;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        return super.isItemValid(stack);
    }

    @Override
    public int getLimit(ItemStack stack) {
        return Math.max(1, this.capacity.getAsInt());
    }
}
