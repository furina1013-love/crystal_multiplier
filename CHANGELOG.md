# 更新记录

> 每个版本的更新内容都写在这里。发布 Release 时，流水线会自动取对应版本的这一段作为 Release 正文，
> 所以这里写的就是玩家在 GitHub 上看到的内容。更早的版本见 README 的更新记录。

## 1.12.0 — 2026-11-29

**按库存自动启停**（需要连着 AE2 网络，配合机器侧窗里的 AE 开关）：

- `stockStopEnabled` + `stockStopThreshold`（默认 1000）：网络里配方产物达到阈值就暂停开新批次，
  正在跑的一批会做完，不会浪费材料；
- `stockStartEnabled` + `stockStartThreshold`（默认 500）：库存降到阈值以下才恢复生产；
  两个阈值合成一个回差区间，机器不会在阈值附近来回抖动；
- `stockStopItems` / `stockStartItems`：留空 = 自动监听每台机器配方自身的产物（推荐），
  也可以手动指定要盯的物品 id；
- 没连网络时该门控完全失效，机器照常运行；不装 AE2 无任何影响。

六项新配置全部带中英文说明（配置界面和 `latest.log` 里可见）。

## 1.11.0 — 2026-11-29

**性能**：侧面贴图 quad 缓存——不再每帧重建面数据，摆一墙机器时渲染开销大幅下降；AE 直连加「上次成功面」提示，线缆位置没变时每 tick 只查一个邻居（`MEStorage` 依然不缓存，断网绝不吞物品）。

**黑名单**：`autoRecipeBlacklist` 支持三种写法：精确 `modid:item`、通配 `modid:*`、标签 `#namespace:path`；注册表扫描与外部镜像配方共用同一判定。

**KubeJS 集成**：装了 KubeJS 后可以直接写
`event.recipes.crystal_multiplier.crystal_multiplication(输出, 种子, 能耗, 时间)`，两版（Forge / NeoForge）各自适配了 KubeJS 2001 与 2101 的 API；不装 KubeJS 完全不受影响。

## 1.10.7 — 2026-11-29

**修复 1.21.1 启动时的崩溃**：1.21.1 里 `ModelResourceLocation` 改成了 record，**不再继承**
`ResourceLocation`；1.10.6 把烘焙表强转成 `Map<ResourceLocation, BakedModel>` 后取键，触发
`ClassCastException: ModelResourceLocation cannot be cast to ResourceLocation`，模型烘焙事件直接抛异常。

现在不再做跨类型强转：按键对象本身取 id —— 1.20.1 走 `ResourceLocation`，1.21.1 走
`ModelResourceLocation.id()`，取不到再退回解析 `命名空间:路径#variant`。1.20.1 不受这个崩溃影响。

## 1.10.6 — 2026-11-29

**真正修复侧面随机贴图**：1.19 之后烘焙模型表是以 `ModelResourceLocation`（模型路径 + variant 字符串）
为键的，而之前的代码拿普通 `ResourceLocation` 去查表——`equals` 会连 variant 一起比较，永远查不到，
所以模型**从来没被替换过**（1.10.4 修的是贴图 id 格式，是必要但不充分的一步）。

现在改为按键的「命名空间 + 路径」扫描本模组所有机器模型并包裹；贴图挑选也改成**第一次渲染时懒加载**，
确保方块图集已经 stitch 完成，并跳过取不到精灵的贴图。日志会打印：包裹了几个模型、候选/可用贴图数量、
最终五面各用了哪张——进游戏看 `latest.log` 就能确认。

## 1.10.5 — 2026-11-28

**发布流程改进（无游戏内改动）**：版本更新内容统一写在仓库根目录的 `CHANGELOG.md`，打 tag 后由流水线
自动取对应段落作为 GitHub Release 正文；新增 `tools/pull_release.py`，构建完成后一条命令把两个 jar
和校验和拉到本地 `dist/`。jar 内容与 1.10.4 相同。

## 1.10.4 — 2026-11-28

**修复侧面贴图不生效**：1.10.0 起把模型贴图写成了 `textures/...png` 文件路径，而方块图集只认精灵名
（`modid:block/x`），导致每一面都取不到、静默回退成本体贴图。现在直接用模型里的精灵名
（`PICK_VERSION=3`，旧配置会自动重抽一次）；没有 `cullface` 的面也会换贴图（它们从 `direction=null`
那批 quad 返回，之前被漏掉）。抽中的五张会打进日志，方便排查。

**配方黑名单改为「任一命中即排除」**：命名空间黑名单、模组未安装、可放置方块、
工具/武器/盔甲（类判断 + 原版标签 + `c:tools` / `forge:tools` 系列标签）、种子类名字，
命中任意一条都不会生成配方；新增配置 `autoRecipeBlacklist`（一行一个 `modid:item`）可手动追加，
外部镜像配方（闪电科技等）同样套用这套过滤。

## 1.10.3 — 2026-11-28

**汉化补全**：中文语言文件现在是纯中文（方块名 / 物品栏名去掉英文括注），修正粉化跳过项的旧说明与
AE 提示，输出槽 tooltip 补上「在侧面配置里打开 AE 开关」；顺带修掉两个占位符 bug
（1.20.1 的「并行数」提示第二个占位符没填、1.21.1 的同一提示完全不传值）。新增 `tools/test_lang.py`
并在 CI 里执行。

## 1.10.2 — 2026-11-28

**默认保留粉化配方**：`compatSkipKeywords` 默认改为空列表，闪电科技的 `dust` 配方也会被镜像，
机器可以增殖水晶粉；不想要就在配置里填 `dust`。配方镜像日志改为一行列出全部被镜像的物品 id。

**侧面分配逻辑可测**：五个非正面面的分配抽到无 Minecraft 依赖的 `SideFaceAssignment`，
新增两个测试脚本 `tools/test_faces.py`（面分配不变量）与 `tools/test_recipes.py`（镜像/黑名单集成测试），
前者已接入 CI。

## 1.10.1 — 2026-11-28

**配方动态兼容**：不再写死模组名与数值。新增 `compatRecipeTypes`（默认 `ae2lt:crystal_catalyzer`），
把列出的所有模组 / 数据包同类型配方逐条镜像成本机配方：`output` 的物品与数量 = 种子与单批产量、
`energyPerCycle` = 每批耗电、自带的 `time`（没有就用 `compatTicksPerCycle`，默认 20）= 耗时；
`compatSkipKeywords` 用来跳过指定子目录。闪电科技、它的分支、以及照这个格式写自制配方的整合包
都能直接适配，源模组没装时这些配方本来就不存在。

已在真实专用服验证：数据包里放一条 `fakemod:crystal_catalyzer` 配方会被镜像成 1 条，
`dust/` 下的被正确跳过。

## 1.10.0 — 2026-11-28

**AE 输出改为按机器开关**：打开机器的侧面配置窗口，点右上角（自动弹出按钮下面）的 `AE` 按钮即可；
开启且贴着 AE2 网络时，产物**不经过产物槽**，产出瞬间直接进 ME 网络，网络不收的部分才落回输出槽。
全局配置 `aeOutput` 已删除。

**侧面随机贴图改为从真实的水晶块模型取面**：解析 `models/block` 里名字含 crystal / quartz / gem /
shard / budding 的模型，用它们引用的贴图，五个面尽量不重复（不足才重复）。

**配方不再局限于 AE 生态**：任何模组里 id 带 `crystal` 的纯物品都会自动生成配方；
装了 AE2 闪电科技（`ae2lt`）时直接读它的水晶催化器配方。

## 1.9.0 — 2026-11-27

新增 **AE2 产物回网**（参考资源蜜蜂：创世）：贴着机器的线缆 / 接口会让产物先写进 ME 网络。

修复 **动态贴图**：1.8.x 的 `*_front_active.png` 七帧完全相同、游戏里是静止的，现按档位染色重画成
7 帧呼吸 + 斜向流光循环。

**去掉产物弹出的粒子**，只保留限频音效。
