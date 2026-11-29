package cn.furina.crystalmultiplier.client.gui;

import cn.furina.crystalmultiplier.content.CrystalMultiplierBlockEntity;
import cn.furina.crystalmultiplier.menu.CrystalMultiplierMenu;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * A small per-machine toggle button shown in the machine's side configuration window (1.21.1 flavour).
 * Created by the side configuration mixin; the state comes from the container trackers, clicks go
 * through the vanilla container button packet, so no custom packets are needed.
 */
public class MachineToggleButton extends MekanismButton {

    public enum Kind {
        AE_OUTPUT("AE"),
        STOCK_STOP("停"),
        STOCK_START("启");

        public final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    private final CrystalMultiplierBlockEntity tile;
    private final Kind kind;
    private boolean lastState;

    public MachineToggleButton(IGuiWrapper gui, int x, int y, CrystalMultiplierBlockEntity tile, Kind kind) {
        super(gui, x, y, 14, 14, Component.literal(kind.label), (element, mouseX, mouseY) -> {
            sendToggle(kind);
            return true;
        });
        this.tile = tile;
        this.kind = kind;
        this.lastState = readState(tile, kind);
        this.setTooltip(this.stateKey());
        this.updateLabel();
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

    private mekanism.api.text.ILangEntry stateKey() {
        boolean on = this.tile != null && readState(this.tile, this.kind);
        String key = on ? "crystal_multiplier.gui.stock_toggle.on" : "crystal_multiplier.gui.stock_toggle.off";
        return () -> key;
    }

    @Override
    public void tick() {
        super.tick();
        boolean state = this.tile != null && readState(this.tile, this.kind);
        if (state != this.lastState) {
            this.lastState = state;
            this.updateLabel();
        }
    }

    private void updateLabel() {
        boolean on = readState(this.tile, this.kind);
        this.setMessage(Component.literal(on ? this.kind.label + "+" : this.kind.label));
    }
}
