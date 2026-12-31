package cn.furina.crystalmultiplier.machine.processor;

import cn.furina.crystalmultiplier.registry.ModRegistry;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.machine.processor.ProcessingSlot;
import java.util.List;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Container of the processing machine.
 *
 * <p>Shift clicking, slot ordering and the upgrade slots are handled by Mekanism's own
 * {@link MekanismTileContainer}; this class only adds the AE output switch button, so nothing here
 * re-implements container behaviour.</p>
 */
public class ProcessingMachineMenu extends MekanismTileContainer<ProcessingMachineBlockEntity> {

    /** Button id of the "AE output" switch in the side configuration window. */
    public static final int BUTTON_TOGGLE_AE_OUTPUT = 1;

    public ProcessingMachineMenu(int id, Inventory inventory, ProcessingMachineBlockEntity tile) {
        super(ModRegistry.PROCESSING_CONTAINER, id, inventory, tile);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_AE_OUTPUT) {
            this.tile.setAeOutput(!this.tile.isAeOutputEnabled());
            return true;
        }
        return super.clickMenuButton(player, id);
    }

    public List<ProcessingSlot> getMachineSlots() {
        return this.tile.getMachineSlots();
    }
}
