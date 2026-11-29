package cn.furina.crystalmultiplier.compat.kubejs;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.ItemComponents;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import net.minecraft.resources.ResourceLocation;

/**
 * Optional KubeJS integration: registers a recipe schema for
 * {@code crystal_multiplier:crystal_multiplication}, so scripts can write
 *
 * <pre>
 * ServerEvents.recipes(event =&gt; {
 *   event.recipes.crystal_multiplier.crystal_multiplication(
 *     Item.of('ae2:certus_quartz_crystal', 2), '16x ae2:certus_quartz_crystal', 200, 200)
 * })
 * </pre>
 *
 * and KubeJS fills in the json shape this mod's serializer expects (seed / result / energy_per_tick /
 * ticks / crystals_per_parallel). The class is only ever loaded by KubeJS (it is listed in
 * {@code kubejs.plugins.txt}), so the mod keeps working without KubeJS installed.
 */
public class CrystalMultiplierKubeJSPlugin extends KubeJSPlugin {

    @Override
    public void registerRecipeSchemas(RegisterRecipeSchemasEvent event) {
        event.register(new ResourceLocation(CrystalMultiplierMod.MODID, "crystal_multiplication"),
                new RecipeSchema(
                        new RecipeKey<>(ItemComponents.INPUT, "seed"),
                        new RecipeKey<>(ItemComponents.OUTPUT, "result"),
                        new RecipeKey<>(NumberComponent.ANY_INT, "energy_per_tick").optional(200),
                        new RecipeKey<>(NumberComponent.ANY_INT, "ticks").optional(200),
                        new RecipeKey<>(NumberComponent.ANY_INT, "crystals_per_parallel").optional(0)));
    }
}
