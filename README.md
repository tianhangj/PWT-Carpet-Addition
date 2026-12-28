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

### `skipFakePlayerEntityTracking`

* **中文名**：跳过假人实体追踪
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：当玩家为底层连接是 `FakeClientConnection`（且 `connection` 为 `NetHandlerPlayServerFake`）的 Carpet 假人时，跳过其作为观察者加入 `ChunkMap.TrackedEntity.seenBy`，并在 `ChunkMap.move()` 中仅更新假人自身的 `TrackedEntity`（免除全维度 `entityMap` 线性扫描），同时完整保留区块加载、随机刻、刷怪球范围及真玩家对假人的可见性。
* **兼容性与热切换**：真玩家通过 Carpet TIS Addition `/possession` 附身假人时连接被替换为真玩家 `ServerGamePacketListenerImpl`，不会被误跳过；运行时热切换会自动清理或补建当前在线假人在各维度 `TrackedEntity` 中的追踪状态。与 `carpet-rof-addition` 的假人观察者跳过逻辑不冲突。

### `optimizeStationaryMinecartCollision`

* **中文名**：优化静止矿车碰撞检测
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：针对静止在满方块上的离轨矿车，在服务端 `Entity.collide(Vec3)` 入口检测 `onGround && dx == 0 && dz == 0 && dy ∈ [-0.08, 0)` 且底面严格贴合整数格顶面（`box.minY == supportY + 1.0`）时，仅检查底面投影（按原版 `1e-7` 重叠容差内缩）内已加载的支撑方块是否存在满碰撞箱方块（`isCollisionShapeFullBlock`）；命中即短路返回 `Vec3.ZERO`，跳过 `ChunkAwareBlockCollisionSweeper` 与实体碰撞扫描。
* **原版等价与兼容性**：实时读取支撑区块状态、无跨 tick 缓存；一旦水平受力、离开地面、骑乘或下方支撑方块变动立刻回退原版；使用 `@Inject(at = @At("HEAD"), cancellable = true)` 注入，不触碰 Lithium 对 `collideBoundingBox` / `getEntityCollisions` 的 `@Redirect` 与 `@Overwrite`。

### `optimizeBlockEntityTickerRemoval`

* **中文名**：优化方块实体 Ticker 批量移除
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：在服务端 `Level.tickBlockEntities()` 的安全边界将 `Level.blockEntityTickers` 切换为 `CompactingTickerList`，以单趟双指针原地压缩替代 `ArrayList` 逐个移除导致的 $O(N^2)$ 数组拷贝开销（适合批量卸载区块或大规模删除方块实体的场景；零删除或极低删除率场景无显著收益）。
* **原版等价与兼容性**：关闭时保持服务端原版 `ArrayList` 不变；运行时热切换在下一 tick 边界安全切换/还原容器；严格保持原版遍历顺序（绝不使用 swap-remove）、fail-fast `ConcurrentModificationException` 语义、`TickingBlockEntity[]` 底层数组类型安全与异常收尾语义；不修改 `tickBlockEntities()` 循环体字节码，与 Lithium（`sleeping_block_entities`、`chunk_tickable`）及 Carpet TIS Addition 兼容。
* **ROF 共存建议**：若服务端同时安装了 `carpet-rof-addition`，建议关闭 ROF 的 `optimizedBlockEntityRemoval` 规则（`/carpet optimizedBlockEntityRemoval false`）；否则 ROF 会通过 `@WrapOperation` 接管 `tickBlockEntities()` 循环，导致 `CompactingTickerList` 无法生效，且可能绕过 Lithium 的方块实体休眠记录与 Carpet TIS 的循环内注入点。

### `cacheBlockEntityRemovedState`

* **中文名**：缓存方块实体移除状态
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：在 `LevelChunk$RebindableTickingBlockEntityWrapper` 对象本地维护 1 字节三态缓存（未移除 / 已移除 / 动态回退），并通过 `BlockEntity` 轻量反链在 `<init>`、`rebind()`、`setRemoved()`、`clearRemoved()` 同步状态，将热路径 `isRemoved()` 的三跳指针解引用（`wrapper -> BoundTickingBlockEntity -> BlockEntity -> remove`）降为单字节本地字段读取。与 `optimizeBlockEntityTickerRemoval` 独立开关，便于分开评估收益与排查问题。
* **原版等价与安全边界**：仅对可信的原版 `net.minecraft.*` 方块实体子类且未覆写 `isRemoved()`、`setRemoved()`、`clearRemoved()` 的类型启用缓存；对第三方/自定义子类、覆写上述任一方法的子类（含 `BeaconBlockEntity`、`JukeboxBlockEntity`）、多 wrapper 并发绑定同一 `BlockEntity` 以及第三方自定义 `TickingBlockEntity`（含 Lithium 的 `SLEEPING_BLOCK_ENTITY_TICKER`，其自身 `isRemoved()` 已直接返回 `false`）自动回退为动态调用。支持运行时热切换且无需全维度重建缓存。

### `optimizeNavigationBlockUpdates`

* **中文名**：优化生物寻路方块更新检测
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：使用 64×64 格（4×4 区块）空间分桶索引（含超长路径全局溢出集与实体位移漂移边界检测）维护活跃的 `PathNavigation`，减少碰撞箱变化引发的全维度遍历。查询检查当前分桶、超长路径和骑乘生物，无需扫描空闲生物。
* **原版等价性**：沿用原版 `PathNavigation.shouldRecomputePath(BlockPos)` 判定语义；单目标或单一共享导航命中走零分配快速路径，多目标命中时通过 `ObjectOpenHashSet` 的 $O(1)$ 槽位探测按原版 `navigatingMobs` 遍历顺序重排（非 `ObjectOpenHashSet` 时回退按原集合顺序重排），严格保持与原版一致的 `recomputePath()` 调用顺序与重复次数；支持运行时开关（开启时自动全量重建索引）。
* **Lithium 共存配置**：该优化与 Lithium 的 `mixin.entity.inactive_navigations` 职责重叠。`PwtMixinPlugin` 会在 Mixin 准备阶段直接读取 Lithium 运行时实际生效的配置状态（含模组覆盖、依赖与父项短路），若 Lithium 启用了该模块或状态无法确认（fail-closed），本模组会自动跳过空间寻路相关 Mixin 并拒绝启用该规则以杜绝双重注入。如需启用本优化，请在 `config/lithium.properties` 中单独一行精确写入（行末不要留空格）：

```properties
mixin.entity.inactive_navigations=false
```

并重启服务端。

### `verifySpatialNavigationIndex`

* **中文名**：空间寻路索引影子校验
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`PWT`
* **说明**：`optimizeNavigationBlockUpdates` 的调试校验开关。开启后，在每次 `sendBlockUpdated()` 中同步比对空间索引与原版全量遍历结果，按位置以对象身份（`==`）严格校验遍历顺序与重复次数。若有差异，本次使用原版结果，并记录首个错位索引及相关实体信息（每个维度每 20 游戏刻最多 10 条）。仅用于调试与等价性验证，生产环境请保持关闭。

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
* **说明**：针对可选联动模组 Carpet TIS Addition（`carpet-tis-addition`），通过 MixinSquared 取消其 `DirectBlockEntityTickInvokerMixin` 并以懒构造状态机接管方块实体微时序子阶段追踪。开启后，在 `BoundTickingBlockEntity#tick()` 入口零分配记录 `world`、不可变 `BlockPos`、入口时刻的 `Block` 类型与序号快照，仅在 `MicroTimingLogger.getTickPhase()` 被实际读取时才物化 `TileEntitySubStage` 与新的 `TickPhase` 并还原入口快照，消除每游戏刻每个方块实体的热点对象分配与 GC 压力；关闭时走与 TIS 原版完全等价的即时构造路径。
* **原版 / TIS 等价性与可选依赖**：即使同一方块实体在 tick 过程中切换了方块状态，物化结果仍严格保持 tick 入口时刻的快照（与 TIS 即时构造一致）；未安装 `carpet-tis-addition` 时自动跳过全部 TIS 相关 Mixin 与 `MixinCanceller`，不影响启动或运行。

游戏内切换示例：

```text
/carpet optimizeBlockEntityTickerRemoval true
/carpet cacheBlockEntityRemovedState true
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
