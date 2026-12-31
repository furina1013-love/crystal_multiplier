package cn.furina.crystalmultiplier.mixin;

import cn.furina.crystalmultiplier.client.gui.CrystalChildAdder;
import cn.furina.crystalmultiplier.client.gui.ProcessingAeOutputButton;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlockEntity;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.window.GuiSideConfiguration;
import mekanism.common.inventory.container.SelectedWindowData;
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
 * Adds the AE output switch to the side configuration window of the processing machine, next to
 * Mekanism's own auto-eject button. Other machines are left untouched (the tile check below);
 * the crystal multiplier has its own mixin with its three switches.
 * 1.21.1: the constructor takes an extra SelectedWindowData parameter.
 */
@Mixin(value = GuiSideConfiguration.class, remap = false)
public abstract class GuiSideConfigurationProcessingMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("crystal_multiplier/side_config");

    @Shadow(remap = false)
    @Final
    private TileEntityMekanism tile;

    @Inject(method = "<init>", at = @At("TAIL"), remap = false)
    private void crystal$addProcessingAeOutputButton(IGuiWrapper gui, int x, int y, TileEntityMekanism tile,
                                                     SelectedWindowData windowData, CallbackInfo ci) {
        if (!(tile instanceof ProcessingMachineBlockEntity machine)) {
            return;
        }
        try {
            // Mekanism's auto-eject button sits at (136, 6); the AE switch goes below it.
            ((CrystalChildAdder) (Object) this).crystal$addChild(
                    new ProcessingAeOutputButton(gui, 136, 24, machine));
        } catch (Throwable t) {
            LOGGER.warn("crystal_multiplier: could not add the processing machine buttons", t);
        }
    }
}
