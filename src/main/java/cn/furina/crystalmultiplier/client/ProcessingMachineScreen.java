package cn.furina.crystalmultiplier.client;

import cn.furina.crystalmultiplier.content.CrystalTier;
import cn.furina.crystalmultiplier.content.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.content.ProcessingSlot;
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

/**
 * Mekanism's own machine GUI: the background, upgrade window, side configuration, energy tab and
 * redstone tab all come from {@link GuiConfigurableTile}. Only the progress arrow, the power bar
 * and the real stored counts are added here.
 */
public class ProcessingMachineScreen extends GuiConfigurableTile<ProcessingMachineBlockEntity, ProcessingMachineMenu> {

    public ProcessingMachineScreen(ProcessingMachineMenu container, Inventory inventory, Component title) {
        super(container, inventory, title);
        this.dynamicSlots = true;
        // Nine columns do not fit in 176 pixels; Mekanism widens the ultimate factory the same way.
        this.imageWidth = ProcessingMachineBlockEntity.guiWidth(this.tile.getTier());
        this.imageHeight = 166;
        this.titleLabelY = 4;
        // Same label row as Mekanism's factories: the output row ends at y=75.
        this.inventoryLabelY = 75;
        if (this.tile.getTier() == CrystalTier.ULTIMATE) {
            this.inventoryLabelX = 26;
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        super.m_7286_(guiGraphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        this.addRenderableWidget(new GuiVerticalPowerBar(this, this.tile.getEnergyContainer(), this.imageWidth - 12, 15));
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
    protected void drawForegroundText(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // renderTitleText already draws the centered title; drawing this.title again would duplicate it.
        this.renderTitleText(guiGraphics);
        this.drawString(guiGraphics, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, this.titleTextColor());
        super.drawForegroundText(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        super.renderLabels(guiGraphics, mouseX, mouseY);
        List<ProcessingSlot> machineSlots = this.menu.getMachineSlots();
        int start = this.menu.getMachineSlotStart();
        for (int i = 0; i < machineSlots.size(); i++) {
            ProcessingSlot machineSlot = machineSlots.get(i);
            int stored = machineSlot.getStoredCount();
            int visible = machineSlot.getStack().getCount();
            if (stored > visible && visible > 0) {
                String text = Integer.toString(stored);
                Slot slot = this.menu.slots.get(start + i);
                guiGraphics.drawString(this.font, text, slot.x + 17 - this.font.width(text), slot.y + 9, 0xFFFFFF, true);
            }
        }
    }

    @Override
    protected java.util.List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> tooltip = super.getTooltipFromContainerItem(stack);
        Slot hovered = this.hoveredSlot;
        if (hovered != null) {
            int machineIndex = this.menu.slots.indexOf(hovered) - this.menu.getMachineSlotStart();
            if (machineIndex >= 0 && machineIndex < this.menu.getMachineSlots().size()) {
                int stored = this.menu.getStoredCount(machineIndex);
                int capacity = this.menu.getSlotCapacity(machineIndex);
                String key = machineIndex < this.menu.getMachineSlots().size() / 2
                        ? "gui.crystal_multiplier.processing_input_stored"
                        : "gui.crystal_multiplier.stored";
                tooltip.add(Component.translatable(key, stored, capacity).withStyle(ChatFormatting.GRAY));
            }
        }
        return tooltip;
    }
}
