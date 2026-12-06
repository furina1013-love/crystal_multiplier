package cn.furina.crystalmultiplier.compat.jei;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import cn.furina.crystalmultiplier.client.CrystalMultiplierScreen;
import cn.furina.crystalmultiplier.client.ProcessingMachineScreen;
import cn.furina.crystalmultiplier.content.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.content.CrystalMultiplicationRecipe;
import cn.furina.crystalmultiplier.content.ProcessingRecipe;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * JEI entry point: discovered by JEI itself (bytecode scan of the {@link JeiPlugin} annotation), so this
 * class is only ever touched when JEI is installed and nothing here ever has to be loaded on a server.
 */
@JeiPlugin
public class CrystalMultiplierJeiPlugin implements IModPlugin {

    private static final ResourceLocation PLUGIN_UID = new ResourceLocation("crystal_multiplier", "jei_plugin");

    private static ItemStack anyMachine() {
        return CrystalMultiplierMod.TIER_BLOCKS.isEmpty() ? ItemStack.EMPTY : CrystalMultiplierMod.TIER_BLOCKS.get(0).getItemStack();
    }

    private static ItemStack anyProcessingMachine() {
        return CrystalMultiplierMod.PROCESSING_BLOCK == null
                ? ItemStack.EMPTY
                : CrystalMultiplierMod.PROCESSING_BLOCK.getItemStack();
    }

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new CrystalMultiplicationRecipeCategory(
                registration.getJeiHelpers().getGuiHelper(), anyMachine()));
        registration.addRecipeCategories(new ProcessingRecipeCategory(
                registration.getJeiHelpers().getGuiHelper(), anyProcessingMachine()));
    }

    private static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<CrystalMultiplicationRecipe> recipes = new ArrayList<>();
        if (Minecraft.getInstance().level != null) {
            RecipeManager recipeManager = Minecraft.getInstance().level.getRecipeManager();
            recipes.addAll(recipeManager.getAllRecipesFor(CrystalMultiplicationRecipe.TYPE));
        }
        registration.addRecipes(CrystalMultiplicationRecipeCategory.RECIPE_TYPE, recipes);

        List<ProcessingRecipe> processing = new ArrayList<>();
        if (Minecraft.getInstance().level != null) {
            processing.addAll(Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(ProcessingRecipe.TYPE));
        }
        registration.addRecipes(ProcessingRecipeCategory.RECIPE_TYPE, processing);
        LOGGER.info("crystal_multiplier JEI: {} crystal recipe(s), {} processing recipe(s)",
                recipes.size(), processing.size());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var block : CrystalMultiplierMod.TIER_BLOCKS) {
            registration.addRecipeCatalyst(block.getItemStack(), CrystalMultiplicationRecipeCategory.RECIPE_TYPE);
        }
        for (var block : CrystalMultiplierMod.PROCESSING_BLOCKS) {
            registration.addRecipeCatalyst(block.getItemStack(), ProcessingRecipeCategory.RECIPE_TYPE);
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // The progress arrow of the machine screen opens this category.
        registration.addRecipeClickArea(CrystalMultiplierScreen.class, 52, 45, 32, 8,
                CrystalMultiplicationRecipeCategory.RECIPE_TYPE);
        // Same for the processing machine: its arrow opens the processing recipes.
        // The arrow strip between the input and output rows opens this category.
        registration.addRecipeClickArea(ProcessingMachineScreen.class,
                ProcessingMachineBlockEntity.PROGRESS_CLICK_X, ProcessingMachineBlockEntity.PROGRESS_Y,
                ProcessingMachineBlockEntity.PROGRESS_CLICK_WIDTH, 16, ProcessingRecipeCategory.RECIPE_TYPE);
    }
}
