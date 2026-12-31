package cn.furina.crystalmultiplier.machine.processor;

import cn.furina.crystalmultiplier.recipe.ProcessingRecipe;
import java.util.Arrays;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

/**
 * 处理机每列的配方查找缓存。
 *
 * <p>每列记住「上次查的输入物品（只留 1 个的副本）」和「它解析到的配方」：输入没变就直接命中，
 * 不再遍历 RecipeManager 的全部配方 —— 满墙的处理机每 tick 每列全扫一遍是服务器 TPS 的大头。
 * 缓存对 RecipeManager 实例敏感：数据包重载（/reload）后实例会换，整表随之作废。</p>
 */
final class ColumnRecipeMemo {

    private final ItemStack[] stacks = new ItemStack[ProcessingLayout.MAX_COLUMNS];
    private final ProcessingRecipe[] recipes = new ProcessingRecipe[ProcessingLayout.MAX_COLUMNS];
    /** 缓存是针对哪个 RecipeManager 实例建的。 */
    private RecipeManager manager;

    /**
     * 取第 column 列针对 input 的配方：命中缓存直接返回，否则用 resolver 解析并记下。
     *
     * @param column   列号（0 起）
     * @param input    该列输入槽当前物品（不修改它）
     * @param current  当前的 RecipeManager
     * @param resolver 未命中时的查找方法（即方块实体的 findRecipe）
     */
    @Nullable
    ProcessingRecipe find(int column, ItemStack input, RecipeManager current,
                          Function<ItemStack, ProcessingRecipe> resolver) {
        if (current != this.manager) {
            this.manager = current;
            Arrays.fill(this.stacks, null);
            Arrays.fill(this.recipes, null);
        }
        ItemStack memoStack = this.stacks[column];
        if (memoStack != null && ItemStack.isSameItemSameComponents(memoStack, input)) {
            return this.recipes[column];
        }
        ProcessingRecipe recipe = resolver.apply(input);
        this.stacks[column] = input.isEmpty() ? ItemStack.EMPTY : input.copyWithCount(1);
        this.recipes[column] = recipe;
        return recipe;
    }
}
