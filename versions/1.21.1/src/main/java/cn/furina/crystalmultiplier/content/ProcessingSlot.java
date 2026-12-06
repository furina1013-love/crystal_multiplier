package cn.furina.crystalmultiplier.content;

import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.IntSupplier;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * A Mekanism machine slot that can hold more than one ItemStack worth of items. This is the
 * big-stack CrystalSlot idea reduced to a plain processing machine: one input slot, one output
 * slot, a fixed normal capacity (64) and no tier scaling.
 *
 * <p>The slot must never name a machine specific class, so the AE2 output facade can reuse it
 * for the processing machine too (see {@code AeOutputCapable} / {@code ProcessingMachine}).
 * Like the 1.21.1 CrystalSlot it keeps the amount above one visible stack in {@link #extra} and
 * serialises that overflow in its own NBT.</p>
 */
public class ProcessingSlot extends BasicInventorySlot {

    /** Absolute safety ceiling for the visible stack; real visibility follows the item limit. */
    public static final int MAX_VISIBLE = 64;

    /** Both machine slots hold one stack worth of items plus a hidden overflow up to this cap. */
    public static final int CAPACITY = 64;

    /** NBT key of the hidden overflow, next to the vanilla stack tag. */
    private static final String EXTRA_KEY = "ProcessingExtra";

    /** Output slots are never filled by players or pipes. */
    private static final BiPredicate<ItemStack, AutomationType> NEVER_INSERT = (stack, type) -> false;

    private final IntSupplier capacity;
    private final boolean output;
    /** Recipe/space filter of an input slot; {@code null} means "anything goes". */
    @Nullable
    private final Predicate<ItemStack> filter;
    /** Called when something is put in from outside (player or pipe), used for the auto split. */
    @Nullable
    private final Runnable onExternalChange;
    private int extra;

    private ProcessingSlot(IntSupplier capacity, boolean output, @Nullable Predicate<ItemStack> filter,
                           @Nullable Runnable onExternalChange, @Nullable IContentsListener listener, int x, int y) {
        super(MAX_VISIBLE,
                output
                        ? ConstantPredicates.<ItemStack, AutomationType>alwaysTrueBi()
                        : ConstantPredicates.<ItemStack>notExternal(),
                output
                        ? NEVER_INSERT
                        : ConstantPredicates.<ItemStack, AutomationType>alwaysTrueBi(),
                ConstantPredicates.<ItemStack>alwaysTrue(),
                listener, x, y);
        this.capacity = capacity;
        this.output = output;
        this.filter = filter;
        this.onExternalChange = onExternalChange;
        // The slot handles its own limits: getLimit is the real capacity, the stack itself
        // never grows past its own max stack size.
        this.obeyStackLimit = false;
        this.setSlotType(output ? ContainerSlotType.OUTPUT : ContainerSlotType.INPUT);
    }

    public static ProcessingSlot input(IntSupplier capacity, @Nullable Predicate<ItemStack> filter,
                                       @Nullable Runnable onExternalChange, @Nullable IContentsListener listener,
                                       int x, int y) {
        return new ProcessingSlot(capacity, false, filter, onExternalChange, listener, x, y);
    }

    public static ProcessingSlot output(IntSupplier capacity, @Nullable IContentsListener listener,
                                        int x, int y) {
        return new ProcessingSlot(capacity, true, null, null, listener, x, y);
    }

    public boolean isOutput() {
        return this.output;
    }

    @Override
    public boolean isItemValid(ItemStack stack) {
        // Output slots are filled by the machine through insertInternal, never by players or pipes.
        // Input slots only take items this machine has a recipe for and can currently output,
        // which is also what makes the machine "block" instead of swallowing unusable items.
        return !this.output && (this.filter == null || this.filter.test(stack)) && super.isItemValid(stack);
    }

    /** Total amount stored in this slot: the visible ItemStack plus the hidden overflow. */
    public int getStoredCount() {
        return this.current.getCount() + this.extra;
    }

    /** Real capacity of this slot (a fixed 64 for both slots of this machine). */
    public int getCapacity() {
        return Math.max(1, this.capacity.getAsInt());
    }

    @Override
    public int getCount() {
        return this.getStoredCount();
    }

    @Override
    public int getLimit(ItemStack stack) {
        // getLimit is what pipes/hoppers use to size their insertion, the real limit is the cap.
        return this.getCapacity();
    }

    /** How many items may live inside one visible stack without breaking vanilla assumptions. */
    private int visibleLimit(ItemStack stack) {
        int limit = stack.isEmpty() ? MAX_VISIBLE : stack.getMaxStackSize();
        return Math.max(1, Math.min(MAX_VISIBLE, limit));
    }

    private ItemStack insert(ItemStack stack, Action action) {
        if (stack.isEmpty()) {
            return stack;
        }
        if (!this.isEmpty() && !ItemStack.isSameItemSameComponents(this.current, stack)) {
            return stack;
        }
        int stored = this.getStoredCount();
        int space = this.getCapacity() - stored;
        if (space <= 0) {
            return stack;
        }
        int moved = Math.min(space, stack.getCount());
        if (moved <= 0) {
            return stack;
        }
        if (action.execute()) {
            this.write(stack, stored + moved);
        }
        ItemStack remainder = stack.copy();
        remainder.shrink(moved);
        return remainder;
    }

    @Override
    public ItemStack insertItem(ItemStack stack, Action action, AutomationType automationType) {
        // Output slots are filled by the machine itself through insertInternal.
        if (this.output) {
            return stack;
        }
        int before = this.getStoredCount();
        ItemStack remainder = this.insert(stack, action);
        if (action.execute() && this.getStoredCount() != before && this.onExternalChange != null) {
            this.onExternalChange.run();
        }
        return remainder;
    }

    /** Machine internal insertion, allowed for output slots as well. */
    public ItemStack insertInternal(ItemStack stack, Action action) {
        return this.insert(stack, action);
    }

    @Override
    public ItemStack extractItem(int amount, Action action, AutomationType automationType) {
        if (this.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        // Pipes must not pull the input back out of the machine; players and the machine itself may.
        if (!this.output && automationType == AutomationType.EXTERNAL) {
            return ItemStack.EMPTY;
        }
        int perStack = Math.max(1, this.current.getMaxStackSize());
        int moved = Math.min(Math.min(amount, perStack), this.getStoredCount());
        if (moved <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack result = this.current.copyWithCount(moved);
        if (action.execute()) {
            this.write(this.current, this.getStoredCount() - moved);
        }
        return result;
    }

    /**
     * Removes up to {@code amount} stored items in one go, without the per-stack extraction cap of
     * {@link #extractItem(int, Action, AutomationType)}. Used by the AE2 output so a full slot can
     * leave the machine in a single tick.
     *
     * @return how many items were actually removed
     */
    public int shrinkStored(int amount) {
        int stored = this.getStoredCount();
        if (stored <= 0 || amount <= 0) {
            return 0;
        }
        int moved = Math.min(stored, amount);
        this.write(this.current, stored - moved);
        return moved;
    }

    @Override
    public void setStack(ItemStack stack) {
        if (stack.isEmpty()) {
            this.write(ItemStack.EMPTY, 0);
            return;
        }
        if (!this.isItemValid(stack)) {
            // Never throw here: a stricter input filter must not turn a click into a crash.
            return;
        }
        this.write(stack, stack.getCount());
        if (this.onExternalChange != null) {
            this.onExternalChange.run();
        }
    }

    @Override
    public void setStackUnchecked(ItemStack stack) {
        if (stack.isEmpty()) {
            this.write(ItemStack.EMPTY, 0);
            return;
        }
        // Deserialisation hands the visible stack back; the overflow arrives separately in
        // deserializeNBT. Keeping a matching overflow here makes vanilla slot code that re-applies
        // the same stack idempotent instead of wiping the stored amount.
        int incoming = stack.getCount();
        int vanillaLimit = stack.getMaxStackSize();
        int kept = incoming <= vanillaLimit && ItemStack.isSameItemSameComponents(this.current, stack)
                ? this.extra : 0;
        this.write(stack, incoming + kept);
    }

    private void write(ItemStack prototype, int total) {
        int clamped = Math.max(0, Math.min(this.getCapacity(), total));
        if (clamped <= 0 || prototype.isEmpty()) {
            this.current = ItemStack.EMPTY;
            this.extra = 0;
        } else {
            int visible = Math.min(clamped, this.visibleLimit(prototype));
            this.current = prototype.copyWithCount(visible);
            this.extra = clamped - visible;
        }
        this.onContentsChanged();
    }

    /** Client side update of the stored total pushed by the container tracker of the tile. */
    public void setSyncedStoredCount(int total) {
        this.extra = Math.max(0, total - this.current.getCount());
    }

    @Override
    public @NotNull CompoundTag serializeNBT(@NotNull HolderLookup.Provider provider) {
        CompoundTag tag = super.serializeNBT(provider);
        if (this.extra > 0) {
            tag.putInt(EXTRA_KEY, this.extra);
        }
        return tag;
    }

    @Override
    public void deserializeNBT(@NotNull HolderLookup.Provider provider, @NotNull CompoundTag tag) {
        super.deserializeNBT(provider, tag);
        // Applied after the vanilla stack: the overflow is authoritative, the visible stack is only
        // the part vanilla is able to carry.
        this.extra = Math.max(0, tag.getInt(EXTRA_KEY));
    }
}
