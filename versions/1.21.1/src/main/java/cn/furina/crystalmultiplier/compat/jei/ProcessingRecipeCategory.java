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
 * JEI category of the generic processing machine, laid out like a Mekanism machine: the machine
 * style panel with two slot wells and a progress arrow, energy and time under the arrow.
 */
public class ProcessingRecipeCategory implements IRecipeCategory<ProcessingRecipe> {

    public static final RecipeType<ProcessingRecipe> RECIPE_TYPE =
            RecipeType.create("crystal_multiplier", "processing", ProcessingRecipe.class);

    private static final int WIDTH = 144;
    private static final int HEIGHT = 54;
    private static final int TEXT = 0xFF404040;
    private static final ResourceLocation BACKGROUND =
            ResourceLocation.fromNamespaceAndPath("crystal_multiplier", "textures/gui/jei_processing.png");

    private final IDrawable background;
    private final IDrawable icon;

    public ProcessingRecipeCategory(IGuiHelper guiHelper, ItemStack catalyst) {
        this.background = guiHelper.createDrawable(BACKGROUND, 0, 0, WIDTH, HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(catalyst);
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
        builder.addSlot(RecipeIngredientRole.INPUT, 36, 1).addIngredients(recipe.getInput());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 88, 19).addItemStack(recipe.getResultItem(RegistryAccess.EMPTY));
    }

    @Override
    public void draw(ProcessingRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.energy", recipe.getEnergyPerTick()),
                58, 38, TEXT, false);
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.time",
                String.format(java.util.Locale.ROOT, "%.1f", recipe.getTicks() / 20.0D)), 58, 47, TEXT, false);
    }
}
