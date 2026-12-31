package cn.furina.crystalmultiplier.client.screen;

import cn.furina.crystalmultiplier.machine.processor.ProcessingLayout;

import cn.furina.crystalmultiplier.machine.common.CrystalTier;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineMenu;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

/**
 * GUI of the processing machine, copied from Mekanism's own {@code GuiFactory}.
 *
 * <p>There is deliberately no custom layout here: the window size, the inventory label row, the
 * ultimate widening, the power bar and the per column progress arrows use exactly the numbers
 * Mekanism's factory GUI uses, so a column of this machine looks like the machine it imitates.
 * The only thing left out is the factory sorting tab, which needs a {@code TileEntityFactory}.</p>
 */
public class ProcessingMachineScreen extends GuiConfigurableTile<ProcessingMachineBlockEntity, ProcessingMachineMenu> {

    public ProcessingMachineScreen(ProcessingMachineMenu container, Inventory inv, Component title) {
        super(container, inv, title);
        // GuiFactory: plain factories put the inventory label at 75, the ultimate tier is 34 px wider.
        this.inventoryLabelY = 75;
        if (this.tile.getTier() == CrystalTier.ULTIMATE) {
            this.imageWidth += 34;
            this.inventoryLabelX = 26;
        }
        this.titleLabelY = 4;
        this.dynamicSlots = true;
    }

    /** Glue only: Mekanism's background renderer lives under the SRG name in the 1.20.1 jar. */
    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        super.m_7286_(guiGraphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        // Same bar, same place and same height as GuiFactory (which uses 52 for plain factories).
        this.addRenderableWidget(new GuiVerticalPowerBar(this, this.tile.getEnergyContainer(), this.imageWidth - 12, 16, 52));
        this.addRenderableWidget(new GuiEnergyTab(this, this.tile.getEnergyContainer(), this.tile::getActive));
        int baseX = ProcessingLayout.baseX(this.tile.getTier());
        int baseXMult = ProcessingLayout.baseXMult(this.tile.getTier());
        for (int i = 0; i < this.tile.getColumnCount(); i++) {
            int column = i;
            this.addRenderableWidget(new GuiProgress(() -> this.tile.getScaledProgress(column), ProgressType.DOWN, this,
                    4 + baseX + i * baseXMult, ProcessingLayout.PROGRESS_Y));
        }
    }

    @Override
    protected void drawForegroundText(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        this.renderTitleText(guiGraphics);
        this.drawString(guiGraphics, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, this.titleTextColor());
        super.drawForegroundText(guiGraphics, mouseX, mouseY);
    }
}
