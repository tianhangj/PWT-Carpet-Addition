# PWT-Carpet-Addition

一个面向生电与高性能服务端的 Minecraft Fabric Carpet 附属模组，专注于假人高频交互、海量方块实体遍历/移除与高密度寻路生物场景下的服务端主线程（MSPT）优化。

## 环境与版本要求

| 组件 | 版本 |
| :--- | :--- |
| Minecraft | `26.1.2`（Fabric，官方无混淆） |
| Java | `25` 及以上 |
| Gradle | `9.8.2`（已内置 Gradle Wrapper） |
| Fabric Loader | `>= 0.19.3` |
| Fabric Carpet | `26.1+v260402` 及以上（Modrinth Maven `maven.modrinth:carpet:ygtmLbO3`） |
| Fabric Loom | `1.19.7`（`net.fabricmc.fabric-loom`） |

## 规则列表

### `disableFakePlayerInventoryChangeTrigger`

* **中文名**：禁用假人背包进度检测
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：阻止假人（`EntityPlayerMPFake`）触发 `InventoryChangeTrigger.trigger()`，跳过假人的物品栏进度与配方书解锁检测。在假人高频交互容器、连点右键或高速拾取物品的场景下，可显著降低服务端主线程（MSPT）开销。
* **注意**：开启后，依赖假人背包变动触发的自定义进度或数据包奖励将不再生效。

### `optimizeBlockEntityTickerRemoval`

* **中文名**：优化方块实体 Ticker 移除与状态缓存
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：同时启用以下两项协同优化：
  1. **`CompactingTickerList` 原地压缩**：将服务端 `Level.blockEntityTickers` 替换为 `CompactingTickerList`，在 `Level.tickBlockEntities()` 中以单趟双指针原地压缩替代 `ArrayList.fastRemove()` 的 $O(N^2)$ 数组拷贝开销。
  2. **`RebindableTickingBlockEntityWrapper` 本地 `removed` 状态缓存**：在 wrapper 对象本地维护 1 字节三态缓存（未移除 / 已移除 / 动态回退），并通过 `BlockEntity` 轻量反链在 `<init>`、`rebind()`、`setRemoved()`、`clearRemoved()` 同步状态，将热路径 `isRemoved()` 的三跳指针解引用（`wrapper -> BoundTickingBlockEntity -> BlockEntity -> remove`）降为单字节本地字段读取，避免把已被 Lithium 休眠的方块实体强行拉入 CPU 缓存。
* **原版等价与兼容性**：严格保持原有方块实体遍历顺序（绝不使用 swap-remove）、移除时机与异常处理语义；对多 wrapper 绑定同一 `BlockEntity`、覆写 `isRemoved()` 的子类或第三方自定义 `TickingBlockEntity` 自动降级回退原版调用；不修改 `tickBlockEntities()` 循环体字节码，与 Lithium（`sleeping_block_entities`、`chunk_tickable`）及 Carpet TIS Addition 完全兼容；支持运行时热切换且无需全维度重建缓存。
* **ROF 共存建议**：若服务端同时安装了 `carpet-rof-addition`，建议关闭 ROF 的 `optimizedBlockEntityRemoval` 规则（`/carpet optimizedBlockEntityRemoval false`）；否则 ROF 会通过 `@WrapOperation` 接管 `tickBlockEntities()` 循环，导致 `CompactingTickerList` 无法生效，且可能绕过 Lithium 的方块实体休眠记录与 Carpet TIS 的循环内注入点。

### `optimizeNavigationBlockUpdates`

* **中文名**：优化生物寻路方块更新检测
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：使用 64×64 格（4×4 区块）空间分桶索引（含超长路径全局溢出集与实体位移漂移边界检测）维护活跃的 `PathNavigation`，减少碰撞箱变化引发的全维度遍历。查询检查当前分桶、超长路径和骑乘生物。多目标或骑乘命中无需回退全维度扫描。不同导航的重算顺序可能变化，共享导航仍按原版次数调用。
* **原版等价性**：沿用原版 `PathNavigation.shouldRecomputePath(BlockPos)` 判定语义；支持运行时开关（开启时自动全量重建索引）。
* **Lithium 共存配置**：该优化与 Lithium 的 `mixin.entity.inactive_navigations` 职责重叠。`PwtMixinPlugin` 会自动检测冲突：如果 Lithium 启用了该模块，本模组会自动跳过空间寻路相关 Mixin 以避免启动崩溃并输出警告日志。如需启用本优化，请在 `config/lithium.properties` 中添加：

```properties
mixin.entity.inactive_navigations=false
```

并重启服务端。

### `verifySpatialNavigationIndex`

* **中文名**：空间寻路索引影子校验
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`PWT`
* **说明**：`optimizeNavigationBlockUpdates` 的调试校验开关。开启后，在每次 `sendBlockUpdated()` 中同步比对空间索引与原版全量遍历结果；按对象身份比较命中次数，忽略顺序。若有差异，本次使用原版结果，并记录首个差异位置及相关实体信息（每个维度每 20 游戏刻最多 10 条）。仅用于调试与等价性验证，生产环境请保持关闭。

### `allowCheckCarpetRules`

* **中文名**：允许非 OP 查看 Carpet 规则
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`COMMAND`、`PWT`
* **说明**：允许非 OP 玩家执行 `/carpet`、`/carpet list`（含 `defaults` 与分类标签）和 `/carpet <rule>` 查看 Carpet 设置，返回内容与 OP 一致；同时保持只读限制，非 OP 无法修改规则值（`/carpet <rule> <value>`），也无法修改或移除默认值（`/carpet setDefault`、`/carpet removeDefault`）。支持运行时热切换并自动向在线玩家同步命令树。

### `lazyTisTileEntitySubStage`

* **中文名**：懒构造 TIS 方块实体微时序子阶段
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：对 `Carpet-TIS-Addition` 在 `LevelChunk$BoundTickingBlockEntity#tick()` 中的方块实体微时序子阶段追踪进行懒构造优化。开启后，仅在 `MicroTimingLogger.getTickPhase()` 真正被读取时才物化 `TileEntitySubStage` 与新的 `TickPhase`，并绕过 `Optional.of(...)` 包装，在完全保持 TIS `microTiming` 行为与文案等价的前提下消除每 tick 每个方块实体的热路径对象分配与 GC 压力。
* **可选依赖**：仅在服务端安装了 `carpet-tis-addition` 时加载对应 Mixin 与 `MixinCanceller`；未安装时自动跳过，不会影响启动或运行。

### `lazyTisTileEntitySubStage`

* **中文名**：懒构造 TIS 方块实体微时序子阶段
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：针对可选联动模组 Carpet TIS Addition（`carpet-tis-addition`），通过 MixinSquared 取消其 `DirectBlockEntityTickInvokerMixin` 并以懒构造状态机接管方块实体微时序子阶段追踪。开启后，仅在 `MicroTimingLogger.getTickPhase()` 被实际查询时才构造 `TileEntitySubStage` 与新的 `TickPhase`，消除每游戏刻每个方块实体的 `TileEntitySubStage` / `Optional` / `TickPhase` 热点分配与 GC 压力；关闭时走与 TIS 原版完全等价的即时构造路径。
* **原版 / TIS 等价性**：100% 保留 TIS 微时序全部功能、计数顺序与文案输出；未安装 `carpet-tis-addition` 时自动跳过相关 Mixin 与 Canceller。

游戏内切换示例：

```text
/carpet optimizeBlockEntityTickerRemoval true
/carpet optimizeNavigationBlockUpdates true
/carpet setDefault optimizeBlockEntityTickerRemoval true
/carpet setDefault optimizeNavigationBlockUpdates true
```

## 编译与测试

确保本机已安装 **JDK 25** 并配置好 `JAVA_HOME`，在项目根目录执行：

```bash
./gradlew test build
```

Windows PowerShell / CMD：

```bat
gradlew.bat test build
```

构建完成后，模组 JAR 位于 `build/libs/pwt-carpet-addition-<version>.jar`。
