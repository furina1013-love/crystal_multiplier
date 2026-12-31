package cn.furina.crystalmultiplier.machine.multiplier;

/**
 * 水晶增殖机的纯数值计算：并行线数、单批耗时、每 tick 耗能。
 *
 * <p>本类不读写方块实体状态、不碰能量容器与槽位，只做算术，输入都是当次 tick 的状态快照。
 * 调用方 {@code CrystalMultiplierBlockEntity#onUpdateServer} 负责读配置、写字段。</p>
 */
public final class MultiplierMath {

    /** 升级卡系数的上限，防止极端配置把并行数 / 能耗算到溢出。 */
    private static final double FACTOR_CAP = 1_048_576.0D;

    private MultiplierMath() {
    }

    /**
     * 速度卡的并行放大系数：{@code maxUpgradeMultiplier ^ (speedCards / cardsPerStep)}。
     * 默认配置下 8 张速度卡 = 10 倍并行线。
     */
    public static double speedFactor(int speedCards, double maxUpgradeMultiplier, int cardsPerStep) {
        double base = Math.max(1.0D, maxUpgradeMultiplier);
        double fraction = (double) Math.max(0, speedCards) / Math.max(1, cardsPerStep);
        return Math.min(FACTOR_CAP, Math.pow(base, fraction));
    }

    /** 能量卡的省电系数：{@code maxUpgradeMultiplier ^ -(energyCards / cardsPerStep)}，8 张卡 = 1/10 耗电。 */
    public static double energyFactor(int energyCards, double maxUpgradeMultiplier, int cardsPerStep) {
        double base = Math.max(1.0D, maxUpgradeMultiplier);
        double fraction = (double) Math.max(0, energyCards) / Math.max(1, cardsPerStep);
        return Math.min(FACTOR_CAP, Math.pow(base, -fraction));
    }

    /**
     * 本 tick 的并行线数：种子数 ÷ 每条并行所需数量（向下取整）得到基础线数，再乘速度卡系数，
     * 最后被 {@code maxParallel} 封顶。种子不够一条并行时返回 0（机器不转）。
     */
    public static int parallelLanes(boolean seedValid, int seedCount, int crystalsPerParallel,
                                    double speedFactor, int maxParallel) {
        if (!seedValid) {
            return 0;
        }
        int lanes = seedCount / Math.max(1, crystalsPerParallel);
        if (lanes <= 0) {
            return 0;
        }
        return (int) Math.min((long) Math.max(0, maxParallel), Math.round(lanes * speedFactor));
    }

    /** 每批产出的物品数：{@code max(1, 单次产物数量 × 并行数)}。 */
    public static int itemsPerBatch(int resultCount, int parallelism) {
        return Math.max(1, resultCount * Math.max(0, parallelism));
    }

    /**
     * 单批耗时（tick）：配方耗时 ÷ (档位速度 × 全局基础速度)，至少 1 tick。
     * 耗时只看档位与全局基础速度，不随并行数或速度卡变化。
     */
    public static int batchTicks(int recipeTicks, double tierSpeed, double baseSpeed) {
        double speed = Math.max(0.01D, tierSpeed * Math.max(0.01D, baseSpeed));
        return Math.max(1, (int) Math.round(recipeTicks / speed));
    }

    /**
     * 每 tick 耗能（FE/t）：
     * {@code 配方耗能 × 并行数 × 档位速度 × 基础速度 × 基础能耗 × 能量卡系数}，至少 1。
     */
    public static int energyPerTick(int recipeEnergyPerTick, int parallelism, double tierSpeed,
                                    double baseSpeed, double baseEnergy, double energyFactor) {
        long cost = Math.max(1L, Math.round(recipeEnergyPerTick * (double) parallelism * tierSpeed
                * Math.max(0.01D, baseSpeed) * Math.max(0.0001D, baseEnergy) * energyFactor));
        return (int) Math.min(Integer.MAX_VALUE, cost);
    }
}
