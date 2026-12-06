package cn.furina.crystalmultiplier.client;

import cn.furina.crystalmultiplier.content.CrystalTier;
import cn.furina.crystalmultiplier.content.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.menu.ProcessingMachineMenu;
import java.util.List;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * Mekanism's own machine GUI: the background, upgrade window, side configuration, energy tab and
 * redstone tab all come from {@link GuiConfigurableTile}. Only the progress arrow, the power bar
 * and the real stored counts are added here.
 */
public class ProcessingMachineScreen extends GuiConfigurableTile<ProcessingMachineBlockEntity, ProcessingMachineMenu> {

    public ProcessingMachineScreen(ProcessingMachineMenu container, Inventory inventory, Component title) {
        super(container, inventory, title);
        // Slots are placed by the tile (input left, output right), so keep Mekanism's dynamic slot
        // placement instead of the fixed slot table.
        this.dynamicSlots = true;
        // Same geometry as the crystal multiplier GUI: Mekanism's default texture is 176x166 and
        // the title sits at y=4.
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.titleLabelY = 4;
        // Same label row as Mekanism's factories: the output row ends at y=75.
        this.inventoryLabelY = 75;
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        this.addRenderableWidget(new GuiVerticalPowerBar(this, this.tile.getEnergyContainer(), 164, 15));
        this.addRenderableWidget(new GuiEnergyTab(this, this.tile.getEnergyContainer(), this.tile::getActive));
        // One progress arrow per column, in exactly the spot Mekanism's own factory puts it.
        for (int i = 0; i < this.tile.getColumnCount(); i++) {
            int column = i;
            this.addRenderableWidget(new GuiProgress(() -> this.tile.getScaledProgress(column), ProgressType.DOWN, this,
                    ProcessingMachineBlockEntity.progressX(this.tile.getTier(), column),
                    ProcessingMachineBlockEntity.PROGRESS_Y));
        }
    }

    @Override
    protected void drawForegroundText(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Title and "Inventory" label exactly like Mekanism's own machine GUIs do it.
        this.renderTitleText(guiGraphics);
        this.renderInventoryText(guiGraphics);
        super.drawForegroundText(guiGraphics, mouseX, mouseY);
    }

}
