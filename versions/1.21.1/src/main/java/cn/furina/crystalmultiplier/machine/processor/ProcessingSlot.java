package cn.furina.crystalmultiplier.machine.processor;

import java.util.function.IntSupplier;
import java.util.function.Predicate;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.functions.ConstantPredicates;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Machine slot of the processing machine.
 *
 * <p>Deliberately minimal: one ordinary ItemStack, a fixed capacity and nothing else. The earlier
 * version kept a hidden overflow counter outside the ItemStack and rebuilt it during
 * deserialisation; that code path could throw while a chunk loaded, which left the machine tile
 * broken (and the block unbreakable). No hidden state means no such failure mode.</p>
 *
 * <p>Input slots carry a filter (does this machine have a recipe for the item, and is there room
 * for the product) and report every outside insertion so the tile can spread the items over its
 * parallel columns, exactly like a Mekanism factory.</p>
 */
public class ProcessingSlot extends BasicInventorySlot {

    /** Hard ceiling of the visible stack; the real limit comes from the tier. */
    public static final int MAX_VISIBLE = 64;

    private final IntSupplier capacity;
    private final boolean output;
    @Nullable
    private final Predicate<ItemStack> filter;
    @Nullable
    private final Runnable onExternalChange;

    private ProcessingSlot(IntSupplier capacity, boolean output, @Nullable Predicate<ItemStack> filter,
                           @Nullable Runnable onExternalChange, @Nullable IContentsListener listener, int x, int y) {
        super(MAX_VISIBLE,
                // Taking items out is always allowed for players; pipes must not pull the
                // ingredient back out of an input slot.
                (stack, type) -> output || type != AutomationType.EXTERNAL,
                // Pipes may fill input slots; the validator decides what is accepted. Output slots
                // are only filled by the machine itself, which inserts with INTERNAL automation.
                (stack, type) -> !output || type == AutomationType.INTERNAL,
                ConstantPredicates.<ItemStack>alwaysTrue(),
                listener, x, y);
        this.capacity = capacity;
        this.output = output;
        this.filter = filter;
        this.onExternalChange = onExternalChange;
        // The slot enforces its own limit through getLimit; the stack keeps its vanilla size.
        this.obeyStackLimit = false;
        this.setSlotType(output ? ContainerSlotType.OUTPUT : ContainerSlotType.INPUT);
    }

    public static ProcessingSlot input(IntSupplier capacity, @Nullable Predicate<ItemStack> filter,
                                       @Nullable Runnable onExternalChange, @Nullable IContentsListener listener,
                                       int x, int y) {
        return new ProcessingSlot(capacity, false, filter, onExternalChange, listener, x, y);
    }

    public static ProcessingSlot output(IntSupplier capacity, @Nullable IContentsListener listener, int x, int y) {
        return new ProcessingSlot(capacity, true, null, null, listener, x, y);
    }

    public boolean isOutput() {
        return this.output;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        // This is the item validator only. Whether something may enter from outside is decided by
        // the canInsert predicate above, so an output slot still reports its product as valid -
        // otherwise BasicInventorySlot#insertItem would refuse the machine's own INTERNAL insertion.
        return (this.filter == null || this.filter.test(stack)) && super.isItemValid(stack);
    }

    @Override
    public int getLimit(ItemStack stack) {
        return Math.max(1, this.capacity.getAsInt());
    }

    @Override
    public ItemStack insertItem(ItemStack stack, Action action, AutomationType automationType) {
        // The machine itself inserts its products with INTERNAL; players and pipes never fill an
        // output slot. Rejecting INTERNAL too used to make the machine unable to produce at all.
        if (this.output && automationType != AutomationType.INTERNAL) {
            return stack;
        }
        int before = this.getStack().getCount();
        ItemStack remainder = super.insertItem(stack, action, automationType);
        if (action.execute() && this.getStack().getCount() != before && this.onExternalChange != null) {
            this.onExternalChange.run();
        }
        return remainder;
    }

    @Override
    public void setStack(ItemStack stack) {
        if (!stack.isEmpty() && !this.isItemValid(stack)) {
            // Never throw: a rejected click must not crash the client or the server.
            return;
        }
        super.setStack(stack);
        if (this.onExternalChange != null) {
            this.onExternalChange.run();
        }
    }
}
