package cn.furina.crystalmultiplier.config;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Common (server side) config of the Crystal Multiplier.
 * Everything the user asked to be tunable lives here: how many crystals form one
 * parallel lane, how big the seed slot is and how fast the machines run.
 * There are two "eject every tick" switches: one for this machine (on by default) and
 * one that applies the same rule to every Mekanism machine through {@code EjectorMixin}
 * (off by default). Neither of them changes crafting speed.
 */
public final class CrystalMultiplierConfig {

    /**
     * Base translation key prefix shared with the language files. Forge config screen mods
     * (Configured, Forge Config Screens, ...) read {@code ValueSpec.getTranslationKey()},
     * so every option advertises {@code <prefix>.<section>.<key>} and a matching
     * {@code ...tooltip} key for the description text.
     */
    public static final String LANG_PREFIX = "crystal_multiplier.configuration.machine";

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue CRYSTALS_PER_PARALLEL;
    public static final ForgeConfigSpec.IntValue SEED_SLOT_CAP_CEILING;
    public static final ForgeConfigSpec.IntValue MAX_PARALLEL;
    public static final ForgeConfigSpec.DoubleValue BASE_SPEED_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue BASE_ENERGY_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue MAX_UPGRADE_MULTIPLIER;
    public static final ForgeConfigSpec.IntValue UPGRADE_CARDS_PER_STEP;
    public static final ForgeConfigSpec.BooleanValue EJECT_EVERY_TICK;
    public static final ForgeConfigSpec.BooleanValue GLOBAL_EJECT_EVERY_TICK;
    public static final ForgeConfigSpec.IntValue DEFAULT_CRYSTAL_ENERGY_PER_TICK;
    public static final ForgeConfigSpec.IntValue DEFAULT_CRYSTAL_TICKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> RECIPE_OVERRIDES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> COMPAT_RECIPE_TYPES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> COMPAT_SKIP_KEYWORDS;
    public static final ForgeConfigSpec.IntValue COMPAT_TICKS_PER_CYCLE;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> AUTO_RECIPE_BLACKLIST;
    public static final ForgeConfigSpec.BooleanValue STOCK_STOP_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> STOCK_STOP_ITEMS;
    public static final ForgeConfigSpec.IntValue STOCK_STOP_THRESHOLD;
    public static final ForgeConfigSpec.BooleanValue STOCK_START_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> STOCK_START_ITEMS;
    public static final ForgeConfigSpec.IntValue STOCK_START_THRESHOLD;
    public static final ForgeConfigSpec.BooleanValue DISABLE_AUTO_RECIPES;
    public static final ForgeConfigSpec.IntValue CONFIG_VERSION;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.comment("Crystal Multiplier: parallelism, seed slot, speed and output settings")
                .translation(LANG_PREFIX)
                .push("machine");

        CONFIG_VERSION = builder
                .comment("Layout version of this config file, used for future migrations only.",
                        "Whenever an option is renamed, moved or removed, the new mod version can",
                        "compare this value with the version it expects and rewrite the file on",
                        "disk instead of silently resetting the user's numbers.",
                        "Do not edit this by hand: the default 1 matches the current layout.")
                .translation(LANG_PREFIX + ".configVersion")
                .defineInRange("configVersion", 1, 1, 1000);

        CRYSTALS_PER_PARALLEL = builder
                .comment("How many crystals of one kind must sit in the seed slot to form one parallel lane.",
                        "The lanes are floor(count / value): leftovers that do not fill a whole lane are",
                        "simply ignored, the machine keeps running as long as one lane is filled.",
                        "A single recipe may override it with its own \"crystals_per_parallel\" field.")
                .translation(LANG_PREFIX + ".crystalsPerParallel")
                .defineInRange("crystalsPerParallel", 16, 1, 64);

        SEED_SLOT_CAP_CEILING = builder
                .comment("Hard upper bound of the seed slot capacity.",
                        "Each tier already brings its own base capacity (64 / 128 / 256 / 512),",
                        "plus the bonus of every upgrade card inserted.",
                        "The machine stores anything above 127 items in a hidden overflow counter,",
                        "so values beyond the 1.20.1 byte limit are safe here.")
                .translation(LANG_PREFIX + ".seedSlotCapCeiling")
                .defineInRange("seedSlotCapCeiling", 1024, 64, 4096);

        MAX_PARALLEL = builder
                .comment("Upper bound of parallel lanes a single machine may run.")
                .translation(LANG_PREFIX + ".maxParallel")
                .defineInRange("maxParallel", 64, 1, 4096);

        BASE_SPEED_MULTIPLIER = builder
                .comment("Global base speed multiplier applied to every recipe (higher = faster).",
                        "Energy per tick is scaled by the same factor, so the total FE per operation stays constant.")
                .translation(LANG_PREFIX + ".baseSpeedMultiplier")
                .defineInRange("baseSpeedMultiplier", 4.0D, 0.25D, 64.0D);

        BASE_ENERGY_MULTIPLIER = builder
                .comment("Global factor applied to the energy cost of every operation (1.0 = recipe value).",
                        "Default 0.5, i.e. everything runs on half the energy the recipe asks for.",
                        "Total FE per crystal = recipe energy * ticks * this factor / energy upgrades,",
                        "so lowering it is the cheapest way to make the machine lazy friendly.")
                .translation(LANG_PREFIX + ".baseEnergyMultiplier")
                .defineInRange("baseEnergyMultiplier", 0.5D, 0.01D, 64.0D);

        MAX_UPGRADE_MULTIPLIER = builder
                .comment("Same option as Mekanism's own general.maxUpgradeMultiplier: the base factor used to",
                        "work out machine performance with upgrades, applied as",
                        "multiplier ^ (upgrades installed / upgrades possible).",
                        "With 10 (the Mekanism default) eight speed cards make the machine ten times faster,",
                        "and eight energy cards cut the FE per tick to a tenth.",
                        "Speed cards also raise the FE per tick by multiplier ^ (2 * fraction), which is exactly",
                        "what a Mekanism machine does - speed is an overclock, not a free lunch.")
                .translation(LANG_PREFIX + ".maxUpgradeMultiplier")
                .defineInRange("maxUpgradeMultiplier", 10, 1, 1000);

        EJECT_EVERY_TICK = builder
                .comment("Crystal Multiplier only: push already produced items out of the output slots every",
                        "tick, instead of Mekanism's default 10 tick ejection interval.",
                        "Crafting speed is not touched by this option. Default true.")
                .translation(LANG_PREFIX + ".ejectEveryTick")
                .define("ejectEveryTick", true);

        GLOBAL_EJECT_EVERY_TICK = builder
                .comment("The same per tick ejection for every Mekanism machine (own machines, the factory",
                        "family and addon machines), instead of the default 10 tick interval.",
                        "Crafting speed is not touched by this option. Default false.")
                .translation(LANG_PREFIX + ".globalEjectEveryTick")
                .define("globalEjectEveryTick", false);

        UPGRADE_CARDS_PER_STEP = builder
                .comment("How many upgrade cards of one kind make up one full multiplier step.",
                        "Vanilla Mekanism caps a machine at 8 cards per type, so the default 8 means",
                        "8 speed cards = maxUpgradeMultiplier x more parallel lanes. Addons that raise",
                        "the card cap keep multiplying beyond that: 16 cards = base^2, 24 = base^3, ...",
                        "Lower this value to make every single card worth more.")
                .translation(LANG_PREFIX + ".upgradeCardsPerStep")
                .defineInRange("upgradeCardsPerStep", 8, 1, 512);

        DISABLE_AUTO_RECIPES = builder
                .comment("Turn off the recipes this mod generates in code for optional addon crystals",
                        "completely: nothing is injected into the recipe manager any more.",
                        "The three hand written recipes (certus quartz, charged certus quartz, fluix)",
                        "keep working, and so does every json recipe a datapack provides.",
                        "Useful for packs that want to hand pick which crystals the machine accepts.",
                        "Default false.")
                .translation(LANG_PREFIX + ".disableAutoRecipes")
                .define("disableAutoRecipes", false);

        DEFAULT_CRYSTAL_ENERGY_PER_TICK = builder
                .comment("Energy per tick of the recipes this mod generates in code, i.e. the ones for",
                        "crystals that are discovered by scanning the item registry (optional AE2",
                        "addons such as appflux / extendedae). Hand written datapack recipes keep",
                        "their own json values.",
                        "A single item can be given its own numbers through recipeOverrides.")
                .translation(LANG_PREFIX + ".defaultCrystalEnergyPerTick")
                .defineInRange("defaultCrystalEnergyPerTick", 320, 1, 1_000_000);

        DEFAULT_CRYSTAL_TICKS = builder
                .comment("Ticks one operation of such a generated recipe needs, before the tier speed",
                        "multiplier and baseSpeedMultiplier are applied.")
                .translation(LANG_PREFIX + ".defaultCrystalTicks")
                .defineInRange("defaultCrystalTicks", 280, 1, 1_000_000);

        RECIPE_OVERRIDES = builder
                .comment("Per item override of the generated recipes, one entry per line.",
                        "Format: \"modid:item=energy:ticks\", energy and ticks must be >= 1.",
                        "Example: \"appflux:redstone_crystal=400:200\".",
                        "Overrides win over the global defaults above and over the numbers the",
                        "individual addon crystals carry. Entries that cannot be parsed are",
                        "ignored and logged as a warning. Pack authors can also simply ship their",
                        "own json recipe under data/crystal_multiplier/recipes/crystal_multiplication/,",
                        "which always wins over a generated one.")
                .translation(LANG_PREFIX + ".recipeOverrides")
                .defineList("recipeOverrides", List.<String>of(), o -> o instanceof String);

        COMPAT_RECIPE_TYPES = builder
                .comment("Recipe types from other mods (or data packs) that are mirrored into this machine.",
                        "Every json recipe of such a type is read at reload time: its output item becomes",
                        "the seed, energyPerCycle becomes the FE cost and its own \"time\" (falling back to",
                        "compatTicksPerCycle) the duration, so the cost matches the source machine.",
                        "Example: \"ae2lt:crystal_catalyzer\" (AE2 Lightning Tech). Point this at any other",
                        "mod's crystal recipe type and its crystals work without a code change; a data pack",
                        "that re-defines the same type is picked up the same way.",
                        "Empty list turns the mirroring off.")
                .translation(LANG_PREFIX + ".compatRecipeTypes")
                .defineListAllowEmpty(List.of("compatRecipeTypes"), () -> List.of("ae2lt:crystal_catalyzer"),
                        o -> o instanceof String);

        COMPAT_SKIP_KEYWORDS = builder
                .comment("External recipes whose file path contains one of these words are skipped.",
                        "Empty by default: the powder / dust recipes of the source mod are mirrored as",
                        "well, so the machine can also multiply crystal dust. Put \"dust\" in here to",
                        "skip them.")
                .translation(LANG_PREFIX + ".compatSkipKeywords")
                .defineListAllowEmpty(List.of("compatSkipKeywords"), () -> List.of(),
                        o -> o instanceof String);

        COMPAT_TICKS_PER_CYCLE = builder
                .comment("Ticks one mirrored external recipe needs when the source recipe does not state",
                        "its own processing time. MEAN when the external recipe has no time: the",
                        "machine applies the tier speed multiplier on top of it.")
                .translation(LANG_PREFIX + ".compatTicksPerCycle")
                .defineInRange("compatTicksPerCycle", 20, 1, 1_000_000);

        AUTO_RECIPE_BLACKLIST = builder
                .comment("Items that never get an automatically generated recipe, one modid:item per line.",
                        "The check is OR: a single hit is enough to exclude the item - this list, a tool tag",
                        "(vanilla / c:tools / forge:tools), being a placeable block or a seed like id.",
                        "Default: empty.")
                .translation(LANG_PREFIX + ".autoRecipeBlacklist")
                .defineListAllowEmpty(List.of("autoRecipeBlacklist"), () -> List.of(), o -> o instanceof String);

        STOCK_STOP_ENABLED = builder
                .comment("When true the machine stops crafting a batch once the ME network of an adjacent",
                        "cable already holds the recipe's output at or above stockStopThreshold. The output is",
                        "checked through the same connection as the AE output (any neighbour that hosts a booted",
                        "grid); with no network reachable the machine keeps running as usual.",
                        "Only applies while the machine's own AE output switch matters: the machine pauses",
                        "before starting a batch, a running batch is finished.")
                .translation(LANG_PREFIX + ".stockStopEnabled")
                .define("stockStopEnabled", false);

        STOCK_STOP_ITEMS = builder
                .comment("Output items to watch, one modid:item per line. Empty = watch the recipe output of",
                        "each machine (recommended).")
                .translation(LANG_PREFIX + ".stockStopItems")
                .defineListAllowEmpty(List.of("stockStopItems"), () -> List.of(), o -> o instanceof String);

        STOCK_STOP_THRESHOLD = builder
                .comment("Stock count at or above which crafting pauses (per watched item).")
                .translation(LANG_PREFIX + ".stockStopThreshold")
                .defineInRange("stockStopThreshold", 1000, 1, 2_000_000_000);

        STOCK_START_ENABLED = builder
                .comment("When true (and the network is reachable) the machine only starts crafting once the",
                        "watched stock is at or below stockStartThreshold. Together with stockStopEnabled this",
                        "gives a hysteresis window, so the machine does not flip every time one item is added.")
                .translation(LANG_PREFIX + ".stockStartEnabled")
                .define("stockStartEnabled", false);

        STOCK_START_ITEMS = builder
                .comment("Output items to watch for the start condition. Empty = watch the recipe output.")
                .translation(LANG_PREFIX + ".stockStartItems")
                .defineListAllowEmpty(List.of("stockStartItems"), () -> List.of(), o -> o instanceof String);

        STOCK_START_THRESHOLD = builder
                .comment("Stock count at or below which crafting resumes.")
                .translation(LANG_PREFIX + ".stockStartThreshold")
                .defineInRange("stockStartThreshold", 500, 0, 2_000_000_000);

        builder.pop();
        SPEC = builder.build();
    }

    private CrystalMultiplierConfig() {
    }

    private static int intOr(ForgeConfigSpec.IntValue value, int fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    private static boolean boolOr(ForgeConfigSpec.BooleanValue value, boolean fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    private static double doubleOr(ForgeConfigSpec.DoubleValue value, double fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    public static int crystalsPerParallel() {
        return intOr(CRYSTALS_PER_PARALLEL, 16);
    }

    public static int seedSlotCapCeiling() {
        return intOr(SEED_SLOT_CAP_CEILING, 1024);
    }

    public static int maxParallel() {
        return intOr(MAX_PARALLEL, 64);
    }

    public static double baseSpeedMultiplier() {
        return doubleOr(BASE_SPEED_MULTIPLIER, 4.0D);
    }

    public static double baseEnergyMultiplier() {
        return doubleOr(BASE_ENERGY_MULTIPLIER, 0.5D);
    }

    public static int upgradeCardsPerStep() {
        return Math.max(1, intOr(UPGRADE_CARDS_PER_STEP, 8));
    }

    public static int maxUpgradeMultiplier() {
        return intOr(MAX_UPGRADE_MULTIPLIER, 10);
    }

    /** Push the finished products out of the output slots every tick, our machine only. On by default. */
    public static boolean ejectEveryTick() {
        return boolOr(EJECT_EVERY_TICK, true);
    }

    /** The same per tick ejection for every Mekanism machine. Off by default. */
    public static boolean globalEjectEveryTick() {
        return boolOr(GLOBAL_EJECT_EVERY_TICK, false);
    }

    /** True when the machine should not generate any recipe in code at all. Off by default. */
    public static boolean disableAutoRecipes() {
        return boolOr(DISABLE_AUTO_RECIPES, false);
    }

    /** Layout version of the config file, for future migrations. Defaults to 1. */
    public static int configVersion() {
        return intOr(CONFIG_VERSION, 1);
    }

    /** Energy per tick of the recipes generated in code (registry scan fallback). */
    public static int defaultCrystalEnergyPerTick() {
        return intOr(DEFAULT_CRYSTAL_ENERGY_PER_TICK, 320);
    }

    /** Ticks of one operation of the recipes generated in code. */
    public static int defaultCrystalTicks() {
        return intOr(DEFAULT_CRYSTAL_TICKS, 280);
    }

    /**
     * Raw {@code modid:item=energy:ticks} override lines. Never null: an unloaded config yields an
     * empty list, so the recipe generator simply falls back to the defaults.
     */
    /** Extra item ids that must never get a generated recipe (never null). */
    public static List<String> autoRecipeBlacklist() {
        return strings(AUTO_RECIPE_BLACKLIST);
    }

    public static boolean stockStopEnabled() {
        return boolOr(STOCK_STOP_ENABLED, false);
    }

    /** Items watched by the stop condition (never null). */
    public static List<String> stockStopItems() {
        return strings(STOCK_STOP_ITEMS);
    }

    public static int stockStopThreshold() {
        return intOr(STOCK_STOP_THRESHOLD, 1000);
    }

    public static boolean stockStartEnabled() {
        return boolOr(STOCK_START_ENABLED, false);
    }

    /** Items watched by the start condition (never null). */
    public static List<String> stockStartItems() {
        return strings(STOCK_START_ITEMS);
    }

    public static int stockStartThreshold() {
        return intOr(STOCK_START_THRESHOLD, 500);
    }

    /** Recipe types mirrored from other mods / data packs (never null). */
    public static List<String> compatRecipeTypes() {
        return strings(COMPAT_RECIPE_TYPES);
    }

    /** Path keywords that exclude an external recipe (default: "dust"). */
    public static List<String> compatSkipKeywords() {
        return strings(COMPAT_SKIP_KEYWORDS);
    }

    /** Ticks per mirrored recipe when the source recipe carries no time of its own. */
    public static int compatTicksPerCycle() {
        return intOr(COMPAT_TICKS_PER_CYCLE, 20);
    }

    private static List<String> strings(ForgeConfigSpec.ConfigValue<List<? extends String>> value) {
        try {
            List<String> out = new ArrayList<>();
            for (String entry : value.get()) {
                if (entry != null && !entry.isBlank()) {
                    out.add(entry.trim());
                }
            }
            return out;
        } catch (IllegalStateException e) {
            return List.of();
        }
    }

    public static List<String> recipeOverrides() {
        try {
            List<? extends String> value = RECIPE_OVERRIDES.get();
            return value == null ? List.of() : List.copyOf(value);
        } catch (IllegalStateException e) {
            return List.of();
        }
    }
}
