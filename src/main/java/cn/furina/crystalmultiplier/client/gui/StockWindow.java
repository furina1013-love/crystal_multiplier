package cn.furina.crystalmultiplier.client.gui;

import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.common.inventory.container.SelectedWindowData.WindowType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Secondary window of the machine (opened from the GUI button): the AE output switch, the stock
 * control switch and the two stock thresholds. Bersions of the same style as Mekanism's own side
 * configuration window; every control sends a vanilla container button packet.
 */
public class StockWindow extends GuiWindow {

    public StockWindow(IGuiWrapper gui, int x, int y, CrystalMultiplierBlockEntity tile) {
        super(gui, x, y, 140, 76, WindowType.SIDE_CONFIG);
        CrystalChildAdder adder = (CrystalChildAdder) (Object) this;
        adder.crystal$addChild(new MachineToggleButton(gui, 10, 8, tile, MachineToggleButton.Kind.AE_OUTPUT));
        adder.crystal$addChild(new MachineToggleButton(gui, 30, 8, tile, MachineToggleButton.Kind.STOCK));
        adder.crystal$addChild(stockButton(gui, 10, 30, "-", CrystalMultiplierMenu.BUTTON_STOCK_STOP_DOWN,
                "crystal_multiplier.gui.stock_stop_short", tile.getStockStopThreshold()));
        adder.crystal$addChild(stockButton(gui, 34, 30, "+", CrystalMultiplierMenu.BUTTON_STOCK_STOP_UP,
                "crystal_multiplier.gui.stock_stop_short", tile.getStockStopThreshold()));
        adder.crystal$addChild(stockButton(gui, 10, 52, "-", CrystalMultiplierMenu.BUTTON_STOCK_START_DOWN,
                "crystal_multiplier.gui.stock_start_short", tile.getStockStartThreshold()));
        adder.crystal$addChild(stockButton(gui, 34, 52, "+", CrystalMultiplierMenu.BUTTON_STOCK_START_UP,
                "crystal_multiplier.gui.stock_start_short", tile.getStockStartThreshold()));
    }

    private static MekanismButton stockButton(IGuiWrapper gui, int x, int y, String label, int buttonId,
                                              String tooltipKey, int value) {
        return new MekanismButton(gui, x, y, 18, 18, Component.literal(label), () -> click(buttonId),
                (element, graphics, mouseX, mouseY) -> element.displayTooltips(graphics, mouseX, mouseY,
                        Component.translatable(tooltipKey, value)));
    }

    private static void click(int id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.gameMode != null
                && minecraft.player.containerMenu instanceof CrystalMultiplierMenu menu) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }
}
