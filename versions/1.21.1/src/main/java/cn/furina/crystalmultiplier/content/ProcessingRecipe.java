package cn.furina.crystalmultiplier.content;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * A data driven recipe of the generic processing machine ({@code crystal_multiplier:processing}).
 *
 * <p>One ingredient is consumed, one item stack is produced. {@code energy_per_tick} and
 * {@code ticks} decide how long and how expensive a batch is. The JSON shape:</p>
 * <pre>
 * {
 *   "type": "crystal_multiplier:processing",
 *   "input":           { "item": "ae2:certus_quartz_crystal" },
 *   "result":          { "id": "ae2:silicon", "count": 1 },
 *   "energy_per_tick": 40,
 *   "ticks":           100
 * }
 * </pre>
 *
 * <p>1.21.1 notes (mirroring CrystalMultiplicationRecipe): the recipe id lives on the
 * {@code RecipeHolder}, the serializer is a single shared instance with a {@link MapCodec} for
 * json and a {@link StreamCodec} for the network, and the recipe input type is
 * {@link SingleRecipeInput}.</p>
 */
public class ProcessingRecipe implements Recipe<SingleRecipeInput> {

    /** Registered through the mod's recipe type deferred register (see {@code CrystalMultiplierMod}). */
    public static final RecipeType<ProcessingRecipe> TYPE = new RecipeType<>() {
        @Override
        public String toString() {
            return CrystalMultiplierMod.MODID + ":processing";
        }
    };

    /**
     * The one and only serializer instance. The mod <b>must</b> register exactly this object
     * ({@code RECIPE_SERIALIZERS.register("processing", () -> ProcessingRecipe.SERIALIZER)}):
     * the 1.21.1 network dispatch looks the recipe serializer up by identity in
     * {@code BuiltInRegistries.RECIPE_SERIALIZER}, so a second instance would blow up on sync.
     */
    public static final ProcessingRecipe.Serializer SERIALIZER = new Serializer();

    private static final int DEFAULT_ENERGY_PER_TICK = 40;
    private static final int DEFAULT_TICKS = 100;

    private final Ingredient input;
    private final ItemStack result;
    private final int energyPerTick;
    private final int ticks;

    public ProcessingRecipe(Ingredient input, ItemStack result, int energyPerTick, int ticks) {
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
    public boolean matches(SingleRecipeInput input, Level level) {
        return this.matchesInput(input.getItem(0));
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return this.result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return this.result.copy();
    }

    /** Convenience overload for callers that have no registry lookup at hand (JEI, tooltips). */
    public ItemStack getResultItem() {
        return this.result.copy();
    }

    /** Raw, non copied result stack: only used as a codec getter, never hand it out. */
    private ItemStack resultStack() {
        return this.result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(this.input);
        return list;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    /** 1.21.1 serializer: {@link MapCodec} for json plus {@link StreamCodec} for the network. */
    public static final class Serializer implements RecipeSerializer<ProcessingRecipe> {

        private Serializer() {
        }

        private static final MapCodec<ProcessingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Ingredient.CODEC.fieldOf("input").forGetter(ProcessingRecipe::getInput),
                        ItemStack.CODEC.fieldOf("result").forGetter(ProcessingRecipe::resultStack),
                        Codec.INT.optionalFieldOf("energy_per_tick", DEFAULT_ENERGY_PER_TICK)
                                .forGetter(ProcessingRecipe::getEnergyPerTick),
                        Codec.INT.optionalFieldOf("ticks", DEFAULT_TICKS)
                                .forGetter(ProcessingRecipe::getTicks))
                .apply(instance, ProcessingRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, ProcessingRecipe> STREAM_CODEC =
                StreamCodec.composite(
                        Ingredient.CONTENTS_STREAM_CODEC, ProcessingRecipe::getInput,
                        ItemStack.STREAM_CODEC, ProcessingRecipe::resultStack,
                        ByteBufCodecs.VAR_INT, (ProcessingRecipe recipe) -> recipe.energyPerTick,
                        ByteBufCodecs.VAR_INT, (ProcessingRecipe recipe) -> recipe.ticks,
                        ProcessingRecipe::new);

        @Override
        public MapCodec<ProcessingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ProcessingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
