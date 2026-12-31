package cn.furina.crystalmultiplier.machine.processor;

import mekanism.api.Action;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.api.AutomationType;
import mekanism.api.Upgrade;
import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.BlockTypeTile;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.component.TileComponentUpgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;
import cn.furina.crystalmultiplier.machine.common.CrystalTier;

/**
 * The single tier of the generic processing machine. Like the crystal multiplier it is a
 * {@link BlockTile}, so Mekanism handles the facing, the active state and the GUI opening.
 *
 * <p>1.21.1 port notes: Mekanism 10.7 renamed {@code ItemRegistryObject#getItemStack(int)} to
 * {@code asStack(int)}; comparator output comes from {@code Attributes.COMPARATOR} on the block
 * type plus the tile's {@code getRedstoneLevel()} override (see the block entity).</p>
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

    /** Tier of this machine block; drives speed, energy buffer and slot size. */
    public CrystalTier getTier() {
        return this.tier;
    }

    // 1.21.1: comparator support comes from Attributes.COMPARATOR (registered on the block type in
    // CrystalMultiplierMod) + ProcessingMachineBlockEntity#getRedstoneLevel; no block side override
    // needed, BlockMekanism reads the tile directly.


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
