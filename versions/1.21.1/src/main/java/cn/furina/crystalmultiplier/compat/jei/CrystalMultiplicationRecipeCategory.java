package cn.furina.crystalmultiplier.compat.jei;

import cn.furina.crystalmultiplier.content.CrystalMultiplicationRecipe;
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
import net.minecraft.world.item.ItemStack;

/**
 * JEI page of the crystal multiplication recipes.
 *
 * <p>Deliberately a plain text description with one input and one output slot on top: the earlier
 * layout drew the numbers next to the slots, so long lines ran underneath the output slot. The
 * numbers now sit on their own rows under the two slots, which is also what the mod documented
 * before the graphical page existed.</p>
 */
public class CrystalMultiplicationRecipeCategory implements IRecipeCategory<CrystalMultiplicationRecipe> {

    public static final RecipeType<CrystalMultiplicationRecipe> RECIPE_TYPE =
            RecipeType.create("crystal_multiplier", "crystal_multiplication", CrystalMultiplicationRecipe.class);

    private static final int WIDTH = 160;
    private static final int HEIGHT = 66;
    private static final int TEXT = 0xFF404040;

    private final IDrawable background;
    private final IDrawable icon;

    public CrystalMultiplicationRecipeCategory(IGuiHelper guiHelper, ItemStack catalyst) {
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(catalyst);
    }

    @Override
    public RecipeType<CrystalMultiplicationRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.crystal_multiplier.category");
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
    public void setRecipe(IRecipeLayoutBuilder builder, CrystalMultiplicationRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 6, 6).addIngredients(recipe.getSeed());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 138, 6)
                .addItemStack(recipe.getResultItem(RegistryAccess.EMPTY));
    }

    @Override
    public void draw(CrystalMultiplicationRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        int per = recipe.getCrystalsPerParallel() > 0 ? recipe.getCrystalsPerParallel() : 16;
        // Text only, on its own rows: the description never overlaps the two slots above it.
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.seed", per), 6, 32, TEXT, false);
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.energy", recipe.getEnergyPerTick()),
                6, 44, TEXT, false);
        graphics.drawString(font, Component.translatable("jei.crystal_multiplier.time",
                String.format(java.util.Locale.ROOT, "%.1f", recipe.getTicks() / 20.0D)), 6, 56, TEXT, false);
    }
}
