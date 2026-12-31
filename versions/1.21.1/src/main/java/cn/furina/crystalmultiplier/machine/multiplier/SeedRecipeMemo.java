package cn.furina.crystalmultiplier.machine.multiplier;

import cn.furina.crystalmultiplier.recipe.CrystalMultiplicationRecipe;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * 水晶增殖机的「种子 → 配方」查找缓存。
 *
 * <p>每 tick 都遍历全部 crystal_multiplication 配方并调用 {@code matchesSeed} 是没必要的：
 * 配方只取决于种子物品（不看数量），所以记住上次的种子（只留 1 个的副本）和它匹配到的配方，
 * 种子没变就直接命中；数据包重载换了 RecipeManager 实例时整条缓存作废。</p>
 */
final class SeedRecipeMemo {

    private ItemStack seed = ItemStack.EMPTY;
    private boolean cached;
    private CrystalMultiplicationRecipe recipe;
    /** 缓存是针对哪个 RecipeManager 实例建的。 */
    private RecipeManager manager;

    /**
     * 取种子对应的增殖配方：命中缓存直接返回，否则用 resolver 查找并记下。
     *
     * @param input    种子槽当前物品（不修改它）
     * @param current  当前的 RecipeManager
     * @param resolver 未命中时的查找方法（即方块实体的 findRecipeUncached）
     */
    @Nullable
    CrystalMultiplicationRecipe find(ItemStack input, RecipeManager current,
                                    Function<ItemStack, CrystalMultiplicationRecipe> resolver) {
        if (current != this.manager) {
            this.manager = current;
            this.cached = false;
            this.recipe = null;
        }
        if (this.cached && ItemStack.isSameItemSameComponents(this.seed, input)) {
            return this.recipe;
        }
        CrystalMultiplicationRecipe resolved = resolver.apply(input);
        this.seed = input.isEmpty() ? ItemStack.EMPTY : input.copyWithCount(1);
        this.cached = true;
        this.recipe = resolved;
        return resolved;
    }
}
