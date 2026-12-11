package cn.furina.crystalmultiplier.content;

import mekanism.api.Action;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.api.AutomationType;
import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.BlockTypeTile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * The single tier of the generic processing machine. Like the crystal multiplier it is a
 * {@link BlockTile}, so Mekanism handles the facing, the active state and the GUI opening.
 */
public class ProcessingMachineBlock extends BlockTile<ProcessingMachineBlockEntity, BlockTypeTile<ProcessingMachineBlockEntity>> {

    private final CrystalTier tier;

    public ProcessingMachineBlock(BlockTypeTile<ProcessingMachineBlockEntity> type, CrystalTier tier) {
        super(type, properties -> properties
                .mapColor(MapColor.METAL)
                .strength(3.5F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops());
        this.tier = tier;
    }

    /* ------------------------------------------------------------- comparator */

    /** Tier of this machine block; drives speed, energy buffer and slot size. */
    public CrystalTier getTier() {
        return this.tier;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ProcessingMachineBlockEntity machine
                ? machine.getAnalogOutputSignal()
                : 0;
    }

}
