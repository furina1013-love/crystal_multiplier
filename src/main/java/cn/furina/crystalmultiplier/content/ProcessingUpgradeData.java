package cn.furina.crystalmultiplier.content;

import net.minecraft.nbt.CompoundTag;
import mekanism.common.upgrade.IUpgradeData;

/**
 * Immutable snapshot of the processing machine state handed around by Mekanism when the block
 * entity is recreated (upgrade changes, block rotation). Same trick as CrystalUpgradeData: the
 * parsed values live in a plain tag, so the snapshot survives loader changes untouched.
 */
public record ProcessingUpgradeData(CompoundTag tag) implements IUpgradeData {

    public CompoundTag getTag() {
        return this.tag;
    }
}
