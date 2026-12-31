import io

ROOT = "/root/java-mod-dev/crystal_multiplier/"

def rw(path, fn):
    full = ROOT + path
    s = io.open(full, encoding="utf-8").read()
    out = fn(s)
    io.open(full, "w", encoding="utf-8").write(out)

# ---------- 1.21.1 crafting menu + screen ----------
def patch_menu_1211(s):
    s = s.replace("""    public static final int BUTTON_TOGGLE_LOCK = 1;
    public static final int BUTTON_CYCLE_SLOT_LIMIT = 2;
""", """    public static final int BUTTON_TOGGLE_LOCK = 1;
    public static final int BUTTON_CYCLE_SLOT_LIMIT = 2;
    public static final int BUTTON_TOGGLE_AUTO_INPUT = 3;
""")
    if "BUTTON_TOGGLE_AUTO_INPUT" in s and "setAutoInput" not in s:
        s = s.replace("""        if (id == BUTTON_CYCLE_SLOT_LIMIT) {
            this.tile.cycleSlotLimit();
            return true;
        }
""", """        if (id == BUTTON_CYCLE_SLOT_LIMIT) {
            this.tile.cycleSlotLimit();
            return true;
        }
        if (id == BUTTON_TOGGLE_AUTO_INPUT) {
            this.tile.setAutoInput(!this.tile.isAutoInput());
            return true;
        }
""")
    return s

rw("versions/1.21.1/src/main/java/cn/furina/crystalmultiplier/menu/CraftingMachineMenu.java", patch_menu_1211)

def patch_screen_1211(s):
    s = s.replace("""        this.addRenderableWidget(new LockButton(this, 6, 44, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_TOGGLE_LOCK)));
        this.addRenderableWidget(new LimitButton(this, 6, 64, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_CYCLE_SLOT_LIMIT)));""",
"""        this.addRenderableWidget(new LockButton(this, 6, 22, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_TOGGLE_LOCK)));
        this.addRenderableWidget(new LimitButton(this, 6, 42, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_CYCLE_SLOT_LIMIT)));
        this.addRenderableWidget(new AutoInputButton(this, 6, 62, this.tile,
                () -> sendButton(CraftingMachineMenu.BUTTON_TOGGLE_AUTO_INPUT)));""")
    if "class AutoInputButton" not in s:
        marker = "    /** Shows the current grid limit (1 / 4 / 16 / 64) and cycles it on click. */"
        add = """    /** Auto input switch: pulls recipe ingredients from adjacent containers into the grid. */
    private static final class AutoInputButton extends MekanismButton {
        private final CraftingMachineBlockEntity tile;

        AutoInputButton(IGuiWrapper gui, int x, int y, CraftingMachineBlockEntity tile, Runnable onClick) {
            super(gui, x, y, 18, 18, Component.empty(),
                    (element, mouseX, mouseY) -> {
                        onClick.run();
                        return true;
                    });
            this.tile = tile;
            this.setTooltip(TooltipUtils.create(Component.translatable(tile.isAutoInput()
                    ? "crystal_multiplier.gui.crafting_auto.tooltip.on"
                    : "crystal_multiplier.gui.crafting_auto.tooltip.off")));
        }

        @Override
        public Component getMessage() {
            return Component.translatable(this.tile.isAutoInput()
                    ? "crystal_multiplier.gui.crafting_auto.on"
                    : "crystal_multiplier.gui.crafting_auto.off");
        }
    }

"""
        s = s.replace(marker, add + marker, 1)
    return s

rw("versions/1.21.1/src/main/java/cn/furina/crystalmultiplier/client/CraftingMachineScreen.java", patch_screen_1211)

# ---------- 1.21.1 processing machine: default sides + recipe memo ----------
MEMO_FIELDS = """
    /** Per column recipe memo: the last input stack and the recipe it resolved to. */
    private final ItemStack[] recipeMemoStack = new ItemStack[MAX_COLUMNS];
    private final ProcessingRecipe[] recipeMemoRecipe = new ProcessingRecipe[MAX_COLUMNS];
    /** The RecipeManager instance the memo was built against; a datapack reload replaces it. */
    private net.minecraft.world.item.crafting.RecipeManager recipeMemoManager;

    /**
     * Per column recipe lookup memo. Scanning every recipe for every column every tick is what
     * makes a wall of full machines eat server ticks: the recipe only depends on the input stack,
     * so the hit is remembered until the stack changes or the recipe manager is replaced.
     */
    @Nullable
    private ProcessingRecipe findRecipeMemoized(int column, ItemStack input) {
        net.minecraft.world.item.crafting.RecipeManager manager = this.level.getRecipeManager();
        if (manager != this.recipeMemoManager) {
            this.recipeMemoManager = manager;
            java.util.Arrays.fill(this.recipeMemoStack, null);
            java.util.Arrays.fill(this.recipeMemoRecipe, null);
        }
        ItemStack memoStack = this.recipeMemoStack[column];
        if (memoStack != null && ItemStack.%s(memoStack, input)) {
            return this.recipeMemoRecipe[column];
        }
        ProcessingRecipe recipe = this.findRecipe(input);
        this.recipeMemoStack[column] = input.isEmpty() ? ItemStack.EMPTY : input.copyWithCount(1);
        this.recipeMemoRecipe[column] = recipe;
        return recipe;
    }
"""

def patch_processing(s, same, memo_anchor):
    s = s.replace(
        "        ProcessingRecipe recipe = canFunction ? this.findRecipe(input.getStack()) : null;",
        "        ProcessingRecipe recipe = canFunction ? this.findRecipeMemoized(column, input.getStack()) : null;")
    if "findRecipeMemoized(int column" not in s:
        addition = MEMO_FIELDS % same
        s = s.replace(memo_anchor, addition + "\n" + memo_anchor, 1)
    return s

PROC_1201 = "src/main/java/cn/furina/crystalmultiplier/content/ProcessingMachineBlockEntity.java"
PROC_1211 = "versions/1.21.1/src/main/java/cn/furina/crystalmultiplier/content/ProcessingMachineBlockEntity.java"

ANCHOR_1201 = """    /** How many parallel columns this machine has (3/5/7/9 by tier). */"""
ANCHOR_1211 = """    /** Installed speed cards, capped so the shift above cannot overflow. */"""

rw(PROC_1201, lambda s: patch_processing(s, "isSameItemSameTags", ANCHOR_1201))
rw(PROC_1211, lambda s: patch_processing(s, "isSameItemSameComponents", ANCHOR_1211))

def patch_proc_1211_sides(s):
    old = """            this.configComponent.setupItemIOConfig(new ArrayList<>(this.getInputSlots()),
                    new ArrayList<>(this.getOutputSlots()), this.energySlot, false);
            this.itemConfigReady = true;
        }
        if (!this.energyConfigReady && this.energyContainer != null) {
            this.configComponent.setupInputConfig(TransmissionType.ENERGY, this.energyContainer);
            this.energyConfigReady = true;
        }
"""
    new = """            this.configComponent.setupItemIOConfig(new ArrayList<>(this.getInputSlots()),
                    new ArrayList<>(this.getOutputSlots()), this.energySlot, false);
            this.itemConfigReady = true;
        }
        if (!this.energyConfigReady && this.energyContainer != null) {
            this.configComponent.setupInputConfig(TransmissionType.ENERGY, this.energyContainer);
            this.energyConfigReady = true;
        }
        if (!this.sidesInitialized && this.itemConfigReady && this.energyConfigReady) {
            this.applyDefaultSides();
            this.sidesInitialized = true;
        }
"""
    if old in s and "applyDefaultSides" not in s:
        s = s.replace(old, new, 1)
        method = """
    /** Set once the default sides have been written into an empty side configuration. */
    private boolean sidesInitialized;

    /**
     * 1.21.1 moved the default side layout from {@code ConfigInfo#setDefaults} (removed) to the
     * block item's {@code SIDE_CONFIG} data component, which our plain block items do not carry.
     * Without this every side would stay {@code NONE}: no items and no energy could enter from any
     * side. Mirror the 1.20.1 defaults by hand: inputs on every side but the right, output on the
     * right, the item charging slot on the back, energy accepted from every side.
     */
    private void applyDefaultSides() {
        ConfigInfo itemConfig = this.configComponent.getConfig(TransmissionType.ITEM);
        if (itemConfig != null) {
            for (RelativeSide side : RelativeSide.values()) {
                DataType type = side == RelativeSide.RIGHT ? DataType.OUTPUT
                        : side == RelativeSide.BACK ? DataType.ENERGY : DataType.INPUT;
                itemConfig.setDataType(type, side);
            }
        }
        ConfigInfo energyConfig = this.configComponent.getConfig(TransmissionType.ENERGY);
        if (energyConfig != null) {
            for (RelativeSide side : RelativeSide.values()) {
                energyConfig.setDataType(DataType.INPUT, side);
            }
        }
    }
"""
        marker = "    /** Set once the item slot info has really been registered (see {@link #setupComponents()}). */"
        s = s.replace(marker, method + "\n" + marker, 1)
    return s

rw(PROC_1211, patch_proc_1211_sides)

# ---------- tags: pickaxe + needs_iron_tool for every machine in both trees ----------
NEW_BLOCKS = [
    "crystal_multiplier:processing_machine_advanced",
    "crystal_multiplier:processing_machine_elite",
    "crystal_multiplier:processing_machine_ultimate",
    "crystal_multiplier:crafting_machine",
]
for path in ("src/main/resources/data/minecraft/tags/blocks/mineable/pickaxe.json",
             "src/main/resources/data/minecraft/tags/blocks/needs_iron_tool.json",
             "versions/1.21.1/src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json",
             "versions/1.21.1/src/main/resources/data/minecraft/tags/block/needs_iron_tool.json"):
    def patch_tag(s):
        for block in NEW_BLOCKS:
            if block not in s:
                s = s.replace('    "crystal_multiplier:processing_machine"',
                              '    "crystal_multiplier:processing_machine",\n    "%s"' % block, 1)
        return s
    rw(path, patch_tag)

# ---------- lang keys ----------
LANG = {
    "zh_cn": {
        "crystal_multiplier.gui.crafting_auto.on": "自",
        "crystal_multiplier.gui.crafting_auto.off": "停",
        "crystal_multiplier.gui.crafting_auto.tooltip.on": "自动输入：开（从相邻容器把配方所需物品补进合成格）",
        "crystal_multiplier.gui.crafting_auto.tooltip.off": "自动输入：关",
    },
    "en_us": {
        "crystal_multiplier.gui.crafting_auto.on": "A",
        "crystal_multiplier.gui.crafting_auto.off": "-",
        "crystal_multiplier.gui.crafting_auto.tooltip.on": "Auto input: ON (pulls recipe ingredients from adjacent inventories)",
        "crystal_multiplier.gui.crafting_auto.tooltip.off": "Auto input: OFF",
    },
}
import json
for tree in ("", "versions/1.21.1/"):
    for lang, entries in LANG.items():
        path = ROOT + tree + "src/main/resources/assets/crystal_multiplier/lang/%s.json" % lang
        data = json.loads(io.open(path, encoding="utf-8").read())
        data.update(entries)
        io.open(path, "w", encoding="utf-8").write(json.dumps(data, ensure_ascii=False, indent=2) + "\n")

print("patched")
