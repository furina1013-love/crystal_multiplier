package cn.furina.crystalmultiplier.machine.processor;

import cn.furina.crystalmultiplier.machine.common.CrystalTier;

/**
 * 处理机 GUI 的布局常量与坐标计算（纯数值，不依赖方块实体，也不依赖客户端）。
 *
 * <p>屏幕（{@code ProcessingMachineScreen}）、JEI 分类（{@code ProcessingRecipeCategory}）、
 * 自动配方调试日志（{@code AutoProcessingRecipes}）和方块实体的槽位初始化都读这里，
 * 是「处理机界面长什么样」的唯一来源。数值照抄 Mekanism 自家工厂的 GUI。</p>
 */
public final class ProcessingLayout {

    /** 最多九列并行，与 Mekanism 终极工厂一致。 */
    public static final int MAX_COLUMNS = 9;
    /** 槽位行：输入在上、输出在下、进度箭头夹在中间（Mekanism 工厂布局）。 */
    public static final int INPUT_SLOT_Y = 13;
    public static final int OUTPUT_SLOT_Y = 57;
    public static final int PROGRESS_Y = 33;
    /** 进度箭头条用作 JEI 点击区域的 x 与宽度。 */
    public static final int PROGRESS_CLICK_X = 27;
    public static final int PROGRESS_CLICK_WIDTH = 176;

    private ProcessingLayout() {
    }

    /** 第一列的左边缘 x，与 Mekanism 同档工厂 GUI 对齐。 */
    public static int baseX(CrystalTier tier) {
        return switch (tier) {
            case BASIC -> 55;
            case ADVANCED -> 35;
            case ELITE -> 29;
            case ULTIMATE -> 27;
        };
    }

    /** 相邻两列的间距，与 Mekanism 同档工厂 GUI 对齐。 */
    public static int baseXMult(CrystalTier tier) {
        return switch (tier) {
            case BASIC -> 38;
            case ADVANCED -> 26;
            case ELITE -> 19;
            case ULTIMATE -> 19;
        };
    }

    /** GUI 宽度：Mekanism 把终极工厂加宽 34 px，九列需要它。 */
    public static int guiWidth(CrystalTier tier) {
        return tier == CrystalTier.ULTIMATE ? 210 : 176;
    }

    /** 第 column 列进度箭头的 x。 */
    public static int progressX(CrystalTier tier, int column) {
        return 4 + baseX(tier) + column * baseXMult(tier);
    }
}
