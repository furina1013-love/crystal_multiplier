package cn.furina.crystalmultiplier.recipe.auto;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import cn.furina.crystalmultiplier.debug.CrystalMultiplierDebug;
import cn.furina.crystalmultiplier.machine.common.CrystalTier;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.recipe.ProcessingRecipe;

/**
 * Mirrors template-free AE2 inscriber recipes into the generic processing machine.
 *
 * <p>Only {@code mode=inscribe} recipes with a middle ingredient and a press on top are eligible.
 * The press is tooling, not an ingredient, so it is intentionally not represented in our one-input
 * recipe. Recipes with a bottom ingredient (the normal processor assembly step) are skipped because
 * dropping an ingredient would change the recipe. This also makes addon support data driven: any
 * addon that ships a printable board in the same shape is picked up automatically.</p>
 */
public final class AutoProcessingRecipes extends SimplePreparableReloadListener<Void> {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int DEFAULT_ENERGY_PER_TICK = 15;
    private static final int DEFAULT_TICKS = 100;

    private final RecipeManager recipeManager;

    public AutoProcessingRecipes(RecipeManager recipeManager) {
        this.recipeManager = recipeManager;
    }

    @Override
    protected Void prepare(@NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        return null;
    }

    @Override
    protected void apply(Void unused, @NotNull ResourceManager resourceManager, @NotNull ProfilerFiller profiler) {
        if (CrystalMultiplierConfig.disableAutoRecipes()) {
            return;
        }

        CrystalMultiplierDebug.reset("server data pack reload / processing recipes");
        CrystalMultiplierDebug.section("adapted processing recipes");

        Collection<Recipe<?>> existing = this.recipeManager.getRecipes();
        CrystalMultiplierDebug.reset("server data pack reload / processing recipes");
        CrystalMultiplierDebug.section("adapted processing recipes");

        List<Recipe<?>> all = new ArrayList<>(existing.size() + 16);
        all.addAll(existing);

        Set<Item> coveredOutputs = new HashSet<>();
        for (Recipe<?> recipe : existing) {
            if (recipe instanceof ProcessingRecipe processing) {
                coveredOutputs.add(processing.getResultItem().getItem());
            }
        }

        List<String> blacklist = CrystalMultiplierConfig.autoRecipeBlacklist();
        int added = 0;
        List<String> mirrored = new ArrayList<>();
        Map<ResourceLocation, String> rawInputs = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonObject> entry : readInscriberRecipes(resourceManager).entrySet()) {
            ResourceLocation sourceId = entry.getKey();
            JsonObject source = entry.getValue();
            ItemStack result = resultStack(source);
            if (result.isEmpty()) {
                continue;
            }
            ResourceLocation resultId = ForgeRegistries.ITEMS.getKey(result.getItem());
            if (resultId == null || isPressCreation(source, resultId)
                    || AutoCrystalRecipes.isBlacklisted(result.getItem(), resultId, blacklist)) {
                continue;
            }

            JsonObject ingredients = source.getAsJsonObject("ingredients");
            JsonObject middle = ingredients.getAsJsonObject("middle");
            if (middle == null || middle.isJsonNull()) {
                continue;
            }
            Ingredient input;
            try {
                input = parseIngredient(middle);
            } catch (RuntimeException exception) {
                LOGGER.debug("crystal_multiplier: skipping inscriber recipe {} with invalid middle ingredient", sourceId, exception);
                continue;
            }
            if (input == null || !coveredOutputs.add(result.getItem())) {
                continue;
            }

            ResourceLocation recipeId = new ResourceLocation(CrystalMultiplierMod.MODID,
                    "processing/auto_inscriber_" + sourceId.getNamespace() + "_"
                            + sourceId.getPath().replace('/', '_'));
            if (this.recipeManager.byKey(recipeId).isPresent()) {
                continue;
            }
            all.add(new ProcessingRecipe(recipeId, input, result, DEFAULT_ENERGY_PER_TICK, DEFAULT_TICKS));
            CrystalMultiplierDebug.adaptedItem(sourceId.toString(), result);
            CrystalMultiplierDebug.line("    input json: " + middle);
            rawInputs.put(recipeId, middle.toString());
            mirrored.add(resultId.toString());
            added++;
        }

        if (added > 0) {
            this.recipeManager.replaceRecipes(all);
            LOGGER.info("crystal_multiplier: mirrored {} template-free inscriber recipe(s): {}", added, mirrored);
        }
        CrystalMultiplierDebug.section("all processing recipes after reload");
        for (Recipe<?> recipe : all) {
            if (recipe instanceof ProcessingRecipe processing) {
                String input = rawInputs.getOrDefault(processing.getId(),
                        java.util.Arrays.toString(processing.getInput().getItems()));
                CrystalMultiplierDebug.line("- " + processing.getId() + " -> "
                        + processing.getResultItem().getItem() + " x" + processing.getResultItem().getCount()
                        + "  input=" + input);
            }
        }

        CrystalMultiplierDebug.section("processing machine layout");
        for (CrystalTier tier : CrystalTier.values()) {
            int columns = tier.getFactoryProcesses();
            StringBuilder inputs = new StringBuilder();
            StringBuilder arrows = new StringBuilder();
            for (int i = 0; i < columns; i++) {
                inputs.append(ProcessingMachineBlockEntity.baseX(tier) + i * ProcessingMachineBlockEntity.baseXMult(tier))
                        .append(i + 1 < columns ? ", " : "");
                arrows.append(ProcessingMachineBlockEntity.progressX(tier, i)).append(i + 1 < columns ? ", " : "");
            }
            CrystalMultiplierDebug.line("- " + tier.getSerializedName()
                    + ": columns=" + columns
                    + "  gui=" + ProcessingMachineBlockEntity.guiWidth(tier) + "x166"
                    + "  inputY=" + ProcessingMachineBlockEntity.INPUT_SLOT_Y
                    + "  outputY=" + ProcessingMachineBlockEntity.OUTPUT_SLOT_Y
                    + "  arrowY=" + ProcessingMachineBlockEntity.PROGRESS_Y);
            CrystalMultiplierDebug.line("    slot x = [" + inputs + "]");
            CrystalMultiplierDebug.line("    arrow x = [" + arrows + "]");
        }
        CrystalMultiplierDebug.line("- input filter: only items with a processing recipe whose product fits");
        CrystalMultiplierDebug.line("- sorting: every tick, items are spread evenly over the columns");
        CrystalMultiplierDebug.line("- side config: item INPUT on every face except BACK, OUTPUT on BACK");
        CrystalMultiplierDebug.section("machine crafting recipes");
        for (Recipe<?> recipe : all) {
            String id = recipe.getId().toString();
            if (id.contains("processing_machine")) {
                CrystalMultiplierDebug.line("- " + id + " (" + recipe.getClass().getSimpleName() + ")");
            }
        }
        CrystalMultiplierDebug.flush();
    }

    @Override
    public @NotNull String getName() {
        return CrystalMultiplierMod.MODID + ":auto_processing_recipes";
    }

    /** Reads both Forge's {@code recipes/} and NeoForge's singular {@code recipe/} resource folders. */
    private static Map<ResourceLocation, JsonObject> readInscriberRecipes(ResourceManager resourceManager) {
        Map<ResourceLocation, JsonObject> recipes = new TreeMap<>();
        for (String folder : List.of("recipes", "recipe")) {
            Map<ResourceLocation, ?> files = resourceManager.listResources(folder,
                    path -> path.getPath().endsWith(".json"));
            for (Map.Entry<ResourceLocation, ?> entry : files.entrySet()) {
                ResourceLocation file = entry.getKey();
                try (var reader = resourceManager.getResource(file).orElseThrow().openAsReader()) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    if (!"ae2:inscriber".equals(string(root, "type"))
                            || !"inscribe".equals(string(root, "mode"))) {
                        continue;
                    }
                    JsonObject ingredients = root.getAsJsonObject("ingredients");
                    if (ingredients == null || ingredients.has("bottom") || !ingredients.has("middle")
                            || !ingredients.has("top")) {
                        continue;
                    }
                    recipes.put(file, root);
                } catch (IOException | RuntimeException exception) {
                    LOGGER.debug("crystal_multiplier: skipping unreadable recipe {}", file, exception);
                }
            }
        }
        return recipes;
    }

    /** Press-crafting recipes make the press itself; they are tooling, not board recipes. */
    private static boolean isPressCreation(JsonObject source, ResourceLocation resultId) {
        if (resultId.getPath().endsWith("_press")) {
            return true;
        }
        JsonObject ingredients = source.getAsJsonObject("ingredients");
        JsonObject top = ingredients == null ? null : ingredients.getAsJsonObject("top");
        String topId = top == null ? null : string(top, "item");
        if (topId == null && top != null) {
            topId = string(top, "id");
        }
        return topId != null && topId.equals(resultId.toString());
    }

    /**
     * Builds the ingredient without resolving it against the current tag state.
     *
     * <p>Resolving a tag based ingredient during the reload listener returns an empty ingredient
     * (barrier) because item tags are not bound yet at that point. Constructing a tag backed
     * {@link Ingredient} instead keeps it lazy: it resolves when the machine actually matches an
     * input, which is after tags are loaded.</p>
     */
    @Nullable
    private static Ingredient parseIngredient(JsonObject json) {
        if (json.has("tag") && json.get("tag").isJsonPrimitive()) {
            ResourceLocation tagId = ResourceLocation.tryParse(json.get("tag").getAsString());
            if (tagId != null) {
                return Ingredient.of(TagKey.create(Registries.ITEM, tagId));
            }
            return null;
        }
        if (json.has("item") && json.get("item").isJsonPrimitive()) {
            ResourceLocation itemId = ResourceLocation.tryParse(json.get("item").getAsString());
            if (itemId == null) {
                return null;
            }
            Item item = ForgeRegistries.ITEMS.getValue(itemId);
            return item == null || item == Items.AIR ? null : Ingredient.of(item);
        }
        try {
            Ingredient fallback = Ingredient.fromJson(json);
            return fallback.getItems().length == 0 ? null : fallback;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static ItemStack resultStack(JsonObject source) {
        JsonElement result = source.get("result");
        if (result == null || result.isJsonNull()) {
            return ItemStack.EMPTY;
        }
        String id;
        int count = 1;
        if (result.isJsonPrimitive()) {
            id = result.getAsString();
        } else {
            JsonObject object = result.getAsJsonObject();
            id = string(object, "id");
            if (id == null) {
                id = string(object, "item");
            }
            if (object.has("count")) {
                count = Math.max(1, object.get("count").getAsInt());
            }
        }
        if (id == null) {
            return ItemStack.EMPTY;
        }
        ResourceLocation itemId = ResourceLocation.tryParse(id);
        if (itemId == null) {
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(itemId);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : null;
    }
}
