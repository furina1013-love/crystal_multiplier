package cn.furina.crystalmultiplier.compat.jei;

import cn.furina.crystalmultiplier.content.ProcessingRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * JEI category of the generic processing machine. Laid out exactly like Mekanism's own
 * {@code ItemStackToItemStack} category: transparent background, an input slot well at (36,1), an
 * output slot well at (88,19), a progress arrow at (58,22) and the energy/time text below it.
 *
 * <p>Mekanism draws its slot wells from {@code mekanism:gui/slot/*} which does not follow the
 * {@code textures/} convention, so this category ships its own two slot textures instead.</p>
 */
public class ProcessingRecipeCategory implements IRecipeCategory<ProcessingRecipe> {

    public static final RecipeType<ProcessingRecipe> RECIPE_TYPE =
            RecipeType.create("crystal_multiplier", "processing", ProcessingRecipe.class);

    private static final int WIDTH = 144;
    private static final int HEIGHT = 54;
    private static final int TEXT = 0xFFC6C6C6;
    private static final int INPUT_X = 36;
    private static final int INPUT_Y = 1;
    private static final int OUTPUT_X = 88;
    private static final int OUTPUT_Y = 19;
    private static final int ARROW_X = 58;
    private static final int ARROW_Y = 22;

    private static final ResourceLocation SLOT_INPUT =
            ResourceLocation.fromNamespaceAndPath("crystal_multiplier", "textures/gui/jei_slot_input.png");
    private static final ResourceLocation SLOT_OUTPUT =
            ResourceLocation.fromNamespaceAndPath("crystal_multiplier", "textures/gui/jei_slot_output.png");
    private static final ResourceLocation ARROW =
            ResourceLocation.fromNamespaceAndPath("crystal_multiplier", "textures/gui/jei_arrow.png");

    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawable inputSlot;
    private final IDrawable outputSlot;
    private final IDrawable arrow;

    public ProcessingRecipeCategory(IGuiHelper guiHelper, ItemStack catalyst) {
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(catalyst);
        this.inputSlot = guiHelper.createDrawable(SLOT_INPUT, 0, 0, 18, 18);
        this.outputSlot = guiHelper.createDrawable(SLOT_OUTPUT, 0, 0, 18, 18);
        this.arrow = guiHelper.createDrawable(ARROW, 0, 0, 32, 8);
    }

    @Override
    public RecipeType<ProcessingRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.crystal_multiplier.processing");
    }

    @Override
    public IDrawable getBackground() {
        return this.background;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public IDrawable getIcon() {
        return this.icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ProcessingRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, INPUT_Y).addIngredients(recipe.getInput());
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X, OUTPUT_Y)
                .addItemStack(recipe.getResultItem(RegistryAccess.EMPTY));
    }

    @Override
    public void draw(ProcessingRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        this.inputSlot.draw(graphics, INPUT_X, INPUT_Y);
        this.outputSlot.draw(graphics, OUTPUT_X, OUTPUT_Y);
        this.arrow.draw(graphics, ARROW_X, ARROW_Y);
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.energy", recipe.getEnergyPerTick()),
                ARROW_X, 38, TEXT, true);
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.time",
                String.format(java.util.Locale.ROOT, "%.1f", recipe.getTicks() / 20.0D)), ARROW_X, 47, TEXT, true);
    }
}
