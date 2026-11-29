package cn.furina.crystalmultiplier.compat.kubejs;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.component.IngredientComponent;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.ItemStackComponent;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchemaRegistry;
import net.minecraft.resources.ResourceLocation;

/**
 * Optional KubeJS integration (1.21.1 flavour): registers the recipe schema for
 * {@code crystal_multiplier:crystal_multiplication} through the record based API of KubeJS 2101.
 *
 * <pre>
 * ServerEvents.recipes(event =&gt; {
 *   event.recipes.crystal_multiplier.crystal_multiplication(
 *     Item.of('ae2:certus_quartz_crystal', 2), '16x ae2:certus_quartz_crystal', 200, 200)
 * })
 * </pre>
 *
 * Only loaded by KubeJS (listed in {@code kubejs.plugins.txt}); the mod works without KubeJS.
 */
public class CrystalMultiplierKubeJSPlugin implements KubeJSPlugin {

    @Override
    public void registerRecipeSchemas(RecipeSchemaRegistry registry) {
        ResourceLocation type = ResourceLocation.fromNamespaceAndPath(CrystalMultiplierMod.MODID,
                "crystal_multiplication");
        registry.namespace(CrystalMultiplierMod.MODID).register(type.getPath(),
                new dev.latvian.mods.kubejs.recipe.schema.RecipeSchema(
                        ItemStackComponent.ITEM_STACK.key("result", ComponentRole.OUTPUT),
                        IngredientComponent.INGREDIENT.key("seed", ComponentRole.INPUT),
                        NumberComponent.NON_NEGATIVE_INT.key("energy_per_tick", ComponentRole.OTHER),
                        NumberComponent.NON_NEGATIVE_INT.key("ticks", ComponentRole.OTHER),
                        NumberComponent.NON_NEGATIVE_INT.key("crystals_per_parallel", ComponentRole.OTHER)));
    }
}
