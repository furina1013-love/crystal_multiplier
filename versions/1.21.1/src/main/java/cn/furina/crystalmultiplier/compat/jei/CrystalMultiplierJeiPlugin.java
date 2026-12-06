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
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

/**
 * JEI entry point (JEI 19.x for NeoForge 1.21.1): discovered by JEI itself (bytecode scan of the
 * {@link JeiPlugin} annotation), so this class is only ever touched when JEI is installed and
 * nothing here ever has to be loaded on a server.
 *
 * <p>Wiring change for 1.21.1: JEI must be a {@code compileOnly} (+ {@code runtimeOnly} for dev)
 * dependency in {@code build.gradle}; nothing has to be registered in the mod main class.</p>
 */
@JeiPlugin
public class CrystalMultiplierJeiPlugin implements IModPlugin {

    private static final ResourceLocation PLUGIN_UID =
            ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID, "jei_plugin");

    /** Registry order of the four machine tiers, used for the catalysts and the category icon. */
    private static final String[] MACHINE_PATHS = {
            "crystal_multiplier",
            "crystal_multiplier_advanced",
            "crystal_multiplier_elite",
            "crystal_multiplier_ultimate"
    };

    /**
     * Resolves the tier machine items by registry name; deliberately not tied to the Java field names
     * of the main class so this client-only plugin stays decoupled from the registration code.
     */
    private static List<ItemStack> machineStacks() {
        List<ItemStack> stacks = new ArrayList<>(MACHINE_PATHS.length);
        for (String path : MACHINE_PATHS) {
            BuiltInRegistries.ITEM
                    .getOptional(ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID, path))
                    .filter(item -> item != Items.AIR)
                    .ifPresent(item -> stacks.add(new ItemStack(item)));
        }
        return stacks;
    }

    private static ItemStack anyMachine() {
        List<ItemStack> stacks = machineStacks();
        return stacks.isEmpty() ? ItemStack.EMPTY : stacks.get(0);
    }

    /** The processing machine item, resolved by registry name like the tiers above. */
    private static ItemStack anyProcessingMachine() {
        return BuiltInRegistries.ITEM
                .getOptional(ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID, "processing_machine"))
                .filter(item -> item != Items.AIR)
                .map(ItemStack::new)
                .orElse(ItemStack.EMPTY);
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
            // 1.21.1: the recipe manager returns RecipeHolders, the category works on the values.
            Minecraft.getInstance().level.getRecipeManager()
                    .getAllRecipesFor(CrystalMultiplicationRecipe.TYPE)
                    .forEach(holder -> recipes.add(holder.value()));
        }
        registration.addRecipes(CrystalMultiplicationRecipeCategory.RECIPE_TYPE, recipes);

        List<ProcessingRecipe> processing = new ArrayList<>();
        if (Minecraft.getInstance().level != null) {
            // 1.21.1 hands out RecipeHolders; the category works on the values.
            Minecraft.getInstance().level.getRecipeManager()
                    .getAllRecipesFor(ProcessingRecipe.TYPE)
                    .forEach(holder -> processing.add(holder.value()));
        }
        registration.addRecipes(ProcessingRecipeCategory.RECIPE_TYPE, processing);
        LOGGER.info("crystal_multiplier JEI: {} crystal recipe(s), {} processing recipe(s)",
                recipes.size(), processing.size());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (ItemStack stack : machineStacks()) {
            registration.addRecipeCatalyst(stack, CrystalMultiplicationRecipeCategory.RECIPE_TYPE);
        }
        for (var block : CrystalMultiplierMod.PROCESSING_BLOCKS) {
            registration.addRecipeCatalyst(new ItemStack(block.asItem()), ProcessingRecipeCategory.RECIPE_TYPE);
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // The progress arrow of the machine screen opens this category.
        // JEI 19 needs an AbstractContainerScreen subclass here (the Mekanism based screen is one).
        registration.addRecipeClickArea(CrystalMultiplierScreen.class, 52, 45, 32, 8,
                CrystalMultiplicationRecipeCategory.RECIPE_TYPE);
        // Same for the processing machine: its arrow opens the processing recipes.
        // The arrow strip between the input and output rows opens this category.
        registration.addRecipeClickArea(ProcessingMachineScreen.class,
                ProcessingMachineBlockEntity.PROGRESS_CLICK_X, ProcessingMachineBlockEntity.PROGRESS_Y,
                ProcessingMachineBlockEntity.PROGRESS_CLICK_WIDTH, 16, ProcessingRecipeCategory.RECIPE_TYPE);
    }
}
