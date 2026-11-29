package cn.furina.crystalmultiplier.client.gui;

import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A small per-machine toggle button shown in the machine's side configuration window.
 *
 * <p>Instances are created by {@code GuiSideConfigurationMixin}: the "AE" switch (AE output),
 * the "停" switch (stock stop) and the "启" switch (stock start). The current state is synced
 * through Mekanism's container trackers; clicks go through the vanilla container button packet
 * ({@code BUTTON_TOGGLE_*} ids in {@link CrystalMultiplierMenu}), so no custom packets are needed.</p>
 */
public class MachineToggleButton extends MekanismButton {

    /** Which switch this button controls. */
    public enum Kind {
        AE_OUTPUT("AE", "crystal_multiplier.gui.ae_output"),
        STOCK_STOP("停", "crystal_multiplier.gui.stock_stop"),
        STOCK_START("启", "crystal_multiplier.gui.stock_start");

        public final String label;
        public final String tooltipKey;

        Kind(String label, String tooltipKey) {
            this.label = label;
            this.tooltipKey = tooltipKey;
        }
    }

    private final CrystalMultiplierBlockEntity tile;
    private final Kind kind;
    private boolean lastState;

    public MachineToggleButton(IGuiWrapper gui, int x, int y, CrystalMultiplierBlockEntity tile, Kind kind) {
        super(gui, x, y, 14, 14, Component.literal(kind.label), () -> sendToggle(kind),
                (element, graphics, mouseX, mouseY) -> {
                    boolean on = readState(tile, kind);
                    element.displayTooltips(graphics, mouseX, mouseY,
                            Component.translatable(kind.tooltipKey,
                                    Component.translatable(on ? "options.on" : "options.off")
                                            .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
                });
        this.tile = tile;
        this.kind = kind;
        this.lastState = readState(tile, kind);
        updateLabel();
    }

    private static boolean readState(CrystalMultiplierBlockEntity tile, Kind kind) {
        return switch (kind) {
            case AE_OUTPUT -> tile.isAeOutputEnabled();
            case STOCK_STOP -> tile.isStockStopEnabled();
            case STOCK_START -> tile.isStockStartEnabled();
        };
    }

    private static void sendToggle(Kind kind) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gameMode == null) {
            return;
        }
        if (minecraft.player.containerMenu instanceof CrystalMultiplierMenu menu) {
            int id = switch (kind) {
                case AE_OUTPUT -> CrystalMultiplierMenu.BUTTON_TOGGLE_AE_OUTPUT;
                case STOCK_STOP -> CrystalMultiplierMenu.BUTTON_TOGGLE_STOCK_STOP;
                case STOCK_START -> CrystalMultiplierMenu.BUTTON_TOGGLE_STOCK_START;
            };
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        boolean state = this.tile != null && readState(this.tile, this.kind);
        if (state != this.lastState) {
            this.lastState = state;
            updateLabel();
        }
    }

    private void updateLabel() {
        boolean on = readState(this.tile, this.kind);
        this.setMessage(Component.literal(on ? this.kind.label + "+" : this.kind.label));
    }
}
