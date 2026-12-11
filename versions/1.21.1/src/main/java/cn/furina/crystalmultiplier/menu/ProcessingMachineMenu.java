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

    /** Index of the first machine slot in {@link #slots}. Works for both the server and the client. */
    public int getMachineSlotStart() {
        return this.slots.size() - 36 - this.getMachineSlots().size();
    }

    public int getStoredCount(int machineIndex) {
        List<ProcessingSlot> machineSlots = this.getMachineSlots();
        return machineIndex >= 0 && machineIndex < machineSlots.size() ? machineSlots.get(machineIndex).getStoredCount() : 0;
    }

    public int getSlotCapacity(int machineIndex) {
        List<ProcessingSlot> machineSlots = this.getMachineSlots();
        return machineIndex >= 0 && machineIndex < machineSlots.size() ? machineSlots.get(machineIndex).getCapacity() : 0;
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
        // Player -> machine: Mekanism's slot implementation delegates to ProcessingSlot#insertItem.
        return super.quickMoveStack(player, index);
    }

    /**
     * Moves the whole stored amount into the player inventory in one shift click, so a slot with
     * hidden overflow is never drained in several steps.
     */
    private ItemStack drainToPlayer(Player player, Slot containerSlot, ProcessingSlot machineSlot) {
        ItemStack movedTotal = ItemStack.EMPTY;
        int playerStart = this.slots.size() - 36;
        while (!machineSlot.isEmpty()) {
            ItemStack extracted = machineSlot.extractItem(ProcessingSlot.MAX_VISIBLE, Action.SIMULATE, AutomationType.MANUAL);
            if (extracted.isEmpty()) {
                break;
            }
            int before = extracted.getCount();
            this.moveItemStackTo(extracted, playerStart, this.slots.size(), true);
            int moved = before - extracted.getCount();
            if (moved <= 0) {
                break;
            }
            ItemStack moving = extracted.copyWithCount(moved);
            machineSlot.extractItem(moved, Action.EXECUTE, AutomationType.MANUAL);
            containerSlot.onTake(player, moving.copy());
            if (movedTotal.isEmpty()) {
                movedTotal = moving;
            } else {
                movedTotal.grow(moved);
            }
        }
        return movedTotal;
    }
}
