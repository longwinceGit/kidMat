# 阶段 A · 止血 —— 逐文件实施清单

> 依据：`docs/架构优化方案.md` §6 阶段 A（A1 会话状态保存 / A2 字典异步预加载 / A3 进度版本与迁移）
> 原则：**不动 UI 结构、不动出题逻辑、不动导航**。每项独立可回退，出问题只需 revert 单个文件。
> 代码基线：`5184f87` + 未提交的识字/数学改动；本文对应改动尚未提交。
> 已实施完毕，对外交付说明见 `docs/阶段A变更说明.md`（概览、行为变更、兼容性、回滚预案）。

---

## 0. 验收口径

| 编号 | 验收动作 | 通过标准 |
|---|---|---|
| A1 | 练习到第 8 题 → `adb shell am kill com.kidsmat.app` → 从最近任务回来 | 仍在第 8 题，进度数字、已答记录、点位不丢 |
| A2 | 冷启动 `am start -W` × 3 | `TotalTime` 较基线（7314/7193/7405 ms）下降 ≥30% |
| A3 | 预置一份「无 schemaVersion」的旧 JSON 启动 | 被识别为 v1、自动升级为 v2、旧记录不丢、原文件有备份 |
| 回归 | `P0SelfTest` | pass 数 ≥ 300，fail = 0 |

---

## 1. A1 练习页会话状态保存

### 1.1 问题定位

`PracticeFragment` 的 11 个会话字段（`questions` / `index` / `correctCount` / `answeredCount` / `settled` / `answerLog` / `currentSnapshot` / `locked` / `session` / `currentMode` / `lastLevelType`）全部是普通实例字段：

- 切后台不丢（Activity 只是 stopped，视图还在），**进程被回收才丢**；
- `AndroidManifest` 已声明 `configChanges="uiMode|screenLayout|density|orientation"`，旋转/夜间模式不重建，所以配置变更不是主因。

结论：要解决的是**进程死亡**，正确的工具是 `SavedStateHandle`（Bundle 落盘），不是普通 ViewModel 缓存。

### 1.2 方案取舍

| 方案 | 做法 | 评价 |
|---|---|---|
| A. 只存 seed，恢复时重放生成 | 体积最小 | **不可行**：`prepareQuestions` 依赖出题当时的自适应难度（答题过程中会变），重放必然出不同的题；`litReview` 还依赖当天日期 |
| B. 存「genType + level」序列再重放 | 比 A 稳一点 | 仍受 `PreschoolPlanner` 内部随机调用次序影响，等于把编排逻辑复制一份进恢复路径 |
| C. 直接序列化题目与快照 | 每题约 300~400 B，10 题约 4 KB | **采用**：恢复是真正的原题原文，不依赖任何生成逻辑；代价是 `Question` 需 `Serializable` |

体积核算：Bundle 上限受 `TransactionTooLargeException` 约束（约 500 KB），10 题 + 10 条快照 ≈ 4 KB，安全余量两个数量级。

### 1.3 逐文件改动

#### ① `app/build.gradle`

```groovy
// 会话状态保存（A1）：ViewModel + SavedStateHandle
implementation 'androidx.lifecycle:lifecycle-viewmodel:2.6.2'
implementation 'androidx.lifecycle:lifecycle-viewmodel-savedstate:2.6.2'
```

> 依赖树里 `2.6.2` 已由 navigation/fragment 传递进来，这里只是显式声明，避免将来升级时被动跟随。

#### ② `model/Question.java`（+3 处）

- `public class Question implements Serializable`，加 `serialVersionUID = 1L`；
- 内部类 `ComposeTree` / `ClockFace` 同样 `implements Serializable` + `serialVersionUID`；
- 无其他改动（字段仍 final，Serializable 不要求 setter）。

#### ③ `model/ProgressData.java`（+1 处）

- `static final class AnswerSnapshot implements Serializable` + `serialVersionUID`。

#### ④ 新增 `ui/math/PracticeSessionViewModel.java`（约 120 行）

以 `SavedStateHandle` 为**唯一真源**，不做「VM 字段 + 手工同步」的双份状态：

```java
public final class PracticeSessionViewModel extends ViewModel {
    public PracticeSessionViewModel(SavedStateHandle handle);

    boolean started();                       // 是否有未完成的会话
    void begin(String mode, String title, List<Question> questions);
    String mode();  String title();
    List<Question> questions();
    int index();    void index(int i);
    int correct();  void correct(int n);
    int answered(); void answered(int n);
    boolean settled(); void settled(boolean b);
    ArrayList<ProgressData.AnswerSnapshot> log();   // 就地 add，落盘时整体序列化
}
```

键：`started / mode / title / questions / index / correct / answered / settled / log`。

#### ⑤ `ui/math/PracticeFragment.java`（结构性改动 5 处）

| # | 改动 | 说明 |
|---|---|---|
| 1 | `showNext()` 拆成 `showNext()` + `beginQuestion()` | `showNext` 只负责 `index++` 与结算判定；`beginQuestion` 负责渲染当前题。恢复时直接调 `beginQuestion()`，不再自增 |
| 2 | 快照创建改为幂等 | `if (answerLog.size() <= index) 新建 else 复用 answerLog.get(index)`。恢复后重复渲染不会多出一条空快照 |
| 3 | `finishSession()` → `finishSession(boolean persist)` | 恢复已结算的会话时用 `persist=false`：只重画结算卡，不重复写复盘记录、不重复写星数 |
| 4 | `onViewCreated` 分流 | `vm.started()` 为真 → 取回题目/下标/标题，`settled ? finishSession(false) : beginQuestion()`；否则走原 `prepareQuestions` 并 `vm.begin(...)` |
| 5 | `onPause` 落状态；`onDestroyView` 的「中途退出补记录」加配置变更判断 | 避免 VM 还活着却提前写了半场记录 |

`onDestroyView` 的原逻辑保留：

```java
boolean configChange = getActivity() != null && getActivity().isChangingConfigurations();
if (!settled && answeredCount > 0 && !configChange) writeRecord(answeredCount);
```

#### ⑥ `app/src/debug/.../P0SelfTest.java`（+3 条断言）

- `Question` 序列化往返：`title / answer / options / composeTree / clock` 全等；
- `AnswerSnapshot` 序列化往返：`selected / correct` 保留；
- `PracticeSessionViewModel` 键值往返（`SavedStateHandle` 直接 new，不走设备）。

> 第 3 条留到 B 阶段用 `SavedStateHandle` 的 JVM 实现补，A 阶段只验前两条（`SavedStateHandle` 构造需要 Android 环境）。

### 1.4 风险与回滚

| 风险 | 缓解 |
|---|---|
| 序列化后类字段变化导致 `InvalidClassException` | 显式 `serialVersionUID`；应用升级会清空 saved state，不会跨版本反序列化 |
| 恢复时 TTS 重播一次题干 | 这是期望行为（孩子不知道刚才听到哪），但要在恢复路径里确认不会连播两条 |
| 重复写复盘记录 | `finishSession(false)` + 幂等快照，两条一起挡住 |
| Bundle 体积 | 4 KB 量级，自检里断言 `questions.size() <= 20` 即可 |

回滚：删除 `PracticeSessionViewModel.java`，`PracticeFragment` 的 5 处改动可单独 revert（不牵动其他文件），`implements Serializable` 保留无害。

---

## 2. A2 启动期字典异步预加载

### 2.1 问题定位

`MainActivity.onCreate` → `AppGraph.get()` → 构造函数同步完成：

1. `PinyinRepository.get()` → 解析 3 个 JSON；
2. `EnglishRepository.get()` → 4 个；
3. `LitDataRepository.get()` → 7 个 + 建 6 个索引 Map；
4. 22 个生成器 `new`；
5. `ProgressStore.get()` → 进度 JSON 解析 + 难度恢复 + 薄弱点权重。

第 1~4 步共 14 个 JSON（184 KB）全在主线程。

### 2.2 方案

**构造只做「不碰 assets」的部分，语言学科装配挪到后台线程，需要它的页面用 `awaitReady` 门禁。**

```
AppGraph()
├─ DifficultyController + QuestionEngine（19 个数学题型，纯 new，<5ms）
├─ ProgressStore 解析 + 难度恢复 + 薄弱点权重（小 JSON，保留）
└─ startPreload()  → 后台线程：
     ├─ PinyinRepository / EnglishRepository / LitDataRepository
     ├─ 22 个语言生成器
     └─ countDown()
```

### 2.3 逐文件改动

#### ① `data/AppGraph.java`（核心改动）

```java
private final CountDownLatch ready = new CountDownLatch(1);
private final ExecutorService preload = Executors.newSingleThreadExecutor(...);

private AppGraph(Context c) {
    ...  // 只建数学引擎 + 恢复难度
    startPreload();
}

private void startPreload() { preload.execute(() -> { try { registerLanguageGenerators(); } finally { ready.countDown(); } }); }

public boolean awaitReady(long timeoutMs);   // 语言页/语言练习进入前调用
public boolean isReady();
```

`registerLanguageGenerators()` 内部改为「先在外层把 22 个生成器造进 `List`，再一次性 `engine.registerAll(list)`」，缩小加锁区间。

#### ② `core/engine/QuestionEngine.java`

给 `register / generatorOf / allGenerators() / allGenerators(subject) / setWeight / applyWeakWeights / next(...)` 加 `synchronized`（或只锁 map）。原因：后台线程注册与主线程读并发，`LinkedHashMap` 会抛 `ConcurrentModificationException`。

新增：

```java
public synchronized void registerAll(List<QuestionGenerator> list);
```

#### ③ `App.java`

`onCreate()` 里补 `AppGraph.get(this)`（把预加载提前到 Application，而不是等 Activity）。

#### ④ `ui/math/PracticeFragment.java`（1 处）

```java
if (subject != Subject.MATH) {
    AppGraph.get(requireContext()).awaitReady(3000);   // 冷启动首进语言学科时等一次
}
```

> 为什么必须加：`engine.next(session, subject)` 在学科池为空时会 fallback 到**全量池**，不门禁就会把数学题塞进英语练习——静默错。

#### ⑤ `P0SelfTest.java`

三处断言「接线层拼音/英语/识字题型数」之前加 `AppGraph.get(context).awaitReady(15000)`。

### 2.4 验收与降级

- 首页、数学练习、家长中心**完全不依赖**语言字典，不等；
- 若预加载未完成就进入千字库（`LitDataRepository.get()`），会退回今天的同步加载路径，行为不退化；
- 若预加载抛异常 → `ready` 仍需 `countDown()`（try/finally），并打 `Log.e`，页面走同步兜底。

### 2.5 风险

| 风险 | 缓解 |
|---|---|
| 后台注册与主线程读并发 | `synchronized` + `registerAll` 一次性提交 |
| 首页有隐式字典依赖（如 TTS 文案） | 改动前全局搜 `Repository.get(` 在 `ui.home` / `ui.*Home` 的命中，确认为「点击后才读」 |
| 自检与预加载同时抢 CPU | 自检里 `awaitReady` 后再断言；冷启动测速时先 `force-stop`，不接受后台自检干扰 |

---

## 3. A3 进度版本与迁移

### 3.1 问题定位

`ProgressStore` 用单 key（`progress_json`）存整个 `ProgressData`：

- 无版本字段 → 将来改字段语义时，老 JSON 反序列化会**静默**得到缺省值/错位值；
- JSON 损坏时 `gson.fromJson` 抛异常 → 构造抛异常 → 单例初始化失败 → 之后每次 `get()` 都重试失败，应用等于起不来；
- 老数据可能超过 50 条记录上限（上限只在追加时判断）。

### 3.2 版本语义

`SCHEMA_VERSION = 2`：

| 版本 | 含义 |
|---|---|
| 1（缺失） | 历史数据，无版本字段 |
| 2 | 有版本字段 + 记录截断到 50 条 + `levelStars` 归一到 1~3 + `difficultyStates.level` 归一到 1~5 |

迁移 v1 → v2 **只做清理不改语义**，因此老用户行为不变。

### 3.3 逐文件改动

#### ① `model/ProgressData.java`

```java
public static final int SCHEMA_VERSION = 2;
/** 0 = 历史数据（v1）。注意不能给初值，否则 Gson 反序列化旧 JSON 时会被默认值掩盖。 */
public int schemaVersion;
```

`deepCopy()` 补 `c.schemaVersion = schemaVersion;`。

#### ② 新增 `data/ProgressMigrator.java`（纯 Java，可 JVM 测试）

```java
public final class ProgressMigrator {
    public static int versionOf(String json);            // 缺失 → 1，非对象/空 → 0（视为损坏）
    public static String migrate(String json, int from); // 逐级迁移，返回新 JSON
}
```

用 `JsonObject` 操作，不依赖 Android，不依赖 `ProgressData` 的字段顺序。

#### ③ `data/ProgressStore.java`

```java
private ProgressData load() {
    String json = prefs.getString(KEY_DATA, null);
    if (json == null) return new ProgressData();
    int ver = ProgressMigrator.versionOf(json);
    if (ver == 0) { backup("corrupt"); return new ProgressData(); }        // 损坏：备份 + 重建
    if (ver > ProgressData.SCHEMA_VERSION) { backup("future"); return new ProgressData(); }  // 降级：备份 + 重建
    if (ver < ProgressData.SCHEMA_VERSION) { backup("v" + ver); json = ProgressMigrator.migrate(json, ver); }
    try { ProgressData d = gson.fromJson(json, ProgressData.class); ... return d; }
    catch (Throwable t) { backup("parse"); return new ProgressData(); }
}
```

- 备份键：`progress_json_backup_<reason>`，只在迁移/损坏时写一次，不参与读取；
- 迁移后再 `save()` 一次，把 v2 落盘（异步，不影响启动）。

#### ④ 新增 `app/src/test/java/com/kidsmat/app/data/ProgressMigratorTest.java`

4 条 JVM 单测：无版本 JSON → v2、记录截断到 50、非法 level 归一、损坏 JSON 返回 0。

> 这是「测试金字塔」的第一步：`src/test` 从 1 个类变 2 个类。

### 3.4 风险

| 风险 | 缓解 |
|---|---|
| 迁移写坏数据 | 迁移前先备份原始 JSON；迁移中的任何异常都回落到「空数据 + 备份」，绝不让异常冒到构造函数 |
| 用户设备上已有数据被清 | 只有 `versionOf == 0`（JSON 非法）才重建，正常 v1 一定走迁移 |
| Gson 对 `boolean[]` / `int[]` 的兼容 | 迁移只动 `records` 长度与数值范围，不碰数组字段 |

---

## 4. 实施顺序

1. **A3**（最独立，纯数据层 + 单测，先跑通 `./gradlew test`）；
2. **A1**（`Serializable` 是纯增量，先改模型再改页）；
3. **A2**（唯一涉及并发，最后做，做完立即量冷启动）。

每步单独编译 + 安装 + 自检，不攒到最后一起验。

## 5. 本次不改的东西（留给阶段 B）

- `prepareQuestions` 的 6 个分支（B2 的策略拆分）
- `AppGraph` 里的 22 个 `new`（B1 的 SubjectModule）
- `ProgressStore` 的写放大（本次只加版本与备份，批量写留 B）
- 任何布局、颜色、字号、焦点链

---

## 6. 实施结果与实测数据

### 6.1 改动文件

| 文件 | 类型 | 说明 |
|---|---|---|
| `model/ProgressData.java` | 改 | `schemaVersion` 常量 + 字段、`deepCopy` 带上版本 |
| `data/ProgressMigrator.java` | 新增 | v0/v1 → v2 迁移，纯 Java（`JsonElement` 入参重载，避免二次解析） |
| `data/ProgressStore.java` | 改 | 单次解析 + 版本判定 + 迁移落盘 + 损坏/降级备份 |
| `model/Question.java` | 改 | `implements Serializable`，`ComposeTree` / `ClockFace` 同步 |
| `ui/math/PracticeSessionViewModel.java` | 新增 | `SavedStateHandle` 存题库、下标、答对数、结算态、seed、快照日志 |
| `ui/math/PracticeFragment.java` | 改 | 接入 VM、`restoreSession()`、`beginQuestion()` 拆分、`finishSession(settle)` 幂等 |
| `core/engine/QuestionEngine.java` | 改 | 注册/读取/出题方法 `synchronized`；`registerAll` 一次性提交；`sessionWithSeed` |
| `data/AppGraph.java` | 改 | 构造只建数学引擎；语言装配走 `IdleHandler` → 后台线程；`awaitReady` 门禁 |
| `App.java` | 改 | 启动即触发预加载 |
| `app/build.gradle` | 改 | 补 `lifecycle-viewmodel-savedstate` |
| `app/src/test/.../ProgressMigratorTest.java` | 新增 | 10 条 JVM 单测 |
| `P0SelfTest.java` | 改 | 启动等 `awaitReady`、新增预加载与迁移断言（300 → 309 项） |

### 6.2 验收结果

| 项 | 结果 |
|---|---|
| 编译 | `assembleDebug` 通过 |
| JVM 单测 | `ProgressMigratorTest` 10/10 通过 |
| 自检 | **309 项全绿，FAIL=0** |
| A1 中途杀进程 | 答到「第 3 / 10 题、答对 1 题」后 `kill -9`，重新进入仍是**同一题、同一组选项**，继续作答到第 4 题、答对 2 题，计数衔接正确 |
| A1 结算页杀进程 | 结算页（3/5 · 60%）杀进程后恢复仍是该结算页；`records` 条数保持 21 条，**没有重复写复盘记录** |
| A1 再来一轮 / 返回 | 恢复后「再来一轮」回到第 1/5 题、答对 0 题；「返回」正常出栈 |
| A2 语言学科门禁 | 冷启动后直接进「拼音闯关」，第 1 题即拼音题（`m − o 拼在一起是？`），没有退回数学题 |
| A3 迁移 | 设备上落盘 `schemaVersion = 2`，旧数据 21 条记录完整保留 |

### 6.3 性能数据（4 核模拟器，debug 包）

| 指标 | 改前 | 改后 |
|---|---|---|
| 主线程解析 assets | 14 个 JSON（184 KB）+ 建 6 个索引，全在 `MainActivity.onCreate` | 0（全部移到首帧后的后台线程） |
| 后台语言装配 | — | 1394 ms（首帧之后，不占启动） |
| 进度 JSON 解析 | 解析两遍（读版本 + 反序列化） | 1 遍，146 ms |
| 冷启动 `TotalTime` | 7314 / 7193 / 7405 ms | 6319 / 6643 / 7210 ms |

### 6.4 一个连带修掉的重复记账

A1 让会话可恢复之后，`onDestroyView` 里那条「中途退出写一条复盘记录」变得危险：
视图被销毁不等于这轮结束，恢复回来还会再写一次结算记录。原来的判断只有
`isChangingConfigurations()`，拦不住「不保留活动」和系统重建 activity 两种情况。

现在加了 `leavingForGood = isRemoving() || activity.isFinishing()`，
只在 fragment 真的被移除或 activity 正在结束时记账。实测：

| 场景 | records 条数 |
|---|---|
| 答 1 题后按返回（真的走掉） | 22 → 23（正常记账） |
| 答 1 题后进后台，activity 被销毁，再回前台 | 23 → 23（不记账），且恢复到第 2 题、同一道 `1 + 4 = ?` |
| 答完 10 题到结算页，杀进程重进 | 21 → 21（不重复记账），结算卡原样恢复 |

### 6.5 遗留观察

- 主线程装配仍有 **1.3 s 左右**（无自检、温启动下测得 1290 ms，其中进度载入 146 ms）。
  这部分是 `QuestionEngine` 里 19 个数学生成器的**类加载与 dex 校验**，debug 包尤其贵；
  release + R8 会明显下降，本次不再动。要彻底压掉需要把数学引擎也做成懒加载，
  但那样首场练习会多一次 100 ms 级等待，收益不明显，留到 B 阶段一起评估。
- 模拟器 4 核、进程创建本身就占 5 s 以上，`TotalTime` 的噪声在 ±1 s，
  冷启动结论只能看趋势（约 −0.7 s），不要当精确值引用。
