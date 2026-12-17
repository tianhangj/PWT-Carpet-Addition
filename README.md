# PWT-Carpet-Addition

一个面向生电与高性能服务端的 Minecraft Fabric Carpet 附属模组，专注于假人高频交互、大型活塞阵/世吞与高密度寻路生物场景下的服务端主线程（MSPT）优化。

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

* **中文名**：优化方块实体 Ticker 移除
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：将 `Level.blockEntityTickers` 替换为 `CompactingTickerList`，在 `Level.tickBlockEntities()` 中以单趟双指针原地压缩替代 `ArrayList.fastRemove()` 的 $O(N^2)$ 拷贝开销。
* **原版等价与兼容性**：严格保持原有方块实体遍历顺序（绝不使用 swap-remove），不修改 `tickBlockEntities()` 循环体字节码，与 Lithium、Carpet 及其附属完全兼容。支持运行时热切换。

### `optimizeNavigationBlockUpdates`

* **中文名**：优化生物寻路方块更新检测
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：使用 64×64 格（4×4 区块）空间分桶索引（含超长路径全局溢出集与实体位移漂移边界检测）维护活跃的 `PathNavigation`，消除 `ServerLevel.sendBlockUpdated()` 中碰撞箱变化引发的全维度遍历。
* **原版等价性**：100% 保持原版 `PathNavigation.shouldRecomputePath(BlockPos)` 判定语义；支持运行时开关（开启时自动全量重建索引）。
* **Lithium 共存配置**：该优化与 Lithium 的 `mixin.entity.inactive_navigations` 职责重叠。`PwtMixinPlugin` 会自动检测冲突：如果 Lithium 启用了该模块，本模组会自动跳过空间寻路相关 Mixin 以避免启动崩溃并输出警告日志。如需启用本优化，请在 `config/lithium.properties` 中添加：

```properties
mixin.entity.inactive_navigations=false
```

并重启服务端。

### `verifySpatialNavigationIndex`

* **中文名**：空间寻路索引影子校验
* **类型**：`boolean`
* **默认值**：`false`
* **分类**：`OPTIMIZATION`、`PWT`
* **说明**：`optimizeNavigationBlockUpdates` 的调试校验开关。开启后，在每次 `sendBlockUpdated()` 中同步比对空间索引与原版全量遍历结果；若发现任何漏检，立即输出方块坐标、生物类型、实体位置、路径终点与剩余节点数等详细日志。仅用于调试与等价性验证，生产环境请保持关闭。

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
