package cn.furina.crystalmultiplier.machine.processor;

import mekanism.api.Action;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.api.AutomationType;
import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.BlockTypeTile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.material.MapColor;
import cn.furina.crystalmultiplier.machine.common.CrystalTier;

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


    /**
     * Mining speed.
     *
     * <p>{@link mekanism.common.block.prefab.BlockTile#getDestroyProgress} asks Mekanism's security
     * system first and returns {@code 0.0F} when the tile has no security component, which made this
     * machine impossible to break. The vanilla formula is used instead, so the machine can always be
     * mined - it has no owner and no access list.</p>
     */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos,
                                       @Nullable BlockEntity tile) {
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness == -1.0F) {
            return 0.0F;
        }
        int divisor = player.hasCorrectToolForDrops(state) ? 30 : 100;
        return player.getDestroySpeed(state) / hardness / (float) divisor;
    }
}
