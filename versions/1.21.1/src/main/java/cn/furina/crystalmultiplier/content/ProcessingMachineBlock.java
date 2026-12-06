package cn.furina.crystalmultiplier.content;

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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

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

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof ProcessingMachineBlockEntity machine) {
                // Drop everything that is stored in the machine slots, including the hidden overflow.
                for (BasicInventorySlot slot : machine.getMachineSlots()) {
                    ItemStack prototype = slot.getStack();
                    while (!prototype.isEmpty() && slot.getStack().getCount() > 0) {
                        int maxStack = Math.max(1, prototype.getMaxStackSize());
                        int amount = Math.min(slot.getStack().getCount(), maxStack);
                        ItemStack extracted = slot.extractItem(amount, Action.EXECUTE, AutomationType.MANUAL);
                        if (extracted.isEmpty()) {
                            break;
                        }
                        popResource(level, pos, extracted);
                    }
                }
                // Installed Mekanism upgrades are kept in a virtual slot, so they have to be dropped by hand.
                TileComponentUpgrade upgradeComponent = machine.getComponent();
                if (upgradeComponent != null) {
                    dropUpgrades(level, pos, upgradeComponent);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    private static void dropUpgrades(Level level, BlockPos pos, TileComponentUpgrade component) {
        for (Upgrade type : new Upgrade[]{Upgrade.SPEED, Upgrade.ENERGY}) {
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

    private static ItemStack upgradeStack(Upgrade type, int count) {
        return switch (type) {
            // Mekanism 10.7: ItemRegistryObject#getItemStack(int) was renamed to asStack(int).
            case SPEED -> MekanismItems.SPEED_UPGRADE.asStack(count);
            case ENERGY -> MekanismItems.ENERGY_UPGRADE.asStack(count);
            default -> ItemStack.EMPTY;
        };
    }
}
