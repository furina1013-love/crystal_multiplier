package cn.furina.crystalmultiplier.client.gui;

import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * A small per-machine switch in the side configuration window of the crystal multiplier.
 *
 * <p>No text is drawn on the button itself: hovering it explains the function and the current
 * state. Two switches exist - AE output and the stock control. Clicks go through the vanilla
 * container button packet, so no custom network channel is needed.</p>
 */
public class MachineToggleButton extends MekanismButton {

    /** Which switch this button controls. */
    public enum Kind {
        AE_OUTPUT("crystal_multiplier.gui.ae_output"),
        STOCK("crystal_multiplier.gui.stock_control");

        public final String tooltipKey;

        Kind(String tooltipKey) {
            this.tooltipKey = tooltipKey;
        }
    }

    private final CrystalMultiplierBlockEntity tile;
    private final Kind kind;
    private boolean lastState;

    public MachineToggleButton(IGuiWrapper gui, int x, int y, CrystalMultiplierBlockEntity tile, Kind kind) {
        super(gui, x, y, 14, 14, Component.empty(), () -> sendToggle(kind),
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
    }

    private static boolean readState(CrystalMultiplierBlockEntity tile, Kind kind) {
        return switch (kind) {
            case AE_OUTPUT -> tile.isAeOutputEnabled();
            case STOCK -> tile.isStockStopEnabled();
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
                case STOCK -> CrystalMultiplierMenu.BUTTON_TOGGLE_STOCK_STOP;
            };
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        boolean state = this.tile != null && readState(this.tile, this.kind);
        this.lastState = state;
    }
}
