package cn.furina.crystalmultiplier.machine.processor;

/**
 * 处理机每列的纯数值计算（单次操作耗时 / 每 tick 耗能），不碰方块实体与能量容器。
 *
 * <p>规则：速度卡每张把耗时折半（{@code >>}）、把每 tick 耗能翻倍（{@code <<}），
 * 一次操作的总能耗不变，只是完成得更快 —— 与 Mekanism 自家工厂一致。</p>
 */
public final class ProcessingMath {

    /** Java 移位在 32 位 int 上只取低 5 位，这里显式夹住，避免异常配置算出离谱结果。 */
    private static final int MAX_SHIFT = 31;

    private ProcessingMath() {
    }

    /** 单次操作耗时（tick）：配方耗时 ÷ 档位速度，再按速度卡数右移，最少 1 tick。 */
    public static int ticksRequired(int recipeTicks, double tierSpeed, int speedCards) {
        int baseTicks = Math.max(1, (int) Math.round(recipeTicks / Math.max(0.01D, tierSpeed)));
        return Math.max(1, baseTicks >> clampShift(speedCards));
    }

    /** 每 tick 耗能（FE/t）：配方耗能左移速度卡数，封顶 int 上限。 */
    public static int energyPerTick(int recipeEnergyPerTick, int speedCards) {
        long draw = (long) recipeEnergyPerTick << clampShift(speedCards);
        return (int) Math.min(Integer.MAX_VALUE, draw);
    }

    private static int clampShift(int speedCards) {
        return Math.max(0, Math.min(MAX_SHIFT, speedCards));
    }
}
