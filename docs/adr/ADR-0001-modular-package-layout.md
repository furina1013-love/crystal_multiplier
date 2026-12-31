# ADR-0001：2.2.0 模块化包结构

- 状态：已采纳（2026-12-31）
- 影响范围：两版源码树（1.20.1 Forge / 1.21.1 NeoForge）的全部 Java 包名；注册名、NBT 键、配置键、语言键、配方 id 不变
- 相关：`ARCHITECTURE.md`、`tools/test_arch.py`

## 背景

2.1.1 的源码把 14 个类堆在 `content/` 里（方块、方块实体、槽位、配方数据类型、自动配方生成、调试工具混住），
主类 `CrystalMultiplierMod` 296 行里塞着整套注册表（静态块 160 余行），并行数 / 耗时 / 耗能公式散落在
600~850 行的 BlockEntity 的 tick 方法里，另有 2 个自 2.0.13 起就不再注册的死类。模块边界只能靠翻代码猜。

## 决策

1. **包 = 模块**，按三台机器 + 配方 + 客户端 + 兼容 + Mixin + 调试拆分：
   `machine/{common,multiplier,processor,crafter}`、`recipe{,/auto}`、`client/{event,screen,gui,tooltip}`、
   `compat/{ae2,emi,jade,jei,kubejs}`、`mixin`、`debug`；菜单类跟着各自的机器走；`AeOutputCapable` 归 `compat/ae2`。
2. **注册集中在一个类** `registry/ModRegistry`：Mekanism 的 `BlockTypeTile` 构建时要引用方块实体与菜单的注册对象，
   这些对象只有在同一轮注册里先后创建才能拿到，所以仍放在同一个类里，但拆成 5 个语义化方法；
   入口 `CrystalMultiplierMod` 只留 @Mod、配置、事件装配。
3. **纯数值计算抽成独立类** `machine/multiplier/MultiplierMath` 与 `machine/processor/ProcessingMath`：
   零依赖、可单独 javac 编译与单测；BlockEntity 只读状态、调计算、写状态。
4. **GUI 布局单独成类** `machine/processor/ProcessingLayout`（列坐标、槽位行、GUI 宽度），
   屏幕 / JEI / 自动配方日志 / 槽位初始化共用同一份数字。
5. **结构有守卫**：`tools/test_arch.py` 检查「新包必须登记、每个类必须写进 ARCHITECTURE.md、两版差异只允许白名单」；
   `tools/test_math.py` 用 javac 独立编译两个数学类并断言公式。两者都进 CI。

## 备选方案

| 方案 | 为什么不选 |
| --- | --- |
| 只改注释、不动包名 | 模块边界依旧靠猜，和「标准模块化」的目标不符 |
| 每个注册类型一个类（ModBlocks / ModBlockEntities / ModContainers …） | 会踩静态初始化顺序：方块类型在构建期就要拿方块实体注册对象 |
| 把 1.20.1 与 1.21.1 合并成多版本工程（共享 common 源码集） | Forge 与 NeoForge 的 API 差异遍布每个类，构建脚本也要重写；两棵树同步改已经够用（IDEAS.md 也列为「明确不做」） |
| 顺便改注册名 / NBT 键 / 配置键 | 会破坏旧存档与整合包配置，属于行为变更，不做 |

## 后果

- 好处：职责一目了然（见 `ARCHITECTURE.md`），改公式只需看两个 Math 类，改布局只看 ProcessingLayout，注册链一眼看完；
  数学类可单测，结构由脚本守住。
- 代价：包名变了 —— 本模组没有对外公开的 Java API（`compat/*` 是内部集成类，被注解 / 配置文件按类名加载的
  `KubeJS` 插件、Mixin 配置、`kubejs.plugins.txt` 都已同步更新）；`tools/patches/` 里的历史补丁脚本引用的旧包名
  不再适用，仅作历史留存。
- 不做：BlockEntity 内仍是完整状态机（进度数组、能量、槽位都在同一个类里），本轮不把状态类再拆细，
  避免在没有游戏内验证的前提下改动 tick 行为。
