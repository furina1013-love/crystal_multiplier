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

    /**
     * Comparator support. In 1.20.1 the vanilla hook lives on the block, not on the block entity:
     * {@code BlockBehaviour#getAnalogOutputSignal(state, level, pos)} is what a comparator asks, and
     * {@code hasAnalogOutputSignal} decides whether it is asked at all. Both are forwarded to
     * {@link ProcessingMachineBlockEntity#getAnalogOutputSignal()} (progress or input fill * 15).
     */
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

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof ProcessingMachineBlockEntity machine) {
                // Drop everything that is stored in the machine slots, including the hidden overflow.
                for (BasicInventorySlot slot : machine.getMachineSlots()) {
                    ItemStack prototype = slot.getStack();
                    while (!prototype.isEmpty() && slot.getStack().getCount() > 0) {
                        int maxStack = Math.max(1, prototype.getItem().getMaxStackSize());
                        int amount = Math.min(slot.getStack().getCount(), maxStack);
                        ItemStack extracted = slot.extractItem(amount, Action.EXECUTE, AutomationType.MANUAL);
                        if (extracted.isEmpty()) {
                            break;
                        }
                        popResource(level, pos, extracted);
                    }
                }
                // Installed Mekanism upgrades are kept in a virtual slot, so they have to be dropped by hand.
                var upgradeComponent = machine.getComponent();
                if (upgradeComponent != null) {
                    dropUpgrades(level, pos, upgradeComponent);
                }
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    private static void dropUpgrades(Level level, BlockPos pos, mekanism.common.tile.component.TileComponentUpgrade component) {
        for (mekanism.api.Upgrade type : new mekanism.api.Upgrade[]{mekanism.api.Upgrade.SPEED, mekanism.api.Upgrade.ENERGY}) {
            int count = component.getUpgrades(type);
            while (count > 0) {
                int amount = Math.min(count, Math.max(1, upgradeStack(type, 1).getMaxStackSize()));
                ItemStack stack = upgradeStack(type, amount);
                if (stack.isEmpty()) {
                    break;
                }
                popResource(level, pos, stack);
                count -= amount;
            }
        }
        // Cards that are still waiting in the upgrade input slot are not counted as installed yet.
        for (ItemStack stack : new ItemStack[]{component.getUpgradeSlot().getStack(), component.getUpgradeOutputSlot().getStack()}) {
            if (!stack.isEmpty()) {
                popResource(level, pos, stack.copy());
            }
        }
        component.getUpgradeSlot().setEmpty();
        component.getUpgradeOutputSlot().setEmpty();
    }

    private static ItemStack upgradeStack(mekanism.api.Upgrade type, int count) {
        return switch (type) {
            case SPEED -> mekanism.common.registries.MekanismItems.SPEED_UPGRADE.getItemStack(count);
            case ENERGY -> mekanism.common.registries.MekanismItems.ENERGY_UPGRADE.getItemStack(count);
            default -> ItemStack.EMPTY;
        };
    }
}
