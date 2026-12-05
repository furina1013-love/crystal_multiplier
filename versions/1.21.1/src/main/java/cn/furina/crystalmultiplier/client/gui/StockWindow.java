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
 * control switch and the two stock thresholds, all synced per machine.
 */
public class StockWindow extends GuiWindow {

    public StockWindow(IGuiWrapper gui, int x, int y, CrystalMultiplierBlockEntity tile) {
        super(gui, x, y, 140, 76, WindowType.SIDE_CONFIG);
        CrystalChildAdder adder = (CrystalChildAdder) (Object) this;
        adder.crystal$addChild(new MachineToggleButton(gui, 10, 8, tile, MachineToggleButton.Kind.AE_OUTPUT));
        adder.crystal$addChild(new MachineToggleButton(gui, 30, 8, tile, MachineToggleButton.Kind.STOCK));
        adder.crystal$addChild(stockButton(gui, 10, 30, "-", CrystalMultiplierMenu.BUTTON_STOCK_STOP_DOWN));
        adder.crystal$addChild(stockButton(gui, 34, 30, "+", CrystalMultiplierMenu.BUTTON_STOCK_STOP_UP));
        adder.crystal$addChild(stockButton(gui, 10, 52, "-", CrystalMultiplierMenu.BUTTON_STOCK_START_DOWN));
        adder.crystal$addChild(stockButton(gui, 34, 52, "+", CrystalMultiplierMenu.BUTTON_STOCK_START_UP));
    }

    private static MekanismButton stockButton(IGuiWrapper gui, int x, int y, String label, int buttonId) {
        return new MekanismButton(gui, x, y, 18, 18, Component.literal(label), (element, mouseX, mouseY) -> {
            click(buttonId);
            return true;
        });
    }

    private static void click(int id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.gameMode != null
                && minecraft.player.containerMenu instanceof CrystalMultiplierMenu menu) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }
}
