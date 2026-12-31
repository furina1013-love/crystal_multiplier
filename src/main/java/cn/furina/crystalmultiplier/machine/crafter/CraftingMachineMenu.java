package cn.furina.crystalmultiplier.machine.crafter;

import cn.furina.crystalmultiplier.registry.ModRegistry;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.machine.crafter.CraftingMachineBlockEntity;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/**
 * Container of the crafting machine. Slot handling, shift clicking and upgrade slots all come
 * from {@link MekanismTileContainer}; this class only forwards the two GUI buttons (recipe lock
 * and grid limit) to the tile.
 */
public class CraftingMachineMenu extends MekanismTileContainer<CraftingMachineBlockEntity> {

    public static final int BUTTON_TOGGLE_LOCK = 1;
    public static final int BUTTON_CYCLE_SLOT_LIMIT = 2;
    public static final int BUTTON_TOGGLE_AUTO_INPUT = 3;

    public CraftingMachineMenu(int id, Inventory inventory, CraftingMachineBlockEntity tile) {
        super(ModRegistry.CRAFTING_CONTAINER, id, inventory, tile);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_LOCK) {
            this.tile.setRecipeLocked(!this.tile.isRecipeLocked());
            return true;
        }
        if (id == BUTTON_CYCLE_SLOT_LIMIT) {
            this.tile.cycleSlotLimit();
            return true;
        }
        if (id == BUTTON_TOGGLE_AUTO_INPUT) {
            this.tile.setAutoInput(!this.tile.isAutoInput());
            return true;
        }
        return super.clickMenuButton(player, id);
    }
}
