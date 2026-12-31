package cn.furina.crystalmultiplier.client.screen;

import cn.furina.crystalmultiplier.machine.crafter.CraftingMachineBlockEntity;
import cn.furina.crystalmultiplier.machine.crafter.CraftingMachineMenu;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.slot.SlotType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

/**
 * GUI of the crafting machine, laid out like Mekanism's Formulaic Assemblicator: the 3x3 grid
 * sits where the assemblicator's grid sits, the output slot is the same large slot, and the arrow
 * between them is the same tall arrow. Only the two buttons on the left are ours.
 */
public class CraftingMachineScreen extends GuiConfigurableTile<CraftingMachineBlockEntity, CraftingMachineMenu> {

    public CraftingMachineScreen(CraftingMachineMenu container, Inventory inv, Component title) {
        super(container, inv, title);
        this.inventoryLabelY = 75;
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
        // Same slot frames as the assemblicator (large output slot at 115,16; grid slots are placed
        // by the tile at 26,17 with an 18 px pitch).
        this.addRenderableWidget(new GuiSlot(SlotType.OUTPUT_LARGE, this, 115, 16));
        this.addRenderableWidget(new GuiProgress(this.tile::getCraftProgress, ProgressType.TALL_RIGHT, this, 86, 43));

        this.addRenderableWidget(new LockButton(this, 6, 22, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_TOGGLE_LOCK)));
        this.addRenderableWidget(new LimitButton(this, 6, 42, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_CYCLE_SLOT_LIMIT)));
        this.addRenderableWidget(new AutoInputButton(this, 6, 62, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_TOGGLE_AUTO_INPUT)));
    }

    /** Vanilla container button packet, exactly like the AE output switch of the other machines. */
    private static void sendButton(int id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.gameMode != null
                && minecraft.player.containerMenu instanceof CraftingMachineMenu menu) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void drawForegroundText(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY) {
        this.renderTitleText(guiGraphics);
        this.drawString(guiGraphics, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, this.titleTextColor());
        super.drawForegroundText(guiGraphics, mouseX, mouseY);
    }

    /** "锁" / "解": the recipe lock switch. */
    private static final class LockButton extends MekanismButton {
        private final CraftingMachineBlockEntity tile;

        LockButton(IGuiWrapper gui, int x, int y, CraftingMachineBlockEntity tile, Runnable onClick) {
            super(gui, x, y, 18, 18, Component.empty(), onClick,
                    (element, graphics, mouseX, mouseY) -> element.displayTooltips(graphics, mouseX, mouseY,
                            Component.translatable(tile.isRecipeLocked()
                                    ? "crystal_multiplier.gui.crafting_lock.tooltip.locked"
                                    : "crystal_multiplier.gui.crafting_lock.tooltip.unlocked")));
            this.tile = tile;
        }

        @Override
        public Component getMessage() {
            return Component.translatable(this.tile.isRecipeLocked()
                    ? "crystal_multiplier.gui.crafting_lock.locked"
                    : "crystal_multiplier.gui.crafting_lock.unlocked");
        }
    }

    /** Auto input switch: pulls recipe ingredients from adjacent containers into the grid. */
    private static final class AutoInputButton extends MekanismButton {
        private final CraftingMachineBlockEntity tile;

        AutoInputButton(IGuiWrapper gui, int x, int y, CraftingMachineBlockEntity tile, Runnable onClick) {
            super(gui, x, y, 18, 18, Component.empty(), onClick,
                    (element, graphics, mouseX, mouseY) -> element.displayTooltips(graphics, mouseX, mouseY,
                            Component.translatable(tile.isAutoInput()
                                    ? "crystal_multiplier.gui.crafting_auto.tooltip.on"
                                    : "crystal_multiplier.gui.crafting_auto.tooltip.off")));
            this.tile = tile;
        }

        @Override
        public Component getMessage() {
            return Component.translatable(this.tile.isAutoInput()
                    ? "crystal_multiplier.gui.crafting_auto.on"
                    : "crystal_multiplier.gui.crafting_auto.off");
        }
    }

    /** Shows the current grid limit (1 / 4 / 16 / 64) and cycles it on click. */
    private static final class LimitButton extends MekanismButton {
        private final CraftingMachineBlockEntity tile;

        LimitButton(IGuiWrapper gui, int x, int y, CraftingMachineBlockEntity tile, Runnable onClick) {
            super(gui, x, y, 18, 18, Component.empty(), onClick,
                    (element, graphics, mouseX, mouseY) -> element.displayTooltips(graphics, mouseX, mouseY,
                            Component.translatable("crystal_multiplier.gui.crafting_limit.tooltip",
                                    Component.literal(String.valueOf(tile.getSlotLimit())))));
            this.tile = tile;
        }

        @Override
        public Component getMessage() {
            return Component.literal(String.valueOf(this.tile.getSlotLimit()));
        }
    }
}
