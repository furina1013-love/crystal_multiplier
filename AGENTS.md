# AGENTS.md

给接手本仓库的 AI 助手 / 贡献者的最短规则。

## 先读什么

1. [`ARCHITECTURE.md`](ARCHITECTURE.md) —— 每个包、每个类、每个资源文件是干什么的（唯一结构索引，改代码前先看）。
2. [`项目交接.md`](项目交接.md) —— 用户长期要求、构建 / 发版流程、踩过的坑。
3. `CHANGELOG.md` 顶部 —— 最近一版的变更与验证方式。

## 结构规则

- 包 = 模块：`machine/{common,multiplier,processor,crafter}`、`recipe{,/auto}`、`client/{event,screen,gui,tooltip}`、
  `compat/{ae2,emi,jade,jei,kubejs}`、`mixin`、`debug`、`registry`、`config`。**不要再新建 `content/` 之类的杂物包。**
- 纯数值公式放在 `MultiplierMath` / `ProcessingMath`（零依赖，可单测）；GUI 布局数字放 `ProcessingLayout`。
- 注册对象只在 `registry/ModRegistry` 里创建，其它包只读。
- 新增 / 移动 / 删除类或资源后，同步更新 `ARCHITECTURE.md`（`python3 tools/test_arch.py` 会检查）。
- 两版目录结构必须一致：1.20.1 在 `src/main/java`，1.21.1 在 `versions/1.21.1/src/main/java`；
  允许的差异只有 `tools/test_arch.py` 里白名单列出的那几个文件。

## 行为兼容红线

注册名、方块 id、配方 id、NBT 键、配置键、语言键不改；机器行为改动必须能说清依据。

## 验证

- 沙箱里 Gradle 不可用，**构建与测试靠 GitHub Actions**：提交推送到 `main` 即触发（`.github/workflows/build.yml`，两版并行构建 + `tools/` 下的 Python 检查）。
- 只有 1.21.1 树可以做本地 javac 自检（依赖来自 `_private` 与本机缓存，非标准）；1.20.1 只能靠 CI。
- 提交前至少跑：`python3 tools/test_math.py`、`test_arch.py`、`test_assets.py`、`test_lang.py`、`test_datapack_example.py`。

## 成品

每次 CI 构建成功后，**把两版成品拉到本地 `dist/`**（用户的长期要求）：

```
python3 tools/pull_artifacts.py                 # 最近一次成功的 main 构建
python3 tools/pull_artifacts.py --run <id>      # 指定 Actions run
python3 tools/pull_artifacts.py --sha <commit>  # 指定提交
```

脚本会下载两个 Actions artifact 并把 `crystal_multiplier-<版本>-mc1.20.1.jar` / `-mc1.21.1.jar` 解到 `dist/`，打印大小与 sha256。

## 发版

改两个工程的版本号（根 `build.gradle` 的 `version` 与 `versions/1.21.1/gradle.properties` 的 `mod_version`）→ 在 `CHANGELOG.md` 顶部写该版本条目 → 提交 → 打 tag（`vX.Y.Z`）→ 推 tag，CI 会建一个包含两版 jar 的 Release。
