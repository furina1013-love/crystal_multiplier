package cn.furina.crystalmultiplier.machine.crafter;

import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.BlockTypeTile;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

/** The crafting machine block: same BlockTile pattern as the processing machine. */
public class CraftingMachineBlock extends BlockTile<CraftingMachineBlockEntity, BlockTypeTile<CraftingMachineBlockEntity>> {

    public CraftingMachineBlock(BlockTypeTile<CraftingMachineBlockEntity> type) {
        super(type, properties -> properties
                .mapColor(MapColor.METAL)
                .strength(3.5F, 6.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops());
    }

    /**
     * Mining speed, copied from the processing machine: BlockTile#getDestroyProgress asks the
     * security component first and returns 0 when it is missing, so the vanilla formula is used.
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
