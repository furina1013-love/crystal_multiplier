# 代码地图（哪里是干什么的）

> 本文件是 **crystal_multiplier** 的唯一结构索引：每个模块、每个类、每个资源文件在这里都有职责说明。
> 新增 / 移动 / 删除类或资源时，同步更新本文件。两版目录结构完全一致（只有表里明确标注的差异）。
>
> - 1.20.1 Forge 源码根：`src/main/java/cn/furina/crystalmultiplier/`
> - 1.21.1 NeoForge 源码根：`versions/1.21.1/src/main/java/cn/furina/crystalmultiplier/`
>
> 规则：**包 = 模块**。每个包只对外暴露它自己职责内的 public 方法，跨模块靠方法调用协作，
> 不再出现"什么都能往里塞"的 content/ 大杂烩包。

---

## 1. 模块总览

| 包（模块） | 职责 | 关键入口 |
| --- | --- | --- |
| 根包 | 模组入口：配置、注册、事件装配 | `CrystalMultiplierMod` |
| `registry` | 所有注册对象集中登记：方块 / 方块实体 / 菜单 / 配方类型 / 序列化器 / 创造模式分页 | `ModRegistry` |
| `config` | common 配置 spec 与所有读取方法 | `CrystalMultiplierConfig` |
| `machine.common` | 三台机器共用的东西：档位枚举 | `CrystalTier` |
| `machine.multiplier` | 水晶增殖机（四档共用一套类） | `CrystalMultiplierBlockEntity` |
| `machine.processor` | 通用处理机（四档，每档不同列数） | `ProcessingMachineBlockEntity` |
| `machine.crafter` | 合成机（无能量，跑原版合成配方） | `CraftingMachineBlockEntity` |
| `recipe` | 两个数据驱动配方的数据类型与序列化器 | `CrystalMultiplicationRecipe`、`ProcessingRecipe` |
| `recipe.auto` | 数据包重载时自动生成 / 镜像配方 | `AutoCrystalRecipes`、`AutoProcessingRecipes` |
| `client.event` | 客户端启动时注册 Screen | `CrystalMultiplierClient` 等 |
| `client.screen` | 三个 GUI 屏幕 | `*Screen` |
| `client.gui` | 塞进 Mekanism 侧面配置窗口的小按钮 | `AeOutputButton` 等 |
| `client.tooltip` | 升级卡提示（仅 1.20.1） | `CrystalMultiplierUpgradeTips` |
| `compat.ae2` | AE2 直连输出（可选集成） | `Ae2Compat` |
| `compat.jei` / `compat.emi` / `compat.jade` / `compat.kubejs` | 其它可选集成 | 各插件类 |
| `mixin` | 对原版 / Mekanism 的最小字节码补丁 | `crystal_multiplier.mixins.json` |
| `debug` | 调试输出与调试命令 | `CrystalMultiplierDebug` |

依赖方向（只允许从上往下）：

```
入口 → registry → machine.* → machine.common / recipe / config
client.* → machine.*（类型）+ registry（菜单注册对象）
compat.* → public 机器接口（AeOutputCapable）
mixin → 原版 / Mekanism 内部（不依赖本模组业务逻辑）
```

---

## 2. 逐包逐类

### 2.1 根包 —— 模组入口

| 文件 | 干什么的 |
| --- | --- |
| `CrystalMultiplierMod.java` | `@Mod` 入口，只做三件事：① 注册 common 配置；② 调 `ModRegistry.register(modBus)` 挂注册表；③ 挂事件监听（配方重载 `onAddReloadListeners`；1.20.1 另有调试命令 `ProcessingDebugCommand::register`）。持有 `MODID` 常量。**不写任何业务逻辑**。 |

### 2.2 `registry` —— 注册装配

| 文件 | 干什么的 |
| --- | --- |
| `ModRegistry.java` | 全模组唯一的注册点。持有全部 `DeferredRegister`（`BLOCKS` / `BLOCK_ENTITIES` / `CONTAINERS` / `RECIPE_TYPES` / `RECIPE_SERIALIZERS` / `TABS`）与注册对象静态字段（`TIER_BLOCKS`、`TIER_TILES`、`MULTIPLIER_CONTAINER`、`PROCESSING_BLOCKS`、`PROCESSING_TILES`、`PROCESSING_BLOCK`、`PROCESSING_CONTAINER`、`CRAFTING_BLOCK`、`CRAFTING_TILE`、`CRAFTING_CONTAINER`、`MULTIPLICATION_SERIALIZER`、`PROCESSING_SERIALIZER`、`TAB`）。静态初始化按固定顺序调用 5 个私有方法：`registerCrystalMultipliers`（四档增殖机：Mekanism `BlockTypeTile` + 耐磨属性 + 升级链 `AttributeUpgradeable`）、`registerRecipes`、`registerProcessingMachines`、`registerCraftingMachine`、`registerCreativeTab`。外部只调 `register(IEventBus)` 与读静态字段。 |

> 为什么集中在一个类里：Mekanism 的 `BlockTypeTile` 构建时要引用「方块实体注册对象」和「菜单注册对象」，它们只有在同一轮注册里先后创建才能拿到；拆成多个类会踩静态初始化顺序。要改档位属性、注册名、能量配置，都在 `registerCrystalMultipliers` / `registerProcessingMachines` 里。

### 2.3 `config` —— 配置

| 文件 | 干什么的 |
| --- | --- |
| `CrystalMultiplierConfig.java` | common 配置（`config/crystal_multiplier-common.toml`）：并行单位 `crystalsPerParallel`、并行上限 `maxParallel`、种子槽硬上限 `seedSlotCapCeiling`、速度/能耗全局倍率、升级卡系数、自动配方（开关 / 黑名单 / 覆盖 / 兼容类型 / 跳过关键字 / 每周期 tick）、调试开关等。所有读取都走这里的静态方法（`crystalsPerParallel()`、`maxParallel()`、`baseSpeedMultiplier()`、`upgradeCardsPerStep()`、`maxUpgradeMultiplier()` …）。 |

### 2.4 `machine.common` —— 机器公共

| 文件 | 干什么的 |
| --- | --- |
| `CrystalTier.java` | 四档枚举 `BASIC / ADVANCED / ELITE / ULTIMATE`：注册名、速度倍率、能量缓存、输入速率、工厂并行列数（增殖机并行基准 / 处理机列数 3/5/7/9）、输出槽数、升级槽数、堆叠上限、显示名与颜色。要调数值先改这里。 |

### 2.5 `machine.multiplier` —— 水晶增殖机

| 文件 | 干什么的 |
| --- | --- |
| `CrystalMultiplierBlock.java` | 四档共用的方块类（`BlockTile`）。外观 / 朝向 / 激活态由 Mekanism 属性负责；1.20.1 还负责把方块实体的比较器信号转发给方块。 |
| `CrystalMultiplierBlockEntity.java` | 增殖机核心：充电槽（`EnergyInventorySlot`，容器第 0 个槽位）+ 种子槽 + 输出槽（`CrystalSlot`）+ 能量容器 + 侧面配置（`TileComponentConfig`）+ 自动弹射（`TileComponentEjector`）；`onUpdateServer` 主循环（`findRecipe` 经 `SeedRecipeMemo` 缓存 → 算并行 → 判定能否接收 → 耗电推进进度 → 产出）；AE 回网（`Ae2Compat`）；比较器信号；产出音效；升级数据在迁移时保存/恢复（`CrystalUpgradeData`）；NBT 存读与客户端同步字段（`addContainerTrackers`）。 |
| `CrystalMultiplierMenu.java` | 容器菜单：把种子槽 / 输出槽挂上屏幕，注册同步字段，处理按钮。 |
| `CrystalSlot.java` | 增殖机专用槽位：可保存超过 64 的数量（1.20.1 靠 ItemStack / FriendlyByteBuf Mixin 支持超过 127；1.21.1 用 `extra` 隐藏溢出），带「真实数量」计数（`getStoredCount` / `shrinkStored`），并覆写 `setStackSize` 统一走 `write()` 保持「可见 + 溢出」一致。 |
| `CrystalUpgradeData.java` | 升级迁移时携带的数据快照（`IUpgradeData`，内部就一个 CompoundTag）。 |
| `SeedRecipeMemo.java` | 增殖机的「种子 → 配方」查找缓存（包内可见）：记住上次的种子（只留 1 个的副本）与匹配到的配方，种子没变直接命中，不再每 tick 遍历全部增殖配方；`RecipeManager` 换实例（/reload）时作废。 |
| `MultiplierMath.java` | **纯计算**（不碰状态，方便单测）：`speedFactor`（速度卡 → 并行放大）、`energyFactor`（能量卡 → 省电）、`parallelLanes`（种子数 + 系数 → 并行线数，封顶）、`itemsPerBatch`、`batchTicks`（批次耗时）、`energyPerTick`（每 tick 耗能）。改耗电 / 速度公式只改这里。 |

### 2.6 `machine.processor` —— 通用处理机

| 文件 | 干什么的 |
| --- | --- |
| `ProcessingMachineBlock.java` | 四档处理机共用的方块类（`BlockTile`）。 |
| `ProcessingMachineBlockEntity.java` | 处理机核心：每列一对输入/输出槽（列数 = `CrystalTier.getFactoryProcesses()`，3/5/7/9）+ 共享能量容器 + 侧面配置 + 自动弹射。`onUpdateServer` 里 `tickColumn` 逐列处理：配方查找缓存（`ColumnRecipeMemo`）→ 能否接收输出 → 算耗时/耗能 → 抽能推进度 → 完成时消耗 1 个输入并产出；能量卡生效（`refreshEnergyUpgrades`）；AE 回网；比较器；NBT（每条列一组进度/耗时/耗能）。槽位坐标来自 `ProcessingLayout`。 |
| `ProcessingMachineMenu.java` | 处理机容器菜单（槽位 + 按钮 + 同步）。 |
| `ProcessingSlot.java` | 处理机槽位（输入 / 输出限制）。 |
| `ProcessingUpgradeData.java` | 处理机升级快照。 |
| `ProcessingMath.java` | **纯计算**：速度卡每张把单次操作耗时折半（`>>`）、每 tick 耗能翻倍（`<<`）；`ticksRequired` / `energyPerTick`。改处理机速度 / 耗电公式只改这里。 |
| `ColumnRecipeMemo.java` | 处理机每列的配方查找缓存（包内可见，仅 `ProcessingMachineBlockEntity` 使用）：记住上次的输入（只留 1 个的副本）和解析到的配方，输入没变直接命中、不再遍历全部配方；`RecipeManager` 换实例（/reload）时整表作废。 |
| `ProcessingLayout.java` | 处理机 GUI 的**布局常量与坐标计算**（纯数值）：`MAX_COLUMNS`、`INPUT_SLOT_Y` / `OUTPUT_SLOT_Y` / `PROGRESS_Y`、`PROGRESS_CLICK_X` / `WIDTH`、`baseX` / `baseXMult` / `guiWidth` / `progressX`。屏幕、JEI、自动配方日志和方块实体槽位初始化都读这里，是「处理机界面长什么样」的唯一来源。 |

### 2.7 `machine.crafter` —— 合成机

| 文件 | 干什么的 |
| --- | --- |
| `CraftingMachineBlock.java` | 合成机方块（`BlockTile`，无能量属性）。 |
| `CraftingMachineBlockEntity.java` | 合成机核心：3×3 网格 + 输出槽，跑原版合成配方（5 tick 一次）。配方缓存（网格变了才重新匹配）、配方锁定（`setRecipeLocked` 快照当前网格 + 配方 id）、槽位上限切换（1 / 4 / 16 / 64，`cycleSlotLimit`）、自动输入（从相邻容器按模板拉货，每 10 tick，`autoImport`）、侧面配置与自动弹射、NBT。 |
| `CraftingMachineMenu.java` | 合成机菜单。 |
| `CraftingSlot.java` | 合成机槽位（网格格 / 输出槽）。 |

### 2.8 `recipe` —— 配方数据

| 文件 | 干什么的 |
| --- | --- |
| `CrystalMultiplicationRecipe.java` | 增殖配方（类型 `crystal_multiplier:crystal_multiplication`）：种子物品（`Ingredient`）、产物、每 tick 耗能、批次 tick、`crystals_per_parallel`（0 = 用全局配置）。含 `matchesSeed` 与 `Serializer`（1.20.1 手写 JSON 解析 + 校验；1.21.1 用 Codec）。 |
| `ProcessingRecipe.java` | 处理配方（类型 `crystal_multiplier:processing`）：输入物品、产物、每 tick 耗能、tick。含 `matchesInput` 与 `Serializer`。 |

### 2.9 `recipe.auto` —— 自动配方（数据包重载时跑）

| 文件 | 干什么的 |
| --- | --- |
| `AutoCrystalRecipes.java` | `SimplePreparableReloadListener`：扫描所有已注册物品里 **AE 生态的水晶**（模组 id 含 ae / app / applied / mega 等规则），排除方块物品 / 工具 / 种子 / 黑名单，按配置的能耗与耗时生成 `crystal_multiplication` 配方（id `crystal_multiplication/auto_<path>` 或 `.../auto_<namespace>_<path>`）；同时把整合包里已有的水晶配方镜像过来、支持配置覆盖与黑名单。**改自动生成规则改这里。** |
| `AutoProcessingRecipes.java` | `SimplePreparableReloadListener`：把 AE2 的压印器（无模板）配方镜像成 `processing` 配方，供处理机使用。 |

### 2.10 `client` —— 客户端

| 文件 | 干什么的 |
| --- | --- |
| `client/event/CrystalMultiplierClient.java` | `FMLClientSetupEvent` 里注册增殖机 Screen。 |
| `client/event/ProcessingMachineClient.java` | 同上，注册处理机 Screen。 |
| `client/event/CraftingMachineClient.java` | 同上，注册合成机 Screen。 |
| `client/screen/CrystalMultiplierScreen.java` | 增殖机 GUI：沿用 Mekanism 的机器界面（背景、升级窗口、侧面配置、能量条）+ 本模组的并行/进度文字。 |
| `client/screen/ProcessingMachineScreen.java` | 处理机 GUI：按档位列数画每列的进度箭头。 |
| `client/screen/CraftingMachineScreen.java` | 合成机 GUI：3×3 网格 + 输出槽 + 槽位上限 / 配方锁 / 自动输入按钮。 |
| `client/gui/AeOutputButton.java` | 增殖机侧面配置窗口里的「AE」开关：打开后产物直连 ME 网络。点击走原版 `AbstractContainerMenu#clickMenuButton`，状态由 Mekanism 的 container tracker 同步。 |
| `client/gui/ProcessingAeOutputButton.java` | 处理机的同款「AE」开关。 |
| `client/gui/MachineToggleButton.java` | 侧面配置窗口里的每机开关（悬停显示功能与当前状态）。 |
| `client/gui/CrystalChildAdder.java` | 给 Mixin 用的桥接口：暴露 `GuiElement#addChild`（protected + 泛型），供 `GuiElementAccessor` 实现。 |
| `client/tooltip/CrystalMultiplierUpgradeTips.java` | **仅 1.20.1**：`ItemTooltipEvent` 解释 Mekanism 的速度卡 / 能量卡在本机上的效果。 |

### 2.11 `compat` —— 可选模组集成（全部 compileOnly，运行时检测）

| 文件 | 干什么的 |
| --- | --- |
| `compat/ae2/Ae2Compat.java` | AE2 直连的门面：`insert`（把产物塞进邻近 ME 网络，支持 simulate）与 `drainOutput`（把输出槽里残留的产物往网络里推）。AE2 不存在时安全返回。 |
| `compat/ae2/Ae2Output.java` | 真正干活的那个：每 tick 收集机器六个邻居里所有 `IInWorldGridNodeHost` 的已启动网格（按网格身份去重），依次做 `MEStorage#insert`；前一个满了会落到下一个。不缓存 MEStorage，避免断网后吞物品。 |
| `compat/ae2/AeOutputCapable.java` | 机器侧接口（`aeStoredCount` / `aeShrinkStored` / `getInputSlot` / `getOutputSlot`）：增殖机与处理机都实现它，AE2 门面只认这个接口。 |
| `compat/jei/CrystalMultiplierJeiPlugin.java` | JEI 入口（JEI 自己按字节码扫描发现），注册两个 recipe category。 |
| `compat/jei/CrystalMultiplicationRecipeCategory.java` | 增殖配方 JEI 页。 |
| `compat/jei/ProcessingRecipeCategory.java` | 处理配方 JEI 页。 |
| `compat/emi/CrystalMultiplierEmiPlugin.java` | EMI 入口（注解发现）。 |
| `compat/emi/CrystalMultiplicationEmiRecipe.java` | 增殖配方 EMI 页。 |
| `compat/jade/CrystalMultiplierJadePlugin.java` | Jade 入口。 |
| `compat/jade/CrystalMultiplierJadeProvider.java`（1.20.1）/ `CrystalMultiplierBlockComponentProvider.java`（1.21.1） | Jade 方块信息（并行数、进度、耗能等）。 |
| `compat/kubejs/CrystalMultiplierKubeJSPlugin.java` | KubeJS 配方 schema（`kubejs.plugins.txt` 里声明类名，由 KubeJS 反射加载）。 |

### 2.12 `mixin` —— 字节码补丁（列表见 `resources/crystal_multiplier.mixins.json`）

| 文件 | 干什么的 |
| --- | --- |
| `EjectorMixin.java` | 只对本模组的水晶增殖机生效：`ejectEveryTick` 开启时把 Mekanism ejector 的 `tickDelay` 清零（默认 10 tick 弹一次）。其它 Mekanism 机器不受影响。 |
| `GuiElementAccessor.java` | accessor mixin：暴露 `GuiElement#addChild`，给 `CrystalChildAdder` 实现。 |
| `GuiSideConfigurationMixin.java` | 往 Mekanism 侧面配置窗口里加增殖机的 AE 开关那个按钮（1.20.1 / 1.21.1 签名不同，两版各一份）。 |
| `GuiSideConfigurationProcessingMixin.java` | 同上，处理机的按钮。 |
| `ItemStackMixin.java` | **仅 1.20.1**：让 ItemStack 的 NBT / 网络包能存超过 127 的数量。 |
| `FriendlyByteBufMixin.java` | **仅 1.20.1**：网络包里的物品数量写 VarInt（原版是单字节）。 |

### 2.13 `debug` —— 调试

| 文件 | 干什么的 |
| --- | --- |
| `CrystalMultiplierDebug.java` | `debugMode` 打开时把增殖机状态（配方、并行、进度、能量、槽位）打印成一行日志。 |
| `ProcessingDebugCommand.java` | **仅 1.20.1**：调试命令，用与漏斗相同的物品处理器给已放置的处理机喂物品（给无头集成测试用）。 |

---

## 3. 运行时流程（改逻辑前先看这里）

### 3.1 增殖机一个 tick（`CrystalMultiplierBlockEntity#onUpdateServer`）

1. `findRecipe()`：按种子槽物品匹配 `CrystalMultiplicationRecipe`（经 `SeedRecipeMemo` 缓存）；充电槽先 `fillContainerOrConvert()` 搬一次能量；
2. `seedValid = !seed.isEmpty() && seedCount >= perParallel`；`perParallel` 来自配方，0 则用配置 `crystalsPerParallel`；
3. `MultiplierMath.parallelLanes(...)` → `parallelism`（种子数 ÷ 每并行数量 × 速度卡系数，封顶 `maxParallel`）；
4. 有配方且能工作时：`MultiplierMath.itemsPerBatch` 得本批产物数量，`canAccept` 判定（AE 模拟插入 → 输出槽模拟插入）；
5. `MultiplierMath.batchTicks` / `energyPerTick` 得本批耗时与每 tick 耗能；
6. 从能量容器按 `min(energyPerTick, 存量)` 抽能，`progress += paid / energyPerTick`；`progress >= ticksRequired` 时清零并 `pushResult`（先 AE，再输出槽，真走了货才响一声）；
7. 比较器信号变化时通知（`lastComparatorSignal` 缓存），`Ae2Compat.drainOutput(this)`，最后 `ejectorComponent.tickServer()`（把产物弹到相邻容器）。

### 3.2 处理机一个 tick（`ProcessingMachineBlockEntity#onUpdateServer`）

1. `updatePower()`（红石）+ `refreshEnergyUpgrades()`（能量卡数变了才刷新能量容器上限）；
2. 对每一列 `tickColumn`：`findRecipeMemoized`（输入没变就复用上次结果，RecipeManager 换实例时清缓存）→ `canAccept`（AE 模拟 / 输出槽模拟）→ `ProcessingMath.ticksRequired` / `energyPerTick` → 抽能 → 推进度 → 完成时 `consumeInput(1)` + `pushResult`；
3. 整体有列动了就 `setActive`；比较器变化通知；`Ae2Compat.drainOutput`；`ejectorComponent.tickServer()`。

### 3.3 合成机一个 tick（`CraftingMachineBlockEntity#onUpdateServer`）

1. `updatePower()`；`autoInput` 开启时每 10 tick 从相邻容器自动补货（按锁定模板）；
2. `tickCrafting`：`refreshRecipeCache`（只有 `gridVersion` 变化才重新匹配原版配方）→ 进度 +1，满 5 tick 执行一次 `craft`（消耗网格 + 输出）；
3. `ejectorComponent.tickServer()`。

### 3.4 数据包重载 → 自动配方

`AddReloadListenerEvent`（入口类 `onAddReloadListeners`）→ `AutoCrystalRecipes(event.getServerResources().getRecipeManager())` 与 `AutoProcessingRecipes(...)`。两个 `SimplePreparableReloadListener` 在 `apply` 里扫描 `BuiltInRegistries.ITEM` / 外部配方 JSON，按规则生成 `crystal_multiplication` / `processing` 配方。

### 3.5 侧面配置窗口的 AE 开关

`GuiSideConfigurationMixin`（增殖机）/ `GuiSideConfigurationProcessingMixin`（处理机）在 Mekanism 的侧面配置窗口构造末尾加按钮（`AeOutputButton` / `ProcessingAeOutputButton`，通过 `CrystalChildAdder` 调 `addChild`）→ 点击发原版 `clickMenuButton` → `Menu#clickMenuButton` → `BlockEntity#setAeOutput` → 状态用 Mekanism container tracker（`SyncableBoolean`）同步回客户端。

---

## 4. 常见改动去哪改

| 想改什么 | 改哪里 |
| --- | --- |
| 档位数值（速度、缓存、槽数、堆叠上限） | `machine/common/CrystalTier.java` |
| 方块注册名 / 属性 / 升级链 / 能量配置 | `registry/ModRegistry.java` 的 `registerCrystalMultipliers` / `registerProcessingMachines` |
| 增殖机并行 / 耗时 / 耗能公式 | `machine/multiplier/MultiplierMath.java`（调用点在 `CrystalMultiplierBlockEntity#onUpdateServer`） |
| 处理机每列耗时 / 耗能公式 | `machine/processor/ProcessingMath.java`（调用点在 `ProcessingMachineBlockEntity#tickColumn`） |
| 配置项 | `config/CrystalMultiplierConfig.java` + 语言文件 `assets/crystal_multiplier/lang/{zh_cn,en_us}.json` |
| 自动配方规则（哪些物品会生成配方） | `recipe/auto/AutoCrystalRecipes.java` |
| AE2 压印器配方镜像规则 | `recipe/auto/AutoProcessingRecipes.java` |
| 增殖机是否把产物送进 ME 网络 | `compat/ae2/Ae2Compat` + `Ae2Output` |
| GUI 布局 | `client/screen/` 下的三个屏幕类；处理机列坐标在 `machine/processor/ProcessingLayout.java` |
| 侧面配置窗口里的按钮 | `client/gui/` + 两个 `GuiSideConfiguration*Mixin` |
| 新增一个可选模组兼容 | 新建 `compat/<模组>/...`，从 `compat/ae2/Ae2Compat` 的写法（公开门面 + 内部实现 + 运行时检测）抄结构 |
| 新配方 JSON | `src/main/resources/data/crystal_multiplier/recipe(s)/crystal_multiplication/` 或 `.../processing/`（1.21.1 目录名是单数 `recipe`） |
| 语言 / 贴图 / 模型 / 战利品表 | `src/main/resources/assets/` 与 `data/`（两版各自一份，资源结构一致） |
| 新 Mixin | `mixin/` 新类 + 在 `resources/crystal_multiplier.mixins.json` 登记 |

---

## 5. 两版差异一览（两版目录结构相同，只有这些地方不同）

| 方面 | 1.20.1（Forge 47.2.0，Java 17） | 1.21.1（NeoForge 21.1.249，Java 21） |
| --- | --- | --- |
| 入口构造 | `CrystalMultiplierMod()`：`ModLoadingContext` 注册配置，`FMLJavaModLoadingContext#getModEventBus` | `CrystalMultiplierMod(IEventBus modBus, ModContainer container)`：`container.registerConfig(...)` |
| 事件总线类 | `net.minecraftforge.*`（`MinecraftForge.EVENT_BUS`） | `net.neoforged.*`（`NeoForge.EVENT_BUS`） |
| 能量类型 | `FloatingLong` | `long` |
| 升级配置 | `withSupportedUpgrades(EnumSet.of(...))` | `withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)` |
| 方块实体类型注册 | `BLOCK_ENTITIES.register(block, Supplier, tickServer, tickClient)` | `BLOCK_ENTITIES.mekBuilder(block, Supplier).serverTicker(...).clientTicker(...).build()` |
| 大堆叠（>127） | `mixin/ItemStackMixin` + `mixin/FriendlyByteBufMixin` 让 ItemStack 的 NBT / 网络包能存超过 127 的数量 | 不需要 Mixin（1.21 的数量本身是 int）；超出物品自身堆叠上限的部分由 `CrystalSlot` 自己的 `extra` 暂存并随槽位 NBT 序列化 |
| 升级卡提示 | `client/tooltip/CrystalMultiplierUpgradeTips` | 无该文件 |
| 调试命令 | `debug/ProcessingDebugCommand`（入口类注册） | 无 |
| Jade 提供器类名 | `compat/jade/CrystalMultiplierJadeProvider` | `compat/jade/CrystalMultiplierBlockComponentProvider` |
| Mixin 兼容级别 | `JAVA_17` | `JAVA_21` |
| 资源目录 | `data/crystal_multiplier/recipes/...`（复数） | `data/crystal_multiplier/recipe/...`（单数） |
| 元数据 | `META-INF/mods.toml` | `META-INF/neoforge.mods.toml` |

---

## 6. 资源文件（两版 `src/main/resources/` 各一份）

| 路径 | 内容 |
| --- | --- |
| `assets/crystal_multiplier/lang/zh_cn.json` / `en_us.json` | 全部语言键（方块名、配置项、GUI 文字、提示） |
| `assets/crystal_multiplier/blockstates/*.json` | 九种机器的方块状态（active / facing 等） |
| `assets/crystal_multiplier/models/block/*.json`、`models/item/*.json` | 方块 / 物品模型（`machine_base` 是共用底模） |
| `assets/crystal_multiplier/textures/block/machine/` | 机器贴图（`*_front`、`*_front_active` 及 mcmeta 动画帧、侧面、顶面） |
| `assets/crystal_multiplier/textures/gui/` | JEI 分类用的小图标与箭头 |
| `data/crystal_multiplier/recipe*/` | 手写配方（增殖 / 处理 / 机器本身）；1.20.1 是 `recipes`，1.21.1 是 `recipe` |
| `data/crystal_multiplier/loot_table*/`、`advancement*/` | 各机器方块的掉落表与配方解锁进度 |
| `data/minecraft/tags/` | `mineable/pickaxe`、`needs_iron_tool` 等标签 |
| `data/crystal_multiplier/tags/` | 本模组标签（若有） |
| `META-INF/mods.toml` / `neoforge.mods.toml`、`pack.mcmeta`、`META-INF/LICENSE` | 模组元数据 |
| `crystal_multiplier.mixins.json` | Mixin 配置（`package` 固定为 `cn.furina.crystalmultiplier.mixin`） |
| `kubejs.plugins.txt` | 声明 `compat/kubejs/CrystalMultiplierKubeJSPlugin` 由 KubeJS 加载 |

---

## 7. 工程 / 工具 / 构建

| 路径 | 干什么的 |
| --- | --- |
| `.github/workflows/build.yml` | CI：javac 不跑，直接 Gradle。两个 job 并行构建（1.20.1：JDK17 + ForgeGradle；1.21.1：JDK21 + moddev），跑下面的 Python 检查；打 `v*` tag 时用两版 jar 建单个 Release。 |
| `tools/fetch_libs.sh` + `tools/libs.txt` | 下载 compileOnly 依赖 jar 到各工程 `libs/`（Mekanism / AE2 / JEI / EMI / Jade / KubeJS） |
| `tools/build.sh` | 1.20.1 的离线 javac 构建链（Gradle 不可用时的兜底） |
| `tools/check_java.py` | 本地 javac 静态检查（1.20.1 树） |
| `tools/test_assets.py` / `test_lang.py` / `test_processing_recipes.py` / `test_recipes.py` / `test_datapack_example.py` / `test_multislot.py` | 资源 JSON、语言键、配方镜像、示例数据包、大堆叠的离线测试 |
| `tools/test_math.py` | 纯计算单元测试：javac 独立编译 `MultiplierMath` / `ProcessingMath`（同时守住「这两个类不能引入 Minecraft 依赖」），断言并行线数 / 批次耗时 / 每 tick 耗能 / 速度卡移位等公式；两版副本必须一致 |
| `tools/test_arch.py` | 结构守卫：源码里的每个类都在本文件登记过、本文件提到的每个类都真实存在、包名只允许出现在约定模块里、两版目录结构差异只允许白名单内的项 |
| `tools/api_push.py` / `gh_release.py` / `pull_release.py` / `release*.sh` | 发版脚本（旧本地流程，CI 上线后仅兜底） |
| `versions/1.21.1/` | 1.21.1 NeoForge 独立 Gradle 工程（moddev 2.0.144） |
| `build.gradle`（根） | 1.20.1 Forge 工程（ForgeGradle 6），`version` 必须与 1.21.1 的 `mod_version` 同步 |

发版前检查：`CHANGELOG.md` 补该版本条目；两个工程的版本号同步；推 tag 触发 CI。

---

## 8. 本次重构改了什么（2.1.1 → 2.2.0）

- 拆掉 `content/` 大杂烩包，按模块归位：
  - 机器类 → `machine/multiplier`、`machine/processor`、`machine/crafter`
  - 档位枚举 → `machine/common`
  - 配方数据类型 → `recipe`，自动配方生成 → `recipe/auto`
  - AE 输出接口 `AeOutputCapable` → `compat/ae2`
  - 调试类 → `debug`
  - 菜单类跟着各自的机器走（原 `menu/` 包撤销）
  - 客户端：屏幕 → `client/screen`，事件订阅 → `client/event`，提示 → `client/tooltip`
- 主类 `CrystalMultiplierMod` 从 260~296 行瘦身到入口：注册表整体搬到 `registry/ModRegistry`，并把原来的大 static 块按机器拆成 5 个语义化方法（`registerCrystalMultipliers` / `registerRecipes` / `registerProcessingMachines` / `registerCraftingMachine` / `registerCreativeTab`）。
- 增殖机的种子→配方查找缓存抽成 `machine/multiplier/SeedRecipeMemo`（每 tick 不再全量扫配方，与处理机的 `ColumnRecipeMemo` 同款）。
- 自动配方的 1.20.1 版改为读取 `crystalsPerParallel` 配置（此前写死 16，与 1.21.1 不一致）；候选循环补 covered 去重。
- AE 回网支持多个相邻 ME 网络（按网格去重，第一个满了尝试下一个）。
- 处理机的每列配方查找缓存抽成 `machine/processor/ColumnRecipeMemo`（包内可见的辅助类）。
- 清理 1.21.1 移植期遗留的 `TODO(1.21.1)` 验证注记（相关调用已由 CI 编译验证）与 3 个未使用的私有常量。
- 处理机 GUI 的布局常量与坐标计算抽成 `machine/processor/ProcessingLayout`（屏幕 / JEI / 自动配方日志 / 方块实体共用）。
- 新增 `tools/test_math.py`（纯计算单元测试）与 `tools/test_arch.py`（结构守卫），并接入 CI。
- 清理两版未使用的 import（1.20.1 34 处、1.21.1 26 处）。
- 纯数值计算抽成独立类：`machine/multiplier/MultiplierMath`（并行线数 / 批次耗时 / 每 tick 耗能）、`machine/processor/ProcessingMath`（每列耗时 / 耗能）。方块实体只负责读状态、调计算、写状态。
- `CrystalSlot` 的文档写清了 1.20.1 / 1.21.1 两种大堆叠实现方式（Mixin vs slot 自带 extra）。
- 删除死代码：`client/texture/RandomSideTextures`、`client/texture/SideFaceAssignment`（自 2.0.13 起已不再注册动态贴图，两个文件没有任何引用）以及只测它们的 `tools/test_faces.py` 和 CI 里对应的一步。
- 其余逻辑、注册名、NBT 键、配置键、语言键 **保持不变**（向后兼容旧存档与整合包配置）。
