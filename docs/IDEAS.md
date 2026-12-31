# 还能加什么 —— 待办与想法清单

> 状态：2.0.14 刚发布（官方 `setupItemIOConfig` + 充电槽 + `Attributes.SECURITY`）。
> 本文件只记录想法，**不含未编译的代码**。每条都标了「为什么要做 / 怎么做 / 风险」，方便挑着做。

---

## A. 处理机（优先，因为 2.0.14 的修复还没经你验收）

### A0. 先验收，不写代码
换 2.0.14 后确认三件事，任何一件不对就先修这个，别的都往后排：

1. 侧面配置窗口里有「输入 / 输出 / 能量」三项可选；
2. 镐子能挖掉并正常掉落（三个升级档都要试）；
3. 用漏斗/管道/AE 往侧面塞东西，输入槽真的进得去。

> ✅ 2.0.15 已做：每列独立槽位，不再平分；终极档 GUI 210 px、19 px 间距。

### A1. 每列一对输入/输出槽（对齐 Mek 工厂）
Mek 的工厂是「一列 = 一个输入槽 + 一个输出槽 + 一条进度」，现在是共享输出槽按列分进度。
- 做法：`outputSlots` 已经按列建了，确认 GUI 里每列是不是画在自己那一列下面；若是共享槽，
  改成每列独立（`GuiProgress` 的 x 与槽位 x 对齐）。
- 风险：低，但会让 9 列 ultimate 的 GUI 更挤（176px 窗口里 9 列 × 18px 刚好）。

> ✅ 2.0.15 已做：速度卡减半耗时/翻倍耗电，能量卡提升缓存与输入速率。

### A2. 升级卡真正生效
- **速度升级**：每列 tick 间隔按升级数缩短（Mek 是 `Math.max(1, base >> upgrades)`）；
- **能量升级**：提高 `energyContainer` 容量与最大接收；
- **工厂安装升级**：现在处理机是独立方块，升级卡是否能塞进去要确认（`isItemValid` 是否放行）。
- 风险：中，涉及能量平衡，改完要给默认值（避免 9 列满速把电网抽干）。

### A3. 自动输出（auto-eject）
产物槽满了自动往相邻容器/管道推，Mek 机器标配。
- 做法：`onUpdate` 里每 N tick 调 `InventorySlotHelper` 或直接用 `IItemHandler` capability 推；
- 已有 AE2 回网（`Ae2Output`），这里是补「普通容器」那条路。
- 风险：低。

> ❌ 按需求不做：挖掉时库存直接消失。

### A4. 破坏方块时保留内容
Mek 机器挖掉会把内容存进物品 NBT，再放下能恢复。现在应该会掉光。
- 做法：`ProcessingMachineBlock#getDrops` / `playerWillDestroy` 里把 tile 的 inventory 写进 `BlockItem` NBT，
  `setPlacedBy` 读回。
- 风险：低-中（要处理两套源码树的 API 差异：1.20.1 `getDrops` vs 1.21.1 `playerDestroy`）。

### A5. 比较器输出
按「总进度 / 是否满仓」给 0–15 信号，方便自动化。
- 做法：`getAnalogOutputSignal` 覆写。
- 风险：低。

> ✅ 2.0.15 已做：每 tick 刷新红石状态，走 Mek 的红石标签页。

### A6. 红石控制
红石信号可切换「暂停 / 继续」，Mek 机器有这选项。
- 风险：低，但要加一个 GUI 开关（复用 `MachineToggleButton`）。

### A7. 分配算法：从「平分」改成「按容量贪心」（❌ 作废：2.0.15 起每列独立输入槽，不再平分，无需贪心算法）
现在是每 tick 幂等平分（20 个 → 6/7/7）。更合理的是：每列先算自己这 tick 能消耗多少（受能量/进度限制），
按需分配，剩下的留给后面的列。好处是高等级列不会饿着、低等级列不会占着不放。
- 风险：中（改核心 tick 逻辑），但可加单测。

### A8. 处理配方支持标签与 NBT（✅ 已是 `Ingredient` 输入，标签可用）
现在 `ProcessingRecipe` 的输入是 `Ingredient`？如果是 `ItemStack` 就换成 `Ingredient`，支持 `#forge:ores` 这类标签。
- 风险：低-中（影响序列化与 JEI 显示）。

### A9. Jade / TOP 显示每列进度
已有 Jade 插件（`CrystalMultiplierJadePlugin`），给处理机加一行「列 1: 45% · 列 2: 12%」。
- 风险：低。

### A10. 处理机 JEI 页：箭头可点
`ProcessingRecipeCategory` 里每个箭头做成点击区域，打开对应配方分类。
- 风险：低。

---

## B. 水晶增殖机

### B1. 删掉动态贴图死代码（✅ 2.2.0 已删：两版 client/texture/ 与 tools/test_faces.py、CI 对应步骤一起移除）
`client/RandomSideTextures.java`、`client/SideFaceAssignment.java` 已经不注册了（动态贴图有问题，2.0.13 改回静态）。
留着的唯一作用是让读代码的人困惑。**建议直接删**，并在 CHANGELOG 写一句。
- 风险：零（已确认：除自身文件外没有任何引用，两个源码树都没有）。

### B2. 库存阈值 GUI 加数字输入（❌ 作废：2.0.16 起已删除按库存启停功能）
现在阈值靠按钮加减，跨度大时很烦。加一个可输入文本框（1–64×N）。
- 风险：低。

### B3. 增殖机的 `Attributes.SECURITY` —— 已确认都有，不用改
已核对：6 个机器方块类型的 builder 全部含 `INVENTORY / ACTIVE / REDSTONE / SECURITY`，
2.0.14 补的就是处理机那三档，增殖机四档本来就有。此条可划掉。

### B4. AE 输出策略（参考 Productive Bees）
Productive Bees 的「输出到 AE」是可配置的：优先回网、网满则留在本地、可指定网络方向。
我们现在是「能回就回」。可以加：
- 开关：只回网 / 只本地 / 优先回网；
- 网满时是否继续生产（避免卡死）。
- 风险：低-中。

### B5. 增殖机 JEI 页从「纯文字」改成真实配方
现在是文字描述（因为配方是动态的：种子 + 数量）。可以用 `IRecipeCategory` 画一个「输入 → 输出×N」的示意页，
或者保留文字但加一个可点的「查看配方」。
- 风险：中（动态配方的 JEI 表达麻烦）。

---

## C. 内容与玩法（大件，挑着做）

> ✅ 2.0.15 已做：示例包 + README 说明 + tools/test_datapack_example.py（CI 已接）。

### C1. 数据包自定义处理配方
现在 `AutoProcessingRecipes` 是硬编码的。改成读 `data/<ns>/recipes/*.json`（`ProcessingRecipe` 序列化器），
玩家/整合包作者就能自己加配方。
- 风险：中（要写 `RecipeSerializer` + 类型注册，两套源码树都要）。

### C2. KubeJS 注册处理配方
`CrystalMultiplierKubeJSPlugin` 现在只管水晶。加 `server.recipes` 的 `ProcessingRecipe` 构造。
- 风险：中低（1.20.1 本地没有 KubeJS jar，无法类型检查，只能靠 1.21.1 验证）。

### C3. 成就 / 进度
「第一次做出水晶」「把增殖机装满 64 组」「9 列处理机全开」——用 advancements 做，成本低、回报高。
- 风险：低（纯 JSON + 触发条件）。

### C4. 声音与粒子
处理完成时一声「叮」，增殖机产出时一点粒子。**注意**：用户明确说过动态贴图有问题，粒子要谨慎
（不要每 tick 刷，只在完成瞬间）。
- 风险：低。

### C5. 配置项
`CrystalMultiplierConfig` 加：能耗倍率、速度倍率、最大列数、AE 回网开关。
- 风险：低。

---

## D. 工程与流程

### D1. 单测：分配算法与配方匹配（部分：2.2.0 起 MultiplierMath / ProcessingMath 有 tools/test_math.py；结构有 test_arch.py）
`tools/` 下已有 Python 检查。真正该有单测的是「每 tick 平分算法」和「`ProcessingRecipe#matches`」。
- 做法：纯 Java 逻辑抽成静态方法 + JUnit5（Gradle 已有 `test` 任务？需要加依赖）。
- 风险：低。

### D2. CI 加 1.20.1 类型检查（✅ CI 两版都跑 Gradle `build`，含 compileJava）
`tools/check_java.py` 依赖本机 Gradle 缓存，CI 上没有。可以在 CI 里先跑一次 `./gradlew compileJava`（1.20.1 根工程），
效果一样但慢（约 1-2 分钟）。**当前用户要求省 CI，可以先不做**。

### D3. 文档同步
README / `docs/mcmod.md` / `docs/curseforge.md` 里的功能表还停在 2.0.12 前后，2.0.14 的「侧面配置/充电槽」没写进去。
- 风险：零。

### D4. patches 脚本归档（✅ 2.2.0 已移到 `tools/patches/archive/` 并加 README）
`tools/patches/p_2_0_*.py` 已经攒了一批一次性脚本。建议移到 `tools/patches/archive/`，
只留最新的，避免下次误跑。

---

## E. 明确不建议做

| 想法 | 原因 |
|---|---|
| 恢复动态贴图（`RandomSideTextures`） | 已有问题，收益低，性能与维护成本高 |
| 把 1.20.1 与 1.21.1 合并成一个多版本工程 | 架构成本远大于收益，现在两棵树同步改已经够用 |
| 多方块结构 | 与 Mek 工厂定位重叠，玩家不会用 |
| 自己的能量系统 | 直接用 Mek 的 `energyContainer` 最省事 |

---

## 建议顺序（如果只做三件）

1. **A0 验收** —— 不写代码，先确认 2.0.14 真的修好了；
2. **B1 删死代码 + B3 确认增殖机 SECURITY** —— 十分钟的事，顺手清干净；
3. **A4 破坏保留内容 + A5 比较器** —— 玩家最常踩的两个体验坑。
