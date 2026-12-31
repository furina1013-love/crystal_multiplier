#!/usr/bin/env python3
"""2.0.16: delete the per-machine stock (inventory threshold) start/stop feature.

Idempotent: every step is skipped when the anchor is already gone, so it can be re-run on both
source trees. Removes the fields, the getters/setters, the hysteresis gate, the save/load/tracker
entries, the four menu buttons and their step helper, the GUI window button, the STOCK kind of
MachineToggleButton, the side-config button, StockWindow itself and every "stock" lang key.
"""
import io
import json
import os

TREES = ("", "versions/1.21.1/")
SRC = "src/main/java/cn/furina/crystalmultiplier/"
RES = "src/main/resources/assets/crystal_multiplier/lang/"

FIELDS = """    /** Per-machine stock control: stop crafting at or above {@code stockStopThreshold}. */
    private boolean stockStopEnabled = true;
    private int stockStopThreshold = 1000;
    /** Per-machine stock control: only start crafting at or below {@code stockStartThreshold}. */
    private boolean stockStartEnabled = true;
    private int stockStartThreshold = 500;
    /** Runtime hysteresis state: true while the stock control holds the machine paused. */
    private boolean stockPaused;
"""

METHODS = (
    """    public boolean isStockStopEnabled() {
        return this.stockStopEnabled;
    }

""",
    """    public void setStockStopEnabled(boolean enabled) {
        if (this.stockStopEnabled != enabled) {
            this.stockStopEnabled = enabled;
            this.markForSave();
        }
    }

""",
    """    public int getStockStopThreshold() {
        return this.stockStopThreshold;
    }

""",
    """    public void setStockStopThreshold(int threshold) {
        int clamped = Math.max(1, threshold);
        if (this.stockStopThreshold != clamped) {
            this.stockStopThreshold = clamped;
            this.markForSave();
        }
    }

""",
    """    public boolean isStockStartEnabled() {
        return this.stockStartEnabled;
    }

""",
    """    public void setStockStartEnabled(boolean enabled) {
        if (this.stockStartEnabled != enabled) {
            this.stockStartEnabled = enabled;
            this.markForSave();
        }
    }

""",
    """    public int getStockStartThreshold() {
        return this.stockStartThreshold;
    }

""",
    """    public void setStockStartThreshold(int threshold) {
        int clamped = Math.max(0, threshold);
        if (this.stockStartThreshold != clamped) {
            this.stockStartThreshold = clamped;
            this.markForSave();
        }
    }

""",
)

SAVE_BLOCKS = (
    """        tag.putBoolean("StockStop", this.stockStopEnabled);
        tag.putInt("StockStopThreshold", this.stockStopThreshold);
        tag.putBoolean("StockStart", this.stockStartEnabled);
        tag.putInt("StockStartThreshold", this.stockStartThreshold);
""",
    """        this.stockStopEnabled = tag.getBoolean("StockStop");
        this.stockStopThreshold = Math.max(1, tag.getInt("StockStopThreshold"));
        this.stockStartEnabled = tag.getBoolean("StockStart");
        this.stockStartThreshold = Math.max(0, tag.getInt("StockStartThreshold"));
""",
    """        container.track(SyncableBoolean.create(() -> this.stockStopEnabled, value -> this.stockStopEnabled = value));
        container.track(SyncableInt.create(() -> this.stockStopThreshold, value -> this.stockStopThreshold = value));
        container.track(SyncableBoolean.create(() -> this.stockStartEnabled, value -> this.stockStartEnabled = value));
        container.track(SyncableInt.create(() -> this.stockStartThreshold, value -> this.stockStartThreshold = value));
""",
)


def load(path):
    return io.open(path, encoding="utf-8").read()


def save(path, text):
    io.open(path, "w", encoding="utf-8").write(text)


def strip_between(path, start_marker, end_marker):
    s = load(path)
    if start_marker not in s or end_marker not in s:
        return
    start = s.index(start_marker)
    end = s.index(end_marker, start)
    save(path, s[:start] + s[end:])


def drop(path, block):
    s = load(path)
    if block in s:
        save(path, s.replace(block, "", 1))
        return True
    return False


for tree in TREES:
    base = tree + SRC
    be = base + "content/CrystalMultiplierBlockEntity.java"
    drop(be, FIELDS)
    for method in METHODS:
        drop(be, method)

    # the doc comment and the gate method are separated by the AE facade methods
    strip_between(be, "    /**\n     * The per-machine stock gate.",
                  "    /** Interface surface for the AE2 output facade")
    strip_between(be, "    private boolean stockGateAllows(ItemStack result) {",
                  "    private boolean canAccept(")
    drop(be, """        if (!stockGateAllows(result)) {
            return false;
        }
""")
    for block in SAVE_BLOCKS:
        while block in load(be):
            save(be, load(be).replace(block, "", 1))

    menu = base + "menu/CrystalMultiplierMenu.java"
    drop(menu, """    public static final int BUTTON_TOGGLE_STOCK_STOP = 2;
    public static final int BUTTON_STOCK_STOP_UP = 3;
    public static final int BUTTON_STOCK_STOP_DOWN = 4;
    public static final int BUTTON_STOCK_START_UP = 5;
    public static final int BUTTON_STOCK_START_DOWN = 6;
""")
    strip_between(menu, "        if (id == BUTTON_TOGGLE_STOCK_STOP) {",
                  "        return super.clickMenuButton(player, id);")
    drop(menu, """    /** +-step for the stock thresholds: 100 below 1000, then 500 per click, then 1000. */
    private static int step() {
        return 100;
    }

""")

    screen = base + "client/CrystalMultiplierScreen.java"
    s = load(screen)
    if "StockWindow" in s:
        start = s.index("        this.addRenderableWidget(new mekanism.client.gui.element.button.MekanismButton(this, 6, 62")
        end = s.index('stock_window"))));', start) + len('stock_window"))));') + 1
        save(screen, s[:start] + s[end:])

    toggle = base + "client/gui/MachineToggleButton.java"
    drop(toggle, """        AE_OUTPUT("crystal_multiplier.gui.ae_output"),
        STOCK("crystal_multiplier.gui.stock_control");""")
    drop(toggle, """            case AE_OUTPUT -> tile.isAeOutputEnabled();
            case STOCK -> tile.isStockStopEnabled();""")
    drop(toggle, """                case AE_OUTPUT -> CrystalMultiplierMenu.BUTTON_TOGGLE_AE_OUTPUT;
                case STOCK -> CrystalMultiplierMenu.BUTTON_TOGGLE_STOCK_STOP;""")
    s = load(toggle)
    if "AE_OUTPUT(" in s and "STOCK(" not in s and "AE_OUTPUT(\"crystal_multiplier.gui.ae_output\")," in s:
        save(toggle, s.replace("AE_OUTPUT(\"crystal_multiplier.gui.ae_output\"),",
                               "AE_OUTPUT(\"crystal_multiplier.gui.ae_output\");", 1))
    s = load(toggle)
    if "            case AE_OUTPUT -> tile.isAeOutputEnabled();" in s and "STOCK" not in s:
        pass
    s = load(toggle)
    if "                case AE_OUTPUT -> CrystalMultiplierMenu.BUTTON_TOGGLE_AE_OUTPUT;" in s and "STOCK" not in s:
        pass
    s = load(toggle)
    if "state. Two switches exist - AE output and the stock control." in s:
        save(toggle, s.replace("state. Two switches exist - AE output and the stock control.",
                               "state. Clicks go through the vanilla", 1))

    mixin = base + "mixin/GuiSideConfigurationMixin.java"
    drop(mixin, """            ((CrystalChildAdder) (Object) this).crystal$addChild(
                    new MachineToggleButton(gui, 136, 42, machine, MachineToggleButton.Kind.STOCK));
""")
    s = load(mixin)
    if "stock stop / stock start" in s:
        save(mixin, s.replace("(AE output / stock stop / stock start)", "(AE output)", 1))

    window = base + "client/gui/StockWindow.java"
    if os.path.exists(window):
        os.remove(window)
        print("deleted", window)

    for lang in (tree + RES + "zh_cn.json", tree + RES + "en_us.json"):
        text = load(lang)
        lines = text.split("\n")
        kept = [line for line in lines if "stock" not in line.lower()]
        if len(kept) != len(lines):
            for i in range(len(kept) - 1, -1, -1):
                if kept[i].strip().startswith('"'):
                    kept[i] = kept[i].rstrip()
                    if kept[i].endswith(","):
                        kept[i] = kept[i][:-1]
                    break
            out = "\n".join(kept)
            json.loads(out)
            save(lang, out)
            print("cleaned", lang)
print("done")
