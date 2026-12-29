# 阶段 A 变更说明（止血）

> 范围：`docs/架构优化方案.md` 里 P0-1 / P0-2 / P0-3 三项，对应 `docs/阶段A实施清单.md` 的 A1 / A2 / A3。
> 结论：**没有改任何界面**（布局、颜色、字号、焦点链、导航结构全部未动），只动状态管理、启动时序与存储格式。

## 1. 一句话

把三处会「悄悄丢东西」的地方补上：练习中途丢整轮进度、启动期主线程被字典解析堵住、进度文件没有版本号。

## 2. 变更概览

| 编号 | 主题 | 用户能感知到什么 | 代码规模 | 风险 |
|---|---|---|---|---|
| A1 | 练习页会话状态保存 | 电视盒子把应用切走后回来，**还在原来那道题**，答对数、已答记录都在 | 2 改 1 增 | 中（涉及恢复路径分支） |
| A2 | 启动期字典异步预加载 | 首屏更快出画面；第一次进拼音/英语/识字最多等约 1.4 s（通常无需等） | 3 改 | 中（唯一涉及并发） |
| A3 | 进度版本与迁移 | 以后升级版本，**老用户几个月的学习记录不会错位** | 2 改 1 增 | 低（纯数据层 + 单测覆盖） |
| — | 顺带修复 | 半场记录与结算记录不再重复计入家长报告 | 1 改 | 低 |

规模：**9 个文件修改（+515 / −69）、3 个文件新增（536 行）**，另新增 2 条依赖。

## 3. 变更明细

### 3.1 A1 练习页会话状态保存

**问题**：`PracticeFragment` 的 `session` / `questions` / `index` / `answerLog` 全是实例字段，全类没有 `onSaveInstanceState`。进程被回收（电视盒子上很常见）后回来从第 1 题重来，答对数和复盘记录一起丢。

| 文件 | 变更 |
|---|---|
| `ui/math/PracticeSessionViewModel.java`（新增，157 行） | 以 `SavedStateHandle` 为唯一真源，存 `started / mode / title / questions / index / correct / answered / settled / answerLog / seed / focusId` 共 11 个键 |
| `model/Question.java` | `Question`、`ComposeTree`、`ClockFace` 实现 `Serializable`（`serialVersionUID = 1L`） |
| `model/ProgressData.java` | `AnswerSnapshot` 实现 `Serializable` |
| `ui/math/PracticeFragment.java` | `onViewCreated` 按 `vm.started()` 分流；新增 `restoreSession()`；拆出 `beginQuestion()`；`finishSession(settle)` 改为幂等 |
| `app/build.gradle` | 新增 `lifecycle-viewmodel` / `lifecycle-viewmodel-savedstate` 2.6.2 |

**为什么存整轮题目而不是存 seed 重放**：出题用的是「答题过程中会变的自适应难度」，同样的 seed 重放必然得到不同的题；识字复习还依赖当天日期。10 道题序列化后约 4 KB，远低于 Bundle 上限。

**恢复语义**：
- 答到一半 → 重画当前题（快照已在 `answerLog` 里，不重复插入）；
- 已进结算页 → 只重画结果卡，**不重复写复盘记录、不重复发星**；
- 恢复后「再来一轮」「返回」均正常工作。

### 3.2 A2 启动期字典异步预加载

**问题**：`MainActivity.onCreate` → `AppGraph.get()` → 三个 Repository 构造函数同步读 14 个 assets JSON（184 KB），全部压在主线程。

| 文件 | 变更 |
|---|---|
| `App.java` | 启动即 `AppGraph.get(this)`，让预加载尽早开始 |
| `data/AppGraph.java` | 构造函数只建数学引擎（19 个纯 `new`）；语言学科装配经 `Looper.myQueue().addIdleHandler`（首帧后）→ 单线程池；新增 `awaitReady(ms)` 门禁与耗时日志 |
| `core/engine/QuestionEngine.java` | 新增 `registerAll(List)`；`register / generatorOf / allGenerators / setWeight / applyWeakWeights / next / levelOf` 全部 `synchronized` |
| `ui/math/PracticeFragment.java` | 非数学学科进页前 `awaitReady(3000)`，避免学科池为空时 fallback 到全量池（会把数学题塞进英语练习且不报错） |

**两个实测结论决定了实现方式**：
1. 在进程启动瞬间就丢线程后台解析，冷启动反而从 7.3 s 涨到 9.5 s —— 后台 dex 校验、Gson 类加载与首帧布局预加载抢同一批 CPU；改到首帧之后启动就回到基线。
2. 进度 JSON 已涨到 128 KB / 3.1 万字符，而旧逻辑「先解析读版本、再解析成对象」把这份开销付了两遍 —— 现在只解析一次，实测 146 ms。

### 3.3 A3 进度版本与迁移

**问题**：`ProgressData` 整个塞进一个 SharedPreferences key，每次答题全量重写，且没有 `schemaVersion`。下一版改字段时，老用户几个月的学习记录会静默错位。

| 文件 | 变更 |
|---|---|
| `model/ProgressData.java` | 新增 `SCHEMA_VERSION = 2` 与 `schemaVersion` 字段；`deepCopy()` 带上版本 |
| `data/ProgressMigrator.java`（新增，206 行） | 纯 Java：`versionOf(JsonElement)` / `migrate(JsonElement, from)` 均有字符串重载，避免「解析 → 转字符串 → 再解析」 |
| `data/ProgressStore.java` | `load()` 重写：单次解析 → 判版本 → 迁移并立即落盘 → 反序列化 |
| `app/src/test/.../ProgressMigratorTest.java`（新增，173 行） | 10 条 JVM 单测（无版本 / v1→v2 / 记录截断 / 难度归一 / 非法 JSON / 空串 / 超前版本） |

**三道保护**（都在 `ProgressStore#load`）：

| 情况 | 处理 |
|---|---|
| 版本落后 | 先备份原文为 `progress_json_backup_v1`，再逐级迁移，迁移结果立即写回（下次启动就是新版） |
| 版本超前（装过新版本又降级） | 备份为 `progress_json_backup_future`，按新用户重建，不让旧代码去猜新结构 |
| JSON 损坏 | 备份为 `progress_json_backup_corrupt`，重建空数据，绝不让异常冒到构造函数（否则单例会永久初始化失败） |

### 3.4 顺带修复（A1 引入的隐患）

会话可恢复之后，`onDestroyView` 里那条「中途退出写一条复盘记录」会与结算记录重复。原判断只有 `isChangingConfigurations()`，拦不住「开发者选项：不保留活动」和系统重建 activity 两种情况：

```java
boolean leavingForGood = isRemoving() || (getActivity() != null && getActivity().isFinishing());
if (!settled && answeredCount > 0 && !configChange && leavingForGood) {
    writeRecord(answeredCount);
}
```

另修正 `QuestionEngine` 中一处闭合括号与方法声明挤在同一行的格式问题（纯格式，无逻辑变化）。

## 4. 行为变更（开发/测试需要知道）

| 场景 | 改前 | 改后 |
|---|---|---|
| 练习中途进程被回收 | 回来从第 1 题重来，记录全丢 | 回到原题、原选项、原答对数 |
| 结算页被回收 | 回到第 1 题 | 还是那张结算卡，不重复记账 |
| 中途按返回 | 写一条半场记录 | 不变（仍是半场记录） |
| 后台被系统销毁 activity | 写半场记录（随后重进又写一次，重复） | 不写，恢复后按实际结果记一次 |
| 进拼音/英语/识字练习 | 主线程早已解析完，无等待 | 若预加载未完成，最多等 3 s；超时后 Repository 自身同步加载兜底 |
| 进度文件内容 | 无版本字段 | 多一个 `schemaVersion: 2` |
| 启动日志 | 无 | `AppGraph: 主线程装配耗时 xms` / `语言学科装配完成，耗时 xms` / `ProgressStore: 进度载入 … v2，耗时 xms` |

## 5. 数据兼容性

- 老数据（无 `schemaVersion`）判定为 v1，自动迁移到 v2，字段全部保留；实测设备上 21 条复盘记录迁移后一条不少。
- 迁移是**幂等**的：已写入 v2 后再次启动直接跳过。
- 若把代码回退到本阶段之前：Gson 会忽略 `schemaVersion` 这个未知字段，数据仍可正常读取，只是不再享受记录截断与版本保护 —— **回滚不会毁数据**。

## 6. 性能数据（4 核模拟器，debug 包）

| 指标 | 改前 | 改后 |
|---|---|---|
| 主线程解析 assets | 14 个 JSON / 184 KB + 6 个索引，全在 `onCreate` | 0（全部移到首帧后的后台线程） |
| 后台语言装配 | — | 1394 ms（不占启动） |
| 进度 JSON 解析 | 两遍 | 一遍，146 ms |
| 冷启动 `TotalTime` | 7314 / 7193 / 7405 ms | 6319 / 6643 / 7210 ms |

> `TotalTime` 噪声 ±1 s（模拟器进程创建本身占 5 s 以上），只看趋势（约 −0.7 s），不要当精确值引用。

## 7. 验证记录

| 项 | 结果 |
|---|---|
| 编译 | `assembleDebug` 通过 |
| JVM 单测 | `ProgressMigratorTest` 10/10 |
| 应用内自检 | **309 项全绿，FAIL = 0**（新增 9 项：预加载就绪 1 + 会话序列化 8） |
| 杀进程恢复（答题中） | 第 3/10 题、答对 1 题 → `kill -9` → 回到同一题同一组选项，继续答到第 4 题、答对 2 题 |
| 杀进程恢复（结算页） | 3/5 · 60% 原样恢复，`records` 21 → 21，未重复写 |
| activity 重建（不保留活动） | 回到第 2 题、同一道 `1 + 4 = ?`，`records` 23 → 23 |
| 按返回 | `records` 22 → 23（半场记录正常写入） |
| 语言学科门禁 | 冷启动后直接进「拼音闯关」，第 1 题即拼音题，未退回数学题 |
| 再玩一轮 / 返回 | 恢复后「再来一轮」回到第 1/5 题、答对 0 题；「返回」正常出栈 |

## 8. 回滚预案

三项互相独立，可单独回退：

| 回退项 | 做法 | 副作用 |
|---|---|---|
| A1 | 还原 `PracticeFragment` 旧版、删 `PracticeSessionViewModel` | 依赖与模型上的 `Serializable` 可留着，无影响 |
| A2 | `AppGraph` 构造函数改回同步 `engine.registerAll(buildLanguageGenerators())` 并去掉 `awaitReady` | 冷启动回退约 0.7 s；`synchronized` 留着无害 |
| A3 | 保留 `SCHEMA_VERSION = 2` 与 `ProgressMigrator`（不改代码，只把 `load()` 换回旧实现） | 已落盘的 v2 数据仍能读，但失去版本保护 |

## 9. 遗留与后续

- 主线程装配仍有约 **1.3 s**（19 个数学生成器的类加载与 dex 校验，debug 包尤甚）。release + R8 会明显下降；把数学引擎也做成懒加载只会把等待挪到首场练习，收益不明显，留到 B 阶段评估。
- 未做（属阶段 B/C）：`prepareQuestions` 的 6 个分支拆策略、`AppGraph` 里 22 个 `new` 抽 `SubjectModule`、`ProgressStore` 写放大、CI 与 lint。

## 10. 建议的提交拆分

```
feat(progress): 进度加 schemaVersion 与 v1→v2 迁移骨架
feat(practice): 会话状态存入 SavedStateHandle，进程回收后可恢复
perf(startup): 语言字典改为首帧后后台装配，引擎注册加锁
fix(practice): 视图销毁时不再误记半场记录
docs: 阶段 A 实施清单与变更说明
```
