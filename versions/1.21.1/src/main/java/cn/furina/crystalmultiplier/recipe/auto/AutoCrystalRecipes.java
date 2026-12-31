package cn.furina.crystalmultiplier.recipe.auto;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Collection;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.jetbrains.annotations.Nullable;
import cn.furina.crystalmultiplier.recipe.CrystalMultiplicationRecipe;

/**
 * Generates the crystal multiplication recipes for crystals that live in optional addon mods.
 *
 * <p>The three vanilla-style crystals (certus quartz, charged certus quartz and fluix) keep their
 * hand written data pack files. Everything else used to be a {@code forge:conditional} json, which
 * the recipe manager refuses to load ("serializer returned null") because the inner recipe is
 * parsed before the condition is evaluated. Instead this reload listener appends the recipe in code:
 * if the addon mod is loaded and the item actually exists in the registry, a recipe with the same
 * numbers as the old json is injected into the {@link RecipeManager} right after the data pack ones,
 * so no json file and no condition is involved.</p>
 *
 * <p>1.21.1 notes: {@link RecipeManager} stores {@link RecipeHolder}s now, so the appended list is
 * {@code RecipeHolder<?>} and {@code replaceRecipes(Iterable<RecipeHolder<?>>)} keeps the ids.
 * {@code ForgeRegistries} is gone, items are looked up through {@link BuiltInRegistries}.
 * Wiring (game bus, verified against Mekanism 10.7 which does the same):
 * {@code NeoForge.EVENT_BUS.addListener(AutoCrystalRecipes::onAddReloadListeners)} or, equivalently,
 * {@code NeoForge.EVENT_BUS.addListener(event -> event.addListener(new AutoCrystalRecipes(
 * event.getServerResources().getRecipeManager())))}. Nothing needs the mod bus.</p>
 */
public final class AutoCrystalRecipes extends SimplePreparableReloadListener<Void> {

    /** Only used for the (rare) "this config line is broken" report, so the game never crashes on it. */
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("crystal_multiplier/auto_recipes");

    /** One addon crystal: mod id, item path and the numbers the old json used. */
    private record Candidate(String modId, String itemPath, int energyPerTick, int ticks) {
        ResourceLocation itemId() {
            return ResourceLocation.fromNamespaceAndPath(this.modId, this.itemPath);
        }
    }

    private static final List<Candidate> CANDIDATES = List.of(
            new Candidate("extendedae_plus", "lattra_crystal", 340, 300),
            new Candidate("appflux", "redstone_crystal", 320, 280));

    /**
     * The two numbers of a generated recipe: FE/t and ticks at 1x tier speed.
     * Kept as a record so the override map and the two "where does a recipe come from" branches share
     * one type.
     */
    private record Numbers(int energyPerTick, int ticks) {
    }

    /** Mods whose "crystal" items are ore processing intermediates, not AE2 style crystals. */
    private static final Set<String> BLACKLISTED_NAMESPACES = Set.of("minecraft", "mekanism",
            CrystalMultiplierMod.MODID);


    /** 通用工具标签（"c:tools"，Forge/NeoForge 生态通用），覆盖未被 vanilla 工具标签收录的模组工具。 */
    private static final TagKey<Item> C_TOOLS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools"));
    private static final TagKey<Item> C_TOOLS_PICKAXE = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/pickaxe"));
    private static final TagKey<Item> C_TOOLS_AXE = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/axe"));
    private static final TagKey<Item> C_TOOLS_SHOVEL = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/shovel"));
    private static final TagKey<Item> C_TOOLS_HOE = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/hoe"));
    private static final TagKey<Item> C_TOOLS_SWORD = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/sword"));

    /** 名字里带 seed 的是种子而不是水晶本体。 */
    private static boolean isSeedLike(String path) {
        return path.contains("seed");
    }

    /**
     * The blacklist is "any rule matches -> this item gets no generated recipe", so a single hit
     * (one tag, one config line, being a block) is enough to keep it out:
     * <ul>
     *   <li>namespace blacklisted ({@code minecraft}, {@code mekanism}, this mod) or the mod is missing;</li>
     *   <li>listed in the {@code autoRecipeBlacklist} config;</li>
     *   <li>a placeable block item;</li>
     *   <li>a tool / weapon / armour piece, or anything carrying a tool tag;</li>
     *   <li>a seed like item ({@code *_seed}).</li>
     * </ul>
     */
    static boolean isBlacklisted(Item item, ResourceLocation itemId, List<String> userBlacklist) {
        if (item == null || item == Items.AIR || itemId == null) {
            return true;
        }
        String namespace = itemId.getNamespace();
        if (BLACKLISTED_NAMESPACES.contains(namespace) || !ModList.get().isLoaded(namespace)) {
            return true;
        }
        if (matchesUserBlacklist(item, itemId, userBlacklist)) {
            return true;
        }
        if (item instanceof BlockItem) {
            return true;
        }
        if (isToolLike(item)) {
            return true;
        }
        return isSeedLike(itemId.getPath());
    }

    /** Same shape as the data pack recipes: 2 crystals out. */
    private static final int RESULT_COUNT = 2;

    /** Mod whose crystal catalyser recipes are mirrored (AE2 Lightning Tech). */
    private static final String CATALYZER_MODID = "ae2lt";

    /** Folder those recipes live in. */
    private static final String CATALYZER_RECIPE_DIR = "recipes/crystal_catalyzer";

    /** One second per batch, the catalyser's minimum processing time. */
    private static final int CATALYZER_TICKS = 20;

    private final RecipeManager recipeManager;

    public AutoCrystalRecipes(RecipeManager recipeManager) {
        this.recipeManager = recipeManager;
    }

    /**
     * 1.21.1 replacement for the Forge 1.20.1 {@code AddReloadListenerEvent} listener:
     * the event still exists in {@code net.neoforged.neoforge.event} and still exposes the
     * {@link RecipeManager} through {@code getServerResources().getRecipeManager()}.
     * Listeners added here run <em>after</em> the vanilla ones, so the recipes are already loaded
     * when {@link #apply(Void, ResourceManager, ProfilerFiller)} runs.
     */
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new AutoCrystalRecipes(event.getServerResources().getRecipeManager()));
    }

    @Override
    protected Void prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        return null;
    }

    @Override
    protected void apply(Void unused, ResourceManager resourceManager, ProfilerFiller profiler) {
        // Master switch: with the option on nothing is generated at all. The three hand written json
        // recipes live in the data pack, so they are loaded by the vanilla reload and stay available.
        if (CrystalMultiplierConfig.disableAutoRecipes()) {
            LOGGER.info("Auto recipe generation is disabled by the config (disableAutoRecipes = true)");
            return;
        }
        // Resolved once per reload, so editing the config + /reload is enough to see a new value.
        Map<ResourceLocation, Numbers> overrides = parseOverrides();
        // 闪电科技（AE2LT）的水晶催化器配方：能量/时间/产量按它的数值来。
        Map<ResourceLocation, int[]> external = readExternalRecipes(resourceManager);
        Numbers defaults = new Numbers(CrystalMultiplierConfig.defaultCrystalEnergyPerTick(),
                CrystalMultiplierConfig.defaultCrystalTicks());
        int crystalsPerParallel = Math.max(1, CrystalMultiplierConfig.crystalsPerParallel());
        Collection<RecipeHolder<?>> existing = this.recipeManager.getRecipes();
        List<RecipeHolder<?>> all = new ArrayList<>(existing.size() + CANDIDATES.size());
        all.addAll(existing);
        // 已经有配方的种子不再重复生成
        Set<Item> covered = new HashSet<>();
        for (RecipeHolder<?> holder : existing) {
            if (holder.value() instanceof CrystalMultiplicationRecipe multi) {
                for (ItemStack stack : multi.getSeed().getItems()) {
                    covered.add(stack.getItem());
                }
            }
        }
        int added = 0;
        for (Candidate candidate : CANDIDATES) {
            if (!ModList.get().isLoaded(candidate.modId())) {
                continue;
            }
            Item item = BuiltInRegistries.ITEM.getOptional(candidate.itemId()).filter(found -> found != Items.AIR).orElse(null);
            if (item == null) {
                continue;
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID,
                    "crystal_multiplication/auto_" + candidate.itemPath());
            if (this.recipeManager.byKey(id).isPresent()) {
                continue;
            }
            // A config override for this exact item wins over the numbers shipped for the addon.
            Numbers numbers = overrides.getOrDefault(candidate.itemId(),
                    new Numbers(candidate.energyPerTick(), candidate.ticks()));
            all.add(new RecipeHolder<>(id, new CrystalMultiplicationRecipe(Ingredient.of(item),
                    new ItemStack(item, RESULT_COUNT), numbers.energyPerTick(), numbers.ticks(),
                    crystalsPerParallel)));
            covered.add(item);
            added++;
        }
        // 兜底：扫描注册表，任何模组里 id 带 crystal 的物品都补一条配方，
        // 这样 AE2 附属（appflux / extendedae / 其它）里的水晶不需要一个个手写。
        List<String> userBlacklist = CrystalMultiplierConfig.autoRecipeBlacklist();
        for (Map.Entry<ResourceKey<Item>, Item> entry : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation itemId = entry.getKey().location();
            if (!itemId.getPath().contains("crystal")) {
                continue;
            }
            Item item = entry.getValue();
            String namespace = itemId.getNamespace();
            // 黑名单是「任一命中即排除」，见 isBlacklisted()。
            if (isBlacklisted(item, itemId, userBlacklist)) {
                continue;
            }
            if (!covered.add(item)) {
                continue;
            }
            ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID,
                    "crystal_multiplication/auto_" + namespace + "_" + itemId.getPath());
            if (this.recipeManager.byKey(recipeId).isPresent()) {
                continue;
            }
            int[] mirrored = external.get(itemId);
            Numbers numbers = overrides.getOrDefault(itemId,
                    mirrored != null ? new Numbers(mirrored[0], mirrored[1]) : defaults);
            int resultCount = mirrored != null ? mirrored[2] : RESULT_COUNT;
            all.add(new RecipeHolder<>(recipeId, new CrystalMultiplicationRecipe(Ingredient.of(item),
                    new ItemStack(item, resultCount), numbers.energyPerTick(), numbers.ticks(),
                    crystalsPerParallel)));
            added++;
        }
        // 闪电科技里名字不带 crystal 的产物（数据包自定义的水晶之类）也补上。
        for (Map.Entry<ResourceLocation, int[]> entry : external.entrySet()) {
            Item item = BuiltInRegistries.ITEM.getOptional(entry.getKey()).orElse(null);
            if (item == null || item == Items.AIR || !covered.add(item)) {
                continue;
            }
            ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID,
                    "crystal_multiplication/auto_" + entry.getKey().getNamespace() + "_" + entry.getKey().getPath());
            if (this.recipeManager.byKey(recipeId).isPresent()) {
                continue;
            }
            int[] mirrored = entry.getValue();
            Numbers numbers = overrides.getOrDefault(entry.getKey(), new Numbers(mirrored[0], mirrored[1]));
            all.add(new RecipeHolder<>(recipeId, new CrystalMultiplicationRecipe(Ingredient.of(item),
                    new ItemStack(item, mirrored[2]), numbers.energyPerTick(), numbers.ticks(),
                    crystalsPerParallel)));
            added++;
        }
        if (added > 0) {
            this.recipeManager.replaceRecipes(all);
        }
    }


    /**
     * Mirrors crystal recipes that other mods - or data packs - define in their own recipe type.
     *
     * <p>Nothing here is bound to one mod id: the list of mirrored types and the skip words are config
     * options ({@code compatRecipeTypes}, {@code compatSkipKeywords}), so a fork of a known mod, or a
     * pack that re-defines the same recipe type, is picked up exactly the same way. For every matching
     * json the output item becomes the seed, {@code energyPerCycle} the FE cost, the recipe's own
     * {@code time} (falling back to {@code compatTicksPerCycle}) the duration and {@code output.count}
     * the batch size, so the numbers follow the source machine instead of a hard-coded table. Powder
     * recipes are mirrored too unless {@code compatSkipKeywords} excludes them.</p>
     *
     * <p>Recipes whose items do not exist are skipped without noise, which is also how the "only when
     * that mod is installed" behaviour of the source mod's conditional recipes is reproduced.</p>
     *
     * @return output item id -> {@code {energyPerTick, ticks, amount}}
     */
    private static Map<ResourceLocation, int[]> readExternalRecipes(ResourceManager resourceManager) {
        List<String> configuredTypes = CrystalMultiplierConfig.compatRecipeTypes();
        if (configuredTypes.isEmpty()) {
            return Map.of();
        }
        Set<String> wantedTypes = new LinkedHashSet<>();
        Set<String> folders = new LinkedHashSet<>();
        for (String raw : configuredTypes) {
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id == null) {
                LOGGER.warn("Ignoring compatRecipeTypes entry \"{}\" (expected \"namespace:type\")", raw);
                continue;
            }
            wantedTypes.add(id.toString());
            folders.add("recipes/" + id.getPath());
        }
        if (folders.isEmpty()) {
            return Map.of();
        }
        List<String> blacklist = CrystalMultiplierConfig.autoRecipeBlacklist();
        List<String> skipWords = CrystalMultiplierConfig.compatSkipKeywords();
        int defaultTicks = Math.max(1, CrystalMultiplierConfig.compatTicksPerCycle());
        Map<ResourceLocation, int[]> result = new LinkedHashMap<>();
        for (String folder : folders) {
            Map<ResourceLocation, ?> files = resourceManager.listResources(folder,
                    path -> path.getPath().endsWith(".json"));
            for (ResourceLocation file : files.keySet()) {
                if (matchesAny(file.getPath(), skipWords)) {
                    continue;
                }
                try (var reader = resourceManager.getResource(file).orElseThrow().openAsReader()) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    if (!root.has("type") || !isMirroredType(root.get("type").getAsString(), wantedTypes)) {
                        continue;
                    }
                    ResourceLocation outputId = outputId(root);
                    if (outputId == null || result.containsKey(outputId)) {
                        continue;
                    }
                    Item produced = BuiltInRegistries.ITEM.getOptional(outputId).orElse(Items.AIR);
                    if (isBlacklisted(produced, outputId, blacklist)) {
                        continue;
                    }
                    int ticks = ownTicks(root, defaultTicks);
                    result.put(outputId, new int[]{Math.max(1, ownEnergy(root) / ticks), ticks, outputCount(root)});
                } catch (RuntimeException | java.io.IOException e) {
                    LOGGER.debug("Skipping unreadable external recipe {}", file, e);
                }
            }
        }
        if (!result.isEmpty()) {
            LOGGER.info("Mirrored {} external crystal recipe(s) from {}: {}", result.size(), wantedTypes,
                    describe(result.keySet()));
        }
        return result;
    }

    /** True when the recipe type is one of the configured ones (a fork keeping the same path is fine). */
    private static boolean isMirroredType(String type, Set<String> wantedTypes) {
        if (wantedTypes.contains(type)) {
            return true;
        }
        int colon = type.indexOf(':');
        String typePath = colon < 0 ? type : type.substring(colon + 1);
        for (String wanted : wantedTypes) {
            int wantedColon = wanted.indexOf(':');
            if (wanted.substring(wantedColon + 1).equals(typePath)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesAny(String path, List<String> words) {
        for (String word : words) {
            if (!word.isEmpty() && path.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /** Output id of an external recipe ({@code {id,count}} or {@code {item,count}}). */
    @Nullable
    private static ResourceLocation outputId(JsonObject root) {
        if (!root.has("output") || !root.get("output").isJsonObject()) {
            return null;
        }
        JsonObject output = root.getAsJsonObject("output");
        String key = output.has("id") ? "id" : output.has("item") ? "item" : null;
        return key == null ? null : ResourceLocation.tryParse(output.get(key).getAsString());
    }

    private static int outputCount(JsonObject root) {
        JsonObject output = root.getAsJsonObject("output");
        return output != null && output.has("count") ? Math.max(1, output.get("count").getAsInt()) : 1;
    }

    /** The source recipe's own processing time in ticks, when it states one. */
    private static int ownTicks(JsonObject root, int fallback) {
        for (String key : new String[]{"time", "duration", "processingTime"}) {
            if (root.has(key) && root.get(key).isJsonPrimitive() && root.get(key).getAsJsonPrimitive().isNumber()) {
                return Math.max(1, root.get(key).getAsInt());
            }
        }
        return fallback;
    }

    private static int ownEnergy(JsonObject root) {
        for (String key : new String[]{"energyPerCycle", "energy", "totalEnergy"}) {
            if (root.has(key) && root.get(key).isJsonPrimitive() && root.get(key).getAsJsonPrimitive().isNumber()) {
                int value = root.get(key).getAsInt();
                if (value > 0) {
                    return value;
                }
            }
        }
        return 100_000;
    }


    /**
     * User blacklist entries are matched as: exact id ({@code modid:item}), whole namespace
     * ({@code modid:*}) or item tag ({@code #namespace:path}). One hit is enough to exclude the item.
     */
    private static boolean matchesUserBlacklist(Item item, ResourceLocation itemId, List<String> entries) {
        for (String raw : entries) {
            String entry = raw.trim();
            if (entry.isEmpty()) {
                continue;
            }
            if (entry.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(entry.substring(1));
                if (tagId != null && new ItemStack(item).is(TagKey.create(Registries.ITEM, tagId))) {
                    return true;
                }
            } else if (entry.endsWith(":*")) {
                if (itemId.getNamespace().equals(entry.substring(0, entry.length() - 2))) {
                    return true;
                }
            } else if (entry.equals(itemId.toString())) {
                return true;
            }
        }
        return false;
    }

    /** Sorted {@code modid:item} list used by the "mirrored N recipes" log line. */
    private static String describe(Set<ResourceLocation> ids) {
        List<String> sorted = new ArrayList<>(ids.size());
        for (ResourceLocation id : ids) {
            sorted.add(id.toString());
        }
        sorted.sort(null);
        return sorted.toString();
    }

    /** One parsed {@code recipeOverrides} line: which item and the two numbers it should use. */
    private record OverrideEntry(ResourceLocation itemId, Numbers numbers) {
    }

    /**
     * Parses the {@code recipeOverrides} config entries ({@code "modid:item=energyPerTick:ticks"}).
     * A broken entry never aborts the reload: it is skipped and reported with a single warning line.
     */
    private static Map<ResourceLocation, Numbers> parseOverrides() {
        List<String> entries = CrystalMultiplierConfig.recipeOverrides();
        if (entries.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, Numbers> parsed = new HashMap<>();
        for (String entry : entries) {
            OverrideEntry override = parseOverride(entry);
            if (override == null) {
                LOGGER.warn("Ignoring broken recipeOverrides entry \"{}\" (expected \"modid:item=energyPerTick:ticks\")",
                        entry);
                continue;
            }
            parsed.put(override.itemId(), override.numbers());
        }
        return parsed;
    }

    /** {@code null} when the line is not exactly {@code modid:item=energyPerTick:ticks} with two numbers > 0. */
    @Nullable
    private static OverrideEntry parseOverride(String entry) {
        int equal = entry.indexOf('=');
        if (equal <= 0) {
            return null;
        }
        ResourceLocation itemId = ResourceLocation.tryParse(entry.substring(0, equal).trim());
        if (itemId == null) {
            return null;
        }
        String tail = entry.substring(equal + 1);
        int colon = tail.indexOf(':');
        if (colon < 0) {
            return null;
        }
        try {
            int energy = Integer.parseInt(tail.substring(0, colon).trim());
            int ticks = Integer.parseInt(tail.substring(colon + 1).trim());
            if (energy <= 0 || ticks <= 0) {
                return null;
            }
            return new OverrideEntry(itemId, new Numbers(energy, ticks));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public String getName() {
        return CrystalMultiplierMod.MODID + ":auto_crystal_recipes";
    }

    /** 工具类物品（镐斧锹锄剑/剪刀之类）不算水晶。 */
    private static boolean isToolLike(Item item) {
        // Class checks catch modded tools that never made it into a tag (the usual case for small mods).
        if (item instanceof TieredItem || item instanceof SwordItem || item instanceof DiggerItem
                || item instanceof ShearsItem || item instanceof ProjectileWeaponItem
                || item instanceof ArmorItem || item instanceof ShieldItem || item instanceof FishingRodItem) {
            return true;
        }
        ItemStack stack = new ItemStack(item);
        // Any single matching tag is enough to exclude the item.
        return stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.AXES)
                || stack.is(ItemTags.HOES) || stack.is(ItemTags.SWORDS) || stack.is(C_TOOLS)
                || stack.is(C_TOOLS_PICKAXE) || stack.is(C_TOOLS_AXE) || stack.is(C_TOOLS_SHOVEL)
                || stack.is(C_TOOLS_HOE) || stack.is(C_TOOLS_SWORD);
    }
}
