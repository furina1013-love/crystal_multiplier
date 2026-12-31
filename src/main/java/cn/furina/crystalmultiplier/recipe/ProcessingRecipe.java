package cn.furina.crystalmultiplier.recipe;

import cn.furina.crystalmultiplier.registry.ModRegistry;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import com.google.gson.JsonObject;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * A data driven recipe of the generic processing machine ({@code crystal_multiplier:processing}).
 *
 * <p>One ingredient is consumed, one item stack is produced. {@code energy_per_tick} and
 * {@code ticks} decide how long and how expensive a batch is. The JSON shape:</p>
 * <pre>
 * {
 *   "type": "crystal_multiplier:processing",
 *   "input":         { "item": "ae2:certus_quartz_crystal" },
 *   "result":        { "item": "ae2:silicon", "count": 1 },
 *   "energy_per_tick": 40,
 *   "ticks":          100
 * }
 * </pre>
 */
public class ProcessingRecipe implements Recipe<Container> {

    public static final RecipeType<ProcessingRecipe> TYPE = new RecipeType<>() {
        @Override
        public String toString() {
            return "crystal_multiplier:processing";
        }
    };

    private final ResourceLocation id;
    private final Ingredient input;
    private final ItemStack result;
    private final int energyPerTick;
    private final int ticks;

    public ProcessingRecipe(ResourceLocation id, Ingredient input, ItemStack result,
                            int energyPerTick, int ticks) {
        this.id = id;
        this.input = input;
        this.result = result;
        this.energyPerTick = Math.max(1, energyPerTick);
        this.ticks = Math.max(1, ticks);
    }

    public Ingredient getInput() {
        return this.input;
    }

    public int getEnergyPerTick() {
        return this.energyPerTick;
    }

    public int getTicks() {
        return this.ticks;
    }

    public boolean matchesInput(ItemStack stack) {
        return !stack.isEmpty() && this.input.test(stack);
    }

    @Override
    public boolean matches(Container container, Level level) {
        return this.matchesInput(container.getItem(0));
    }

    @Override
    public ItemStack assemble(Container container, RegistryAccess access) {
        return this.result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess access) {
        return this.result.copy();
    }

    /** Convenience overload for reload listeners and recipe displays. */
    public ItemStack getResultItem() {
        return this.result.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.input);
        return list;
    }

    @Override
    public ResourceLocation getId() {
        return this.id;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRegistry.PROCESSING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<ProcessingRecipe> {

        @Override
        public ProcessingRecipe fromJson(ResourceLocation id, JsonObject json) {
            Ingredient input = Ingredient.fromJson(GsonHelper.getAsJsonObject(json, "input"));
            JsonObject resultJson = GsonHelper.getAsJsonObject(json, "result");
            ResourceLocation itemId = new ResourceLocation(GsonHelper.getAsString(resultJson, "item"));
            int count = GsonHelper.getAsInt(resultJson, "count", 1);
            ItemStack result = new ItemStack(ForgeRegistries.ITEMS.getValue(itemId), count);
            int energyPerTick = GsonHelper.getAsInt(json, "energy_per_tick", 40);
            int ticks = GsonHelper.getAsInt(json, "ticks", 100);
            return new ProcessingRecipe(id, input, result, energyPerTick, ticks);
        }

        @Nullable
        @Override
        public ProcessingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            Ingredient input = Ingredient.fromNetwork(buffer);
            ItemStack result = buffer.readItem();
            int energyPerTick = buffer.readVarInt();
            int ticks = buffer.readVarInt();
            return new ProcessingRecipe(id, input, result, energyPerTick, ticks);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, ProcessingRecipe recipe) {
            recipe.input.toNetwork(buffer);
            buffer.writeItem(recipe.result);
            buffer.writeVarInt(recipe.energyPerTick);
            buffer.writeVarInt(recipe.ticks);
        }
    }
}
