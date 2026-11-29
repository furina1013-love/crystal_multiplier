package cn.furina.crystalmultiplier.mixin;

import cn.furina.crystalmultiplier.client.gui.CrystalChildAdder;
import cn.furina.crystalmultiplier.client.gui.MachineToggleButton;
import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.window.GuiSideConfiguration;
import mekanism.common.tile.base.TileEntityMekanism;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the per-machine switches (AE output / stock stop / stock start) to the side configuration
 * window of the crystal multiplier, next to Mekanism's own auto-eject button. Other machines are
 * left untouched (the tile check below).
 */
@Mixin(value = GuiSideConfiguration.class, remap = false)
public abstract class GuiSideConfigurationMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("crystal_multiplier/side_config");

    @Shadow(remap = false)
    @Final
    private TileEntityMekanism tile;

    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void crystal$addAeOutputButton(IGuiWrapper gui, int x, int y, TileEntityMekanism tile, CallbackInfo ci) {
        if (!(tile instanceof CrystalMultiplierBlockEntity machine)) {
            return;
        }
        try {
            // Mekanism's auto-eject button sits at (136, 6); ours go below it in a column.
            ((CrystalChildAdder) (Object) this).crystal$addChild(
                    new MachineToggleButton(gui, 136, 24, machine, MachineToggleButton.Kind.AE_OUTPUT));
            ((CrystalChildAdder) (Object) this).crystal$addChild(
                    new MachineToggleButton(gui, 136, 42, machine, MachineToggleButton.Kind.STOCK_STOP));
            ((CrystalChildAdder) (Object) this).crystal$addChild(
                    new MachineToggleButton(gui, 136, 60, machine, MachineToggleButton.Kind.STOCK_START));
        } catch (Throwable t) {
            LOGGER.warn("crystal_multiplier: could not add the per-machine buttons", t);
        }
    }
}
