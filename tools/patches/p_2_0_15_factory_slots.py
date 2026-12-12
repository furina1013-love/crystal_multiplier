#!/usr/bin/env python3
"""2.0.15 (part 1, 1.20.1 tree): per-column slots like a Mekanism factory.

- no more even distribution of the input slots (each column owns its slot)
- speed and energy upgrade cards now change ticks, energy per tick and buffer
- redstone state is refreshed every tick before the columns run
- the ultimate tier gets Mekanism's real width (210) and 19 px column pitch
"""
import io
import re

PATH = "src/main/java/cn/furina/crystalmultiplier/content/ProcessingMachineBlockEntity.java"
src = io.open(PATH, encoding="utf-8").read()

def cut(text, start_marker, end_marker):
    start = text.index(start_marker)
    end = text.index(end_marker, start)
    return text[:start] + text[end:]

# 1. drop the distribution state and helpers
src = cut(src,
          "    /** Set when a player or a pipe put something into an input slot; the split runs next tick. */",
          "    /**\n     * Input filter, exactly like a Mekanism factory")
src = cut(src,
          "    /**\n     * Splits every input item evenly over the columns",
          "    @Override\n    protected IInventorySlotHolder getInitialInventory")

# 2. slots no longer notify a sorter
src = src.replace("this::canInsertInput, this::markSortPending, listener",
                  "this::canInsertInput, null, listener")

# 3. the ultimate tier matches Mekanism's own factory geometry
src = src.replace("            // nine columns at 19 px would end at x=195 and spill out of the 176 px window\n            case ULTIMATE -> 16;",
                  "            case ULTIMATE -> 19;")
src = src.replace("""    /** GUI width: the standard Mekanism machine window; the column pitch is tuned to fit. */
    public static int guiWidth(CrystalTier tier) {
        return 176;
    }""",
                  """    /** GUI width: Mekanism widens the ultimate factory by 34 px, and nine columns need it. */
    public static int guiWidth(CrystalTier tier) {
        return tier == CrystalTier.ULTIMATE ? 210 : 176;
    }""")

# 4. redstone refresh + upgrade cards in the tick loop
src = src.replace("""        if (this.configComponent == null) {
            this.setupComponents();
        }
        // Cheap and idempotent; see sortInputs(). Running it unconditionally makes the split work
        // for every insertion path instead of only the ones that fire a hook.
        this.sortInputs();
        boolean canFunction = MekanismUtils.canFunction(this);""",
                  """        if (this.configComponent == null) {
            this.setupComponents();
        }
        // The redstone flag is normally refreshed from BlockTile#neighborChanged; doing it here too
        // means a machine that was loaded with a signal already applied still sees it on tick one.
        this.updatePower();
        this.refreshEnergyUpgrades();
        boolean canFunction = MekanismUtils.canFunction(this);""")

# 5. upgrade aware column tick
src = src.replace("""        this.ticksRequired[column] = Math.max(1, (int) Math.round(recipe.getTicks() / this.getTier().getSpeedMultiplier()));
        this.energyPerTick[column] = recipe.getEnergyPerTick();""",
                  """        int speed = this.speedUpgrades();
        int baseTicks = Math.max(1, (int) Math.round(recipe.getTicks() / this.getTier().getSpeedMultiplier()));
        // Each speed card halves the work time and doubles the draw, like Mekanism's own machines:
        // the batch still costs the same total energy, it just finishes sooner.
        this.ticksRequired[column] = Math.max(1, baseTicks >> speed);
        long draw = (long) recipe.getEnergyPerTick() << speed;
        this.energyPerTick[column] = (int) Math.min(Integer.MAX_VALUE, draw);""")

# 6. helpers
src = src.replace("""    /** How many parallel columns this machine has (3/5/7/9 by tier). */""",
                  """    /** Installed speed cards, capped so the shift above cannot overflow. */
    private int speedUpgrades() {
        return this.supportsUpgrades() ? Math.min(8, this.getComponent().getUpgrades(Upgrade.SPEED)) : 0;
    }

    /** Last energy card count we applied, so the buffer is only recalculated when it changes. */
    private int lastEnergyUpgrades = -1;

    /** Energy cards raise the buffer and the input rate; Mekanism does the maths for us. */
    private void refreshEnergyUpgrades() {
        if (!this.supportsUpgrades() || this.energyContainer == null) {
            return;
        }
        int energy = this.getComponent().getUpgrades(Upgrade.ENERGY);
        if (energy != this.lastEnergyUpgrades) {
            this.lastEnergyUpgrades = energy;
            this.energyContainer.updateMaxEnergy();
            this.energyContainer.updateEnergyPerTick();
        }
    }

    /** How many parallel columns this machine has (3/5/7/9 by tier). */""")

# 7. imports
src = src.replace("import mekanism.api.Action;", "import mekanism.api.Action;\nimport mekanism.api.Upgrade;")

io.open(PATH, "w", encoding="utf-8").write(src)
print("patched", PATH)
