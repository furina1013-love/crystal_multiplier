package cn.furina.crystalmultiplier.menu;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.content.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.content.ProcessingSlot;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Container of the processing machine: two machine slots (input + output) plus the player
 * inventory. The AE output switch is toggled through the vanilla container button packet, so no
 * custom network channel is needed (same pattern as the crystal multiplier menu).
 */
public class ProcessingMachineMenu extends MekanismTileContainer<ProcessingMachineBlockEntity> {

    /** Button id of the "AE output" switch in the side configuration window. */
    public static final int BUTTON_TOGGLE_AE_OUTPUT = 1;

    /**
     * Server side handler for the GUI buttons. The AE switch sends the vanilla container button
     * packet, so no custom network channel is needed for it.
     */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_AE_OUTPUT) {
            this.tile.setAeOutput(!this.tile.isAeOutputEnabled());
            return true;
        }
        return super.clickMenuButton(player, id);
    }

    public ProcessingMachineMenu(int id, Inventory inventory, ProcessingMachineBlockEntity tile) {
        super(CrystalMultiplierMod.PROCESSING_CONTAINER, id, inventory, tile);
    }

    public List<ProcessingSlot> getMachineSlots() {
        return this.tile.getMachineSlots();
    }

    /**
     * Index of the first machine slot in {@link #slots}.
     *
     * <p>The tile registers its slots first and {@code MekanismTileContainer} appends the 36 player
     * slots afterwards, so the machine slots always start at 0 - no arithmetic needed (the old
     * subtraction broke as soon as the machine gained its charging slot).</p>
     */
    public int getMachineSlotStart() {
        return 0;
    }

    public int getStoredCount(int machineIndex) {
        List<ProcessingSlot> machineSlots = this.getMachineSlots();
        return machineIndex >= 0 && machineIndex < machineSlots.size() ? machineSlots.get(machineIndex).getStack().getCount() : 0;
    }

    public int getSlotCapacity(int machineIndex) {
        return 64;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        int machineStart = this.getMachineSlotStart();
        List<ProcessingSlot> machineSlots = this.getMachineSlots();
        int machineIndex = index - machineStart;
        if (machineIndex >= 0 && machineIndex < machineSlots.size()) {
            ProcessingSlot machineSlot = machineSlots.get(machineIndex);
            if (machineSlot.isEmpty()) {
                return ItemStack.EMPTY;
            }
            return this.drainToPlayer(player, this.slots.get(index), machineSlot);
        }
        return super.quickMoveStack(player, index);
    }

    /**
     * Moves the whole stored amount into the player inventory in one shift click, so a slot with
     * hidden overflow is never drained in several steps.
     */
    /**
     * Shift click out of a machine slot: everything goes to the player inventory in one go and
     * whatever does not fit is put back, so a full inventory never loses items.
     */
    private ItemStack drainToPlayer(Player player, Slot containerSlot, ProcessingSlot machineSlot) {
        ItemStack stack = machineSlot.getStack();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack moving = machineSlot.extractItem(stack.getCount(), Action.EXECUTE, AutomationType.MANUAL);
        if (moving.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int before = moving.getCount();
        int playerStart = this.slots.size() - 36;
        this.moveItemStackTo(moving, playerStart, this.slots.size(), true);
        int moved = before - moving.getCount();
        if (moved <= 0) {
            machineSlot.insertItem(moving, Action.EXECUTE, AutomationType.INTERNAL);
            return ItemStack.EMPTY;
        }
        if (!moving.isEmpty()) {
            machineSlot.insertItem(moving, Action.EXECUTE, AutomationType.INTERNAL);
        }
        ItemStack movedStack = stack.copyWithCount(moved);
        containerSlot.setChanged();
        containerSlot.onTake(player, movedStack);
        return movedStack;
    }

}
